@file:OptIn(ExperimentalWasmJsInterop::class)

package fr.axl_lvy.stockfish_multiplatform

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val CHOICE_KEY = "stockfish-multiplatform.variant"

@JsFun("(key) => localStorage.getItem(key)")
private external fun storedValue(key: JsString): JsString?

@JsFun("(key, value) => localStorage.setItem(key, value)")
private external fun storeValue(key: JsString, value: JsString)

class WebChoiceStoreTest {

  private fun storeTest(block: suspend TestScope.() -> Unit) =
    runTest(timeout = 5.minutes) {
      uninstallStockfish()
      stockfishSources = testEngineSources()!!
      resetFetchCounting()
      block()
    }

  private fun storedChoice(): String? = storedValue(CHOICE_KEY.toJsString())?.toString()

  private suspend fun searchesAMove() {
    getStockfish().use { engine ->
      engine.setPosition()
      engine.search(depth = 5).bestMove shouldMatch "[a-h][1-8][a-h][1-8].*"
    }
  }

  @Test
  fun installRemembersTheChoice() = storeTest {
    installStockfish(StockfishVariant.LITE)

    storedChoice() shouldBe "LITE"
    installedStockfish.value shouldBe StockfishInstall.Installed(StockfishVariant.LITE)
  }

  @Test
  fun liteEngineSearches() = storeTest {
    installStockfish(StockfishVariant.LITE)

    searchesAMove()
  }

  @Test
  fun fullEngineSearches() = storeTest {
    installStockfish(StockfishVariant.FULL)

    searchesAMove()
  }

  @Test
  fun uninstallForgetsTheChoice() = storeTest {
    installStockfish(StockfishVariant.LITE)

    uninstallStockfish()

    storedChoice() shouldBe null
    installedStockfish.value shouldBe StockfishInstall.None
  }

  @Test
  fun nothingInstalledThrows() = storeTest {
    shouldThrow<StockfishNotInstalledException> { getStockfish() }
  }

  @Test
  fun liteDownloadFetchesTheLiteFilesOnly() = storeTest {
    installStockfish(StockfishVariant.LITE)
    searchesAMove()

    fetchCount(stockfishSources.fullWebFiles.wasmUrl) shouldBe 0
  }

  @Test
  fun unknownStoredValueMeansNothingInstalled() = storeTest {
    storeValue(CHOICE_KEY.toJsString(), "BIG".toJsString())

    WebChoiceStore().installed() shouldBe null
  }
}
