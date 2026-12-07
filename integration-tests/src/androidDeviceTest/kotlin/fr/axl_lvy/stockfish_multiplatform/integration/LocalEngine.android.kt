package fr.axl_lvy.stockfish_multiplatform.integration

import androidx.test.platform.app.InstrumentationRegistry
import fr.axl_lvy.stockfish_multiplatform.StockfishSources
import java.io.File

private val NETWORKS = listOf("nn-37f18f62d772.nnue", "nn-c288c895ea92.nnue")

/** Copies the networks packaged in the test APK to a folder and serves them from there. */
actual fun localEngineSources(): StockfishSources? {
  val context = InstrumentationRegistry.getInstrumentation().targetContext
  val dir = File(context.cacheDir, "test-networks").apply { mkdirs() }
  for (name in NETWORKS) {
    val dest = File(dir, name)
    if (dest.isFile) continue
    val input =
      StockfishSources::class.java.getResourceAsStream("/$name")
        ?: error("Missing test network $name")
    input.use { stream -> dest.outputStream().use { stream.copyTo(it) } }
  }
  return StockfishSources(networkBaseUrl = dir.toURI().toString())
}
