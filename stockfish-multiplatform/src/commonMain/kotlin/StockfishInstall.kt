package fr.axl_lvy.stockfish_multiplatform

import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val SMALL_NETWORK = "nn-37f18f62d772.nnue"
internal const val SMALL_NETWORK_SIZE_BYTES = 3_519_630L
internal const val BIG_NETWORK = "nn-c288c895ea92.nnue"
internal const val BIG_NETWORK_SIZE_BYTES = 108_919_594L

internal const val DEFAULT_NETWORK_BASE_URL =
  "https://github.com/Axl-Lvy/Stockfish-Multiplatform/releases/download/networks-sf18/"

internal val LITE_CDN_FILES =
  StockfishWebFiles(
    jsUrl = "https://unpkg.com/stockfish@18.0.5/bin/stockfish-18-lite.js",
    wasmUrl = "https://unpkg.com/stockfish@18.0.5/bin/stockfish-18-lite.wasm",
    wasmSizeBytes = 7_093_151L,
  )

internal val FULL_CDN_FILES =
  StockfishWebFiles(
    jsUrl = "https://unpkg.com/stockfish@18.0.5/bin/stockfish-18.js",
    wasmUrl = "https://unpkg.com/stockfish@18.0.5/bin/stockfish-18.wasm",
    wasmSizeBytes = 113_007_340L,
  )

/** What the engine can run on this device now. */
public sealed interface StockfishInstall {
  /** No engine is installed: [getStockfish] fails until [installStockfish] succeeds. */
  public data object None : StockfishInstall

  /** [variant] was installed with [installStockfish]. */
  public data class Installed(val variant: StockfishVariant) : StockfishInstall

  /** The artifact ships [variant] itself, so there is nothing to install or delete. */
  public data class BuiltIn(val variant: StockfishVariant) : StockfishInstall
}

/** Thrown by [getStockfish] when no engine is installed. */
public class StockfishNotInstalledException :
  IllegalStateException("No Stockfish engine is installed: call installStockfish first")

/**
 * The two files of a WebAssembly engine build.
 *
 * @property wasmSizeBytes size of the `.wasm` file, used to report download progress
 */
public data class StockfishWebFiles(
  val jsUrl: String,
  val wasmUrl: String,
  val wasmSizeBytes: Long,
)

/**
 * Where [installStockfish] downloads the engine from. Override it to self-host the files or to
 * serve them locally in tests.
 *
 * @property networkBaseUrl folder URL that holds the `.nnue` networks (JVM and Android); a `file:`
 *   URL is valid
 * @property liteWebFiles engine files for [StockfishVariant.LITE] (WebAssembly)
 * @property fullWebFiles engine files for [StockfishVariant.FULL] (WebAssembly)
 */
public data class StockfishSources(
  val networkBaseUrl: String = DEFAULT_NETWORK_BASE_URL,
  val liteWebFiles: StockfishWebFiles = LITE_CDN_FILES,
  val fullWebFiles: StockfishWebFiles = FULL_CDN_FILES,
)

/** Sources used by the next [installStockfish] and, on WebAssembly, by the next engine start. */
@Volatile public var stockfishSources: StockfishSources = StockfishSources()

private val installState: MutableStateFlow<StockfishInstall> by lazy {
  MutableStateFlow(readInstall())
}

/** What the engine can run on this device now. */
public val installedStockfish: StateFlow<StockfishInstall>
  get() = installState.asStateFlow()

private val installMutex = Mutex()

/**
 * Downloads and checks what [variant] needs beyond the installed engine, then makes it the engine
 * [getStockfish] returns. Progress goes to [stockfishDownload]. Does nothing when [variant] is
 * already installed or the engine is built in. A running engine is closed.
 *
 * @throws Exception when the download or the check fails; nothing changes then
 */
public suspend fun installStockfish(variant: StockfishVariant) {
  val store = platformEngineStore() ?: return
  installMutex.withLock {
    val current = (installState.value as? StockfishInstall.Installed)?.variant
    if (current == variant) return
    val size = store.downloadSize(variant, current)
    if (size > 0) engineDownloadState.value = EngineDownload.InProgress(0, size)
    try {
      store.fetch(variant, current) { received, total ->
        engineDownloadState.value = EngineDownload.InProgress(received, total)
      }
    } catch (e: CancellationException) {
      store.remove(keep = current)
      engineDownloadState.value = EngineDownload.NotStarted
      throw e
    } catch (e: Exception) {
      store.remove(keep = current)
      engineDownloadState.value = EngineDownload.Failed(e.message ?: e.toString())
      throw e
    }
    replaceEngine {
      store.remove(keep = variant)
      installState.value = StockfishInstall.Installed(variant)
    }
    engineDownloadState.value = EngineDownload.Done
  }
}

/** Closes the engine and deletes its files. Does nothing when the engine is built in. */
public suspend fun uninstallStockfish() {
  val store = platformEngineStore() ?: return
  installMutex.withLock {
    replaceEngine {
      store.remove(keep = null)
      installState.value = StockfishInstall.None
    }
    engineDownloadState.value = EngineDownload.NotStarted
  }
}

/** Bytes [installStockfish] would download for [variant] now; `0` when nothing is needed. */
public fun stockfishDownloadSize(variant: StockfishVariant): Long {
  val store = platformEngineStore() ?: return 0
  val current = (installedStockfish.value as? StockfishInstall.Installed)?.variant
  return if (current == variant) 0 else store.downloadSize(variant, current)
}

/** Bytes the installed engine takes on disk; `0` on WebAssembly and when built in. */
public fun stockfishSizeOnDisk(): Long = platformEngineStore()?.sizeOnDisk() ?: 0

/** Re-reads the installed engine, after the storage location changed. */
internal fun refreshInstalledStockfish() {
  installState.value = readInstall()
}

private fun readInstall(): StockfishInstall {
  val store = platformEngineStore() ?: return StockfishInstall.BuiltIn(builtInVariant)
  return store.installed()?.let { StockfishInstall.Installed(it) } ?: StockfishInstall.None
}

/**
 * Variant [getStockfish] starts, or throws when nothing is installed. Files deleted from outside
 * this process downgrade the install first, because Stockfish exits the process when a network it
 * was given is missing.
 */
internal fun runnableVariant(): StockfishVariant {
  dropMissingNetworks()
  return when (val install = installedStockfish.value) {
    StockfishInstall.None -> throw StockfishNotInstalledException()
    is StockfishInstall.Installed -> install.variant
    is StockfishInstall.BuiltIn -> install.variant
  }
}

private fun dropMissingNetworks() {
  val store = platformEngineStore() ?: return
  val expected = (installState.value as? StockfishInstall.Installed)?.variant ?: return
  val onDisk = store.installed()
  if (onDisk == expected || onDisk == StockfishVariant.FULL) return
  installState.value = onDisk?.let { StockfishInstall.Installed(it) } ?: StockfishInstall.None
}
