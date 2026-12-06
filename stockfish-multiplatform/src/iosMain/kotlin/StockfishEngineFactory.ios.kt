package fr.axl_lvy.stockfish_multiplatform

/** The iOS binary embeds its networks, so iOS has nothing to install. */
internal actual fun platformEngineStore(): EngineStore? = null

internal actual val builtInVariant: StockfishVariant = BUNDLED_VARIANT

internal actual suspend fun createStockfishInternal(variant: StockfishVariant): StockfishEngine {
  val raw = IosStockfishEngine()
  raw.init()
  return StockfishEngine(raw).also { it.init() }
}
