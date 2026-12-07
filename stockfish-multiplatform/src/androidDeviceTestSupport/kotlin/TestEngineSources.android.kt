package fr.axl_lvy.stockfish_multiplatform

import java.io.File

/**
 * Copies the networks packaged in the test APK to a folder and serves them from there. The lite
 * artifact packages none, because its engine is built in.
 */
internal actual fun testEngineSources(): StockfishSources? {
  if (NETWORKS_BUNDLED) return null
  val context = appContext ?: error("No Android context in the device test")
  val dir = File(context.cacheDir, "test-networks").apply { mkdirs() }
  for (name in listOf(SMALL_NETWORK, BIG_NETWORK)) {
    val dest = File(dir, name)
    if (dest.isFile) continue
    val input =
      testEngineSourcesClass.getResourceAsStream("/$name") ?: error("Missing test network $name")
    input.use { stream -> dest.outputStream().use { stream.copyTo(it) } }
  }
  return StockfishSources(networkBaseUrl = dir.toURI().toString())
}

private val testEngineSourcesClass = StockfishSources::class.java
