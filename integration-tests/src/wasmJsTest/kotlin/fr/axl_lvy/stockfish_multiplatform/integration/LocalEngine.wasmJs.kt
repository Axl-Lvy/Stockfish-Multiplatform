package fr.axl_lvy.stockfish_multiplatform.integration

import fr.axl_lvy.stockfish_multiplatform.StockfishSources
import fr.axl_lvy.stockfish_multiplatform.StockfishWebFiles

/** The npm engine files that Karma serves from the build folder (see `karma.config.d`). */
actual fun localEngineSources(): StockfishSources? {
  val defaults = StockfishSources()
  return StockfishSources(
    liteWebFiles =
      StockfishWebFiles(
        jsUrl = "/stockfish-test/stockfish-18-lite.js",
        wasmUrl = "/stockfish-test/stockfish-18-lite.wasm",
        wasmSizeBytes = defaults.liteWebFiles.wasmSizeBytes,
      ),
    fullWebFiles =
      StockfishWebFiles(
        jsUrl = "/stockfish-test/stockfish-18.js",
        wasmUrl = "/stockfish-test/stockfish-18.wasm",
        wasmSizeBytes = defaults.fullWebFiles.wasmSizeBytes,
      ),
  )
}
