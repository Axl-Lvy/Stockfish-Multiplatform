package fr.axl_lvy.stockfish_multiplatform

import java.io.File
import kotlin.io.path.createTempDirectory

internal class JvmStockfishEngine(variant: StockfishVariant) : JniStockfishEngine(variant) {
  override fun loadNativeLibrary(): String {
    val osName = System.getProperty("os.name").lowercase()
    val libName =
      when {
        osName.contains("mac") -> "libstockfishjni.dylib"
        osName.contains("win") -> "stockfishjni.dll"
        else -> "libstockfishjni.so"
      }
    val tempDir = createTempDirectory("stockfishjni").toFile()
    tempDir.deleteOnExit()
    val lib = File(tempDir, libName)
    javaClass.getResourceAsStream("/stockfish/$libName")?.use { input ->
      lib.outputStream().use { output -> input.copyTo(output) }
    } ?: error("Native library not found: /stockfish/$libName")

    @Suppress("UnsafeDynamicallyLoadedCode") System.load(lib.absolutePath)
    return if (NETWORKS_BUNDLED) {
      extractBundledNetworks(tempDir)
      tempDir.absolutePath
    } else {
      stockfishStorageDirectory.absolutePath
    }
  }

  private fun extractBundledNetworks(dir: File) {
    for (nnue in NNUE_FILES) {
      val dest = File(dir, nnue)
      javaClass.getResourceAsStream("/stockfish/$nnue")?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
      } ?: error("NNUE network not found: /stockfish/$nnue")
      dest.deleteOnExit()
    }
  }
}
