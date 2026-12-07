package fr.axl_lvy.stockfish_multiplatform

/** The npm engine files that Karma serves from the build folder (see `karma.config.d`). */
internal actual fun testEngineSources(): StockfishSources? =
  StockfishSources(
    liteWebFiles =
      LITE_CDN_FILES.copy(
        jsUrl = "/stockfish-test/stockfish-18-lite.js",
        wasmUrl = "/stockfish-test/stockfish-18-lite.wasm",
      ),
    fullWebFiles =
      FULL_CDN_FILES.copy(
        jsUrl = "/stockfish-test/stockfish-18.js",
        wasmUrl = "/stockfish-test/stockfish-18.wasm",
      ),
  )
