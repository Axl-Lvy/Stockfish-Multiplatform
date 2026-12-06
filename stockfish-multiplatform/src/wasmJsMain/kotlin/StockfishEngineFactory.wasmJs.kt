package fr.axl_lvy.stockfish_multiplatform

private val webStore = WebChoiceStore()

internal actual fun platformEngineStore(): EngineStore? = if (NETWORKS_BUNDLED) null else webStore

internal actual val builtInVariant: StockfishVariant = BUNDLED_VARIANT

/** The web engine files of [variant] in the current [stockfishSources]. */
internal fun webFilesOf(variant: StockfishVariant): StockfishWebFiles =
  when (variant) {
    StockfishVariant.LITE -> stockfishSources.liteWebFiles
    StockfishVariant.FULL -> stockfishSources.fullWebFiles
  }

internal actual suspend fun createStockfishInternal(variant: StockfishVariant): StockfishEngine {
  val raw = WasmRawEngine(webFilesOf(variant))
  raw.start()
  val engine = StockfishEngine(raw)
  try {
    engine.init()
  } catch (e: Throwable) {
    engine.close()
    throw e
  }
  return engine
}
