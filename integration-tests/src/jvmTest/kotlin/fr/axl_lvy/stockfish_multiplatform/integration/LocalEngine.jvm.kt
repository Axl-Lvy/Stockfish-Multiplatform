package fr.axl_lvy.stockfish_multiplatform.integration

import fr.axl_lvy.stockfish_multiplatform.StockfishSources
import java.io.File

/** The networks that the build downloads (see `integration-tests/build.gradle.kts`). */
actual fun localEngineSources(): StockfishSources? =
  System.getProperty("stockfish.testNetworks")?.let {
    StockfishSources(networkBaseUrl = File(it).toURI().toString())
  }
