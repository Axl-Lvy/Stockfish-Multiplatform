package fr.axl_lvy.stockfish_multiplatform

import java.io.File

/**
 * Folder where [installStockfish] keeps the networks on the JVM. Set it before the first engine
 * call. Defaults to the system property `stockfish-multiplatform.storageDirectory`, else
 * `~/.stockfish-multiplatform/networks`.
 */
public var stockfishStorageDirectory: File = defaultStorageDirectory()
  set(value) {
    field = value
    refreshInstalledStockfish()
  }

private val jvmStore = NetworkStore { stockfishStorageDirectory }

internal actual fun platformEngineStore(): EngineStore? = if (NETWORKS_BUNDLED) null else jvmStore

internal actual val builtInVariant: StockfishVariant = BUNDLED_VARIANT

internal actual suspend fun createStockfishInternal(variant: StockfishVariant): StockfishEngine {
  val raw = JvmStockfishEngine(variant)
  raw.init()
  return StockfishEngine(raw).also { it.init() }
}

private fun defaultStorageDirectory(): File =
  System.getProperty("stockfish-multiplatform.storageDirectory")?.let(::File)
    ?: File(System.getProperty("user.home"), ".stockfish-multiplatform/networks")
