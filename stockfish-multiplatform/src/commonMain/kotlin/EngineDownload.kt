package fr.axl_lvy.stockfish_multiplatform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * State of the engine download.
 *
 * [installStockfish] downloads the networks on JVM and Android. On WebAssembly the engine files are
 * downloaded once per page, by [installStockfish] or by the first [getStockfish]. Built-in engines
 * (iOS, the lite artifact) stay [Done].
 */
public sealed interface EngineDownload {
  /** No download has started yet, or the engine was uninstalled. */
  public data object NotStarted : EngineDownload

  /**
   * The engine is being downloaded.
   *
   * @property receivedBytes bytes received so far
   * @property totalBytes bytes this download fetches
   */
  public data class InProgress(val receivedBytes: Long, val totalBytes: Long) : EngineDownload {
    /** Share of the binary received so far, from 0 to 1. */
    public val fraction: Float
      get() = (receivedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
  }

  /** The engine is available; creating an engine no longer needs the network. */
  public data object Done : EngineDownload

  /**
   * The download failed; nothing changed. Calling [installStockfish] or [getStockfish] again
   * retries it.
   *
   * @property message the failure reported by the platform
   */
  public data class Failed(val message: String) : EngineDownload
}

internal expect val initialEngineDownload: EngineDownload

internal val engineDownloadState = MutableStateFlow(initialEngineDownload)

/** Progress of the engine download, shared by every engine of the process or page. */
public val stockfishDownload: StateFlow<EngineDownload> = engineDownloadState.asStateFlow()
