package fr.axl_lvy.stockfish_multiplatform

import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.string.shouldMatch
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

class WasmEngineDownloadTest {

  private fun downloadTest(block: suspend TestScope.() -> Unit) =
    runTest(timeout = 5.minutes) {
      installTestEngine()
      resetFetchCounting()
      block()
    }

  private fun runningWasmUrl(): String = webFilesOf(runnableVariant()).wasmUrl

  @Test
  fun recreatingAClosedEngineDoesNotDownloadItAgain() = downloadTest {
    getStockfish().close()
    getStockfish().use { engine ->
      engine.setPosition()
      engine.search(depth = 5).bestMove shouldMatch "[a-h][1-8][a-h][1-8].*"
    }

    fetchCount(runningWasmUrl()) shouldBeLessThanOrEqual 1
  }

  @Test
  fun anEngineCancelledWhileStartingDoesNotDownloadItAgain() = downloadTest {
    val cancelled = async(start = CoroutineStart.UNDISPATCHED) { getStockfish() }
    yield()
    cancelled.cancel()

    getStockfish().use { engine ->
      engine.setPosition()
      engine.search(depth = 5).bestMove shouldMatch "[a-h][1-8][a-h][1-8].*"
    }

    fetchCount(runningWasmUrl()) shouldBeLessThanOrEqual 1
  }
}
