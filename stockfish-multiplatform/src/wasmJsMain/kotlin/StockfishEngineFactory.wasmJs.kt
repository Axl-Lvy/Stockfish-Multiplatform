package fr.axl_lvy.stockfish_multiplatform

// Until the web store lands, the page keeps fetching its artifact's engine from the CDN.
internal actual fun platformEngineStore(): EngineStore? = null

internal actual val builtInVariant: StockfishVariant = BUNDLED_VARIANT

internal actual suspend fun createStockfishInternal(variant: StockfishVariant): StockfishEngine {
  val raw = WasmRawEngine()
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
