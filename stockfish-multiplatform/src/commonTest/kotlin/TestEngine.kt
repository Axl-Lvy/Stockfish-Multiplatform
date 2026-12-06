package fr.axl_lvy.stockfish_multiplatform

/** Local sources of the engine files for this platform's tests, or `null` when built in. */
internal expect fun testEngineSources(): StockfishSources?

/** Installs [variant] from local files, so no test downloads from the internet. */
internal suspend fun installTestEngine(variant: StockfishVariant = StockfishVariant.FULL) {
  testEngineSources()?.let { stockfishSources = it }
  installStockfish(variant)
}
