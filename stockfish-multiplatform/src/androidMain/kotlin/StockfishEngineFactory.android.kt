package fr.axl_lvy.stockfish_multiplatform

import java.io.File

/** Folder of the networks that versions before on-demand install extracted to `cacheDir`. */
internal const val LEGACY_NETWORK_FOLDER = "stockfish-nnue"

private val androidStore = NetworkStore(directory = ::androidNetworkDirectory)

private val hostFallbackDirectory: File by lazy {
  System.getProperty("stockfish-multiplatform.storageDirectory")?.let(::File)
    ?: kotlin.io.path.createTempDirectory("stockfish-nnue").toFile()
}

/**
 * Folder of the installed networks. `noBackupFilesDir`, because the system can clear `cacheDir`,
 * and cloud backup of `filesDir` has a size limit that the networks exceed. Without a context (host
 * unit tests on a plain JVM) it falls back to the `stockfish-multiplatform.storageDirectory` system
 * property, else a temporary folder.
 */
internal fun androidNetworkDirectory(): File {
  val context = appContext ?: return hostFallbackDirectory
  val legacy = File(context.cacheDir, LEGACY_NETWORK_FOLDER)
  if (legacy.exists()) legacy.deleteRecursively()
  return File(context.noBackupFilesDir, LEGACY_NETWORK_FOLDER)
}

internal actual fun platformEngineStore(): EngineStore? =
  if (NETWORKS_BUNDLED) null else androidStore

internal actual val builtInVariant: StockfishVariant = BUNDLED_VARIANT

internal actual suspend fun createStockfishInternal(variant: StockfishVariant): StockfishEngine {
  val raw = AndroidStockfishEngine(variant)
  raw.init()
  return StockfishEngine(raw).also { it.init() }
}
