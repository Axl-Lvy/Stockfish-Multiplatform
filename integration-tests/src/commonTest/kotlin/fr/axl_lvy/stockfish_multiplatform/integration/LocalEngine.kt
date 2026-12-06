package fr.axl_lvy.stockfish_multiplatform.integration

import fr.axl_lvy.stockfish_multiplatform.StockfishSources
import fr.axl_lvy.stockfish_multiplatform.StockfishVariant
import fr.axl_lvy.stockfish_multiplatform.installStockfish
import fr.axl_lvy.stockfish_multiplatform.stockfishSources

/** Local copies of the engine files on this platform, or `null` when the engine is built in. */
expect fun localEngineSources(): StockfishSources?

/** Installs the full engine from local files, so no test downloads from the internet. */
suspend fun installLocalEngine() {
  localEngineSources()?.let { stockfishSources = it }
  installStockfish(StockfishVariant.FULL)
}
