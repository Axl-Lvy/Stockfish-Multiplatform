package fr.axl_lvy.stockfish_multiplatform

import java.io.File

/** The build sets the property only where the engine is installed, not built in. */
internal actual fun testEngineSources(): StockfishSources? =
  System.getProperty("stockfish.testNetworks")?.let {
    StockfishSources(networkBaseUrl = File(it).toURI().toString())
  }
