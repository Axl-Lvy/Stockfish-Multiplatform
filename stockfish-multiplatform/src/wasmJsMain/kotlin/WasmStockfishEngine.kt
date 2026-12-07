@file:OptIn(ExperimentalWasmJsInterop::class)

package fr.axl_lvy.stockfish_multiplatform

import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.ExperimentalWasmJsInterop
import kotlinx.coroutines.suspendCancellableCoroutine

@JsFun(
  """async (cdnJsUrl, cdnWasmUrl, onProgress) => {
  var jsResp = await fetch(cdnJsUrl);
  if (!jsResp.ok) throw new Error('Failed to load Stockfish JS: ' + jsResp.status);
  var wasmResp = await fetch(cdnWasmUrl);
  if (!wasmResp.ok) throw new Error('Failed to load Stockfish WASM: ' + wasmResp.status);
  var jsText = await jsResp.text();
  // Patch 1: parse wasmUrl|jsUrl from hash so pthread workers get the JS blob URL
  jsText = jsText.replace(
    'e=self.location.hash.substr(1).split(","),s=decodeURIComponent(e[0]||location.origin+location.pathname.replace(/\\.js$/i,".wasm"))',
    'e=self.location.hash.substr(1).split(","),function(){var p=(e[0]||"").split("|");s=decodeURIComponent(p[0]||location.origin+location.pathname.replace(/\\.js$/i,".wasm"));gt=p[1]?decodeURIComponent(p[1]):null}()'
  );
  // Patch 2: use gt (JS blob URL) for pthread worker URL instead of self.location
  jsText = jsText.replace(
    'self.location.origin+self.location.pathname+"#"+s+",worker"',
    'gt+"#"+s+",worker"'
  );
  var reader = wasmResp.body.getReader();
  var chunks = [];
  var received = 0;
  for (;;) {
    var chunk = await reader.read();
    if (chunk.done) break;
    chunks.push(chunk.value);
    received += chunk.value.length;
    onProgress(received);
  }
  // Firefox workers can read a Blob built from thousands of parts back truncated, so join them first.
  var wasmBytes = new Uint8Array(received);
  var offset = 0;
  for (var i = 0; i < chunks.length; i++) {
    wasmBytes.set(chunks[i], offset);
    offset += chunks[i].length;
  }
  var wasmBlobUrl = URL.createObjectURL(new Blob([wasmBytes], {type: 'application/wasm'}));
  var jsBlobUrl = URL.createObjectURL(new Blob([jsText], {type: 'application/javascript'}));
  return jsBlobUrl + '#' + wasmBlobUrl + '|' + jsBlobUrl;
}"""
)
private external fun fetchStockfishWorkerUrlAsync(
  cdnJsUrl: JsString,
  cdnWasmUrl: JsString,
  onProgress: (Double) -> Unit,
): JsAny

@JsFun("(url) => new Worker(url)") private external fun createWorker(url: JsString): JsAny

@JsFun("(promise, resolve, reject) => promise.then(v => resolve(v), e => reject(String(e)))")
private external fun bridgePromise(
  promise: JsAny,
  resolve: (JsAny) -> Unit,
  reject: (JsString) -> Unit,
)

@JsFun(
  """(worker, callback, onError) => {
  worker.onmessage = (e) => { var d = e.data; if (typeof d === 'string') callback(d); };
  worker.onerror = (e) => { e.preventDefault(); onError(String(e.message || e)); };
}"""
)
private external fun onWorkerMessage(
  worker: JsAny,
  callback: (JsString) -> Unit,
  onError: (JsString) -> Unit,
)

@JsFun("(worker, msg) => worker.postMessage(msg)")
private external fun postToWorker(worker: JsAny, message: JsString)

@JsFun("(worker) => worker.terminate()") private external fun terminateWorker(worker: JsAny)

@JsFun(
  """(workerUrl) => {
  var parts = workerUrl.split('#');
  URL.revokeObjectURL(parts[0]);
  URL.revokeObjectURL(parts[1].split('|')[0]);
}"""
)
private external fun revokeWorkerUrl(workerUrl: JsString)

/**
 * One download of a web engine build in this page. A build is up to ~110 MB, so the page fetches it
 * once and shares its blob URLs with every engine started afterwards.
 */
private class WebDownload(files: StockfishWebFiles) {
  var onProgress: (received: Long) -> Unit = {}
  var onFinish: (error: String?) -> Unit = {}
  var workerUrl: JsString? = null
  val promise: JsAny =
    fetchStockfishWorkerUrlAsync(
      files.jsUrl.toJsString(),
      files.wasmUrl.toJsString(),
      onProgress = { received -> onProgress(received.toLong()) },
    )
}

// The promise is cached rather than its result, so that a start() cancelled mid-download leaves the
// download to the next one instead of discarding it.
private val downloads = HashMap<StockfishWebFiles, WebDownload>()

private fun download(files: StockfishWebFiles): WebDownload =
  downloads[files]
    ?: WebDownload(files).also { download ->
      downloads[files] = download
      bridgePromise(
        download.promise,
        resolve = { url ->
          download.workerUrl = url.unsafeCast<JsString>()
          download.onFinish(null)
        },
        reject = { error ->
          // Forget the failed download so the next start or install retries it.
          if (downloads[files] === download) downloads.remove(files)
          download.onFinish(error.toString())
        },
      )
    }

private suspend fun awaitDownload(download: WebDownload): JsString =
  suspendCancellableCoroutine { cont ->
    bridgePromise(
      download.promise,
      resolve = { value -> cont.resume(value.unsafeCast<JsString>()) },
      reject = { error -> cont.resumeWithException(RuntimeException(error.toString())) },
    )
  }

/** Worker URL of [files]. A download that this call starts reports to [stockfishDownload]. */
private suspend fun startWorkerUrl(files: StockfishWebFiles): JsString {
  downloads[files]?.let {
    return awaitDownload(it)
  }
  val download = download(files)
  val total = files.wasmSizeBytes
  engineDownloadState.value = EngineDownload.InProgress(0, total)
  download.onProgress = { received ->
    engineDownloadState.value = EngineDownload.InProgress(received, total)
  }
  download.onFinish = { error ->
    engineDownloadState.value =
      if (error == null) EngineDownload.Done else EngineDownload.Failed(error)
  }
  return awaitDownload(download)
}

/** Downloads [files] into this page, unless it has them, reporting progress to [onProgress]. */
internal suspend fun fetchWebFiles(
  files: StockfishWebFiles,
  onProgress: (received: Long, total: Long) -> Unit,
) {
  val download = download(files)
  if (download.workerUrl != null) return
  download.onProgress = { received -> onProgress(received, files.wasmSizeBytes) }
  download.onFinish = {}
  try {
    awaitDownload(download)
  } finally {
    download.onProgress = {}
  }
}

/** Whether this page already holds [files]. */
internal fun hasWebFiles(files: StockfishWebFiles): Boolean = downloads[files]?.workerUrl != null

/** Frees the finished downloads of every build except [keep]. Call it with no engine running. */
internal fun releaseWebFilesExcept(keep: StockfishWebFiles?) {
  val released = downloads.filter { (files, download) ->
    files != keep && download.workerUrl != null
  }
  for ((files, download) in released) {
    downloads.remove(files)
    download.workerUrl?.let(::revokeWorkerUrl)
  }
}

internal class WasmRawEngine(private val files: StockfishWebFiles) : RawEngine {
  private var worker: JsAny? = null
  private val messageQueue = ArrayDeque<String>()
  private var pendingContinuation: Continuation<String>? = null
  private var closed = false
  // Set when the worker reports an unrecoverable error. Surfaced to the next (or currently parked)
  // readLine() so an in-flight search() fails instead of hanging forever.
  private var failure: Throwable? = null

  suspend fun start() {
    // Created only once the URL is in hand, so a cancelled start() cannot leave a worker behind.
    val w = createWorker(startWorkerUrl(files))
    onWorkerMessage(
      w,
      callback = { data: JsString ->
        val line = data.toString()
        if (line.isNotEmpty()) {
          val cont = pendingContinuation
          if (cont != null) {
            pendingContinuation = null
            cont.resume(line)
          } else {
            messageQueue.addLast(line)
          }
        }
      },
      onError = { message: JsString ->
        val error = RuntimeException("Stockfish worker error: $message")
        val cont = pendingContinuation
        if (cont != null) {
          pendingContinuation = null
          cont.resumeWithException(error)
        } else {
          failure = error
        }
      },
    )
    worker = w
  }

  override fun send(command: String) {
    worker?.let { postToWorker(it, command.toJsString()) }
  }

  override suspend fun readLine(): String {
    // Surface a worker error that arrived between reads before draining anything else.
    failure?.let {
      failure = null
      throw it
    }
    if (messageQueue.isNotEmpty()) {
      return messageQueue.removeFirst()
    }
    // Once closed, the worker is gone and no further messages will arrive. Return the empty
    // shutdown sentinel instead of suspending on a continuation that would never be resumed,
    // which would hang any in-flight search() read loop.
    if (closed) {
      return ""
    }
    // Cancellable so a cancelled coroutine clears the dangling continuation. With plain
    // suspendCoroutine the continuation would stay referenced after cancellation and the next
    // worker message would resume an already-completed continuation (IllegalStateException).
    return suspendCancellableCoroutine { cont ->
      pendingContinuation = cont
      cont.invokeOnCancellation {
        if (pendingContinuation === cont) {
          pendingContinuation = null
        }
      }
    }
  }

  override fun close() {
    closed = true
    worker?.let { terminateWorker(it) }
    worker = null
    // Wake a read loop already parked in readLine() so an in-flight search() observes shutdown and
    // terminates, mirroring the JVM/JNI path where destroyEngine() signals the same empty line.
    pendingContinuation?.let {
      pendingContinuation = null
      it.resume("")
    }
  }
}
