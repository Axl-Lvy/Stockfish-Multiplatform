package fr.axl_lvy.stockfish_multiplatform

internal abstract class JniStockfishEngine(private val variant: StockfishVariant) : RawEngine {
  private external fun startEngine(nnuePath: String?, lite: Boolean)

  private external fun nativeSendCommand(cmd: String)

  private external fun readOutput(): String

  private external fun destroyEngine()

  protected abstract fun loadNativeLibrary(): String?

  fun init() {
    val nnuePath = loadNativeLibrary()
    startEngine(nnuePath, lite = variant == StockfishVariant.LITE)
  }

  override fun send(command: String) = nativeSendCommand(command)

  override suspend fun readLine(): String = readOutput()

  override fun close() {
    destroyEngine()
  }
}
