package fr.axl_lvy.stockfish_multiplatform

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class BuiltInTest {

  @Test
  fun liteArtifactIsBuiltIn() {
    installedStockfish.value shouldBe StockfishInstall.BuiltIn(StockfishVariant.LITE)
  }

  @Test
  fun installAndUninstallDoNothing() = runTest {
    installStockfish(StockfishVariant.FULL)
    uninstallStockfish()

    installedStockfish.value shouldBe StockfishInstall.BuiltIn(StockfishVariant.LITE)
    stockfishDownloadSize(StockfishVariant.FULL) shouldBe 0
    stockfishSizeOnDisk() shouldBe 0
  }

  @Test
  fun liteEngineSearchesWithoutAnInstall() = runTest {
    testEngineSources()?.let { stockfishSources = it }

    getStockfish().use { engine ->
      engine.setPosition()
      engine.search(depth = 5).bestMove shouldMatch "[a-h][1-8][a-h][1-8].*"
    }
  }
}
