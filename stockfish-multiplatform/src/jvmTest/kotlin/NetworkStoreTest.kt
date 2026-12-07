package fr.axl_lvy.stockfish_multiplatform

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val SMALL_NET = "nn-37f18f62d772.nnue"
private const val BIG_NET = "nn-c288c895ea92.nnue"
private val MOVE_PATTERN = "[a-h][1-8][a-h][1-8].*"

class NetworkStoreTest {

  private lateinit var storage: File

  @BeforeTest
  fun useFreshStorage() {
    storage = createTempDirectory("stockfish-storage").toFile()
    stockfishStorageDirectory = storage
    stockfishSources = StockfishSources(networkBaseUrl = testNetworksUrl())
  }

  @AfterTest fun uninstall() = runTest { uninstallStockfish() }

  @Test
  fun nothingInstalledThrows() = runTest {
    shouldThrow<StockfishNotInstalledException> { getStockfish() }
  }

  @Test
  fun liteInstallFetchesOnlyTheSmallNet() = runTest {
    installStockfish(StockfishVariant.LITE)

    storageFiles() shouldContainExactly listOf(SMALL_NET)
    installedStockfish.value shouldBe StockfishInstall.Installed(StockfishVariant.LITE)
    stockfishSizeOnDisk() shouldBe 3_519_630
  }

  @Test
  fun liteEngineSearches() = runTest {
    installStockfish(StockfishVariant.LITE)

    val bestMove =
      getStockfish().use { engine ->
        engine.setPosition()
        engine.search(depth = 8).bestMove
      }

    bestMove shouldMatch MOVE_PATTERN
  }

  @Test
  fun liteToFullFetchesOnlyTheBigNet() = runTest {
    installStockfish(StockfishVariant.LITE)
    val smallModified = storage.resolve(SMALL_NET).lastModified()

    val size = stockfishDownloadSize(StockfishVariant.FULL)
    installStockfish(StockfishVariant.FULL)

    size shouldBe 108_919_594
    storageFiles() shouldContainExactlyInAnyOrder listOf(SMALL_NET, BIG_NET)
    storage.resolve(SMALL_NET).lastModified() shouldBe smallModified
  }

  @Test
  fun fullToLiteDeletesTheBigNetWithoutDownloading() = runTest {
    installStockfish(StockfishVariant.FULL)

    val size = stockfishDownloadSize(StockfishVariant.LITE)
    installStockfish(StockfishVariant.LITE)

    size shouldBe 0
    storageFiles() shouldContainExactly listOf(SMALL_NET)
  }

  @Test
  fun fullEngineSearches() = runTest {
    installStockfish(StockfishVariant.FULL)

    val bestMove =
      getStockfish().use { engine ->
        engine.setPosition()
        engine.search(depth = 8).bestMove
      }

    bestMove shouldMatch MOVE_PATTERN
  }

  @Test
  fun corruptNetworkIsRefusedAndDeleted() = runTest {
    val source = createTempDirectory("stockfish-corrupt").toFile()
    source.resolve(SMALL_NET).writeBytes(ByteArray(10))
    stockfishSources = StockfishSources(networkBaseUrl = source.toURI().toString())

    shouldThrow<IllegalStateException> { installStockfish(StockfishVariant.LITE) }

    storageFiles() shouldBe emptyList()
    installedStockfish.value shouldBe StockfishInstall.None
    stockfishDownload.value.shouldBeInstanceOf<EngineDownload.Failed>()
  }

  @Test
  fun leftoverTmpFileIsNotInstalledAndIsRemovedByTheNextInstall() = runTest {
    storage.resolve("$SMALL_NET.tmp").writeBytes(ByteArray(10))

    val before = stockfishDownloadSize(StockfishVariant.LITE)
    installStockfish(StockfishVariant.LITE)

    before shouldBe 3_519_630
    storageFiles() shouldContainExactly listOf(SMALL_NET)
  }

  @Test
  fun missingSourceFailsWithoutInstalling() = runTest {
    val empty = createTempDirectory("stockfish-empty").toFile()
    stockfishSources = StockfishSources(networkBaseUrl = empty.toURI().toString())

    shouldThrow<Exception> { installStockfish(StockfishVariant.LITE) }

    installedStockfish.value shouldBe StockfishInstall.None
    storageFiles() shouldBe emptyList()
  }

  @Test
  fun uninstallFreesTheFiles() = runTest {
    installStockfish(StockfishVariant.FULL)

    uninstallStockfish()

    storageFiles() shouldBe emptyList()
    stockfishSizeOnDisk() shouldBe 0
    installedStockfish.value shouldBe StockfishInstall.None
  }

  @Test
  fun installingTheInstalledVariantDownloadsNothing() = runTest {
    installStockfish(StockfishVariant.LITE)
    val smallModified = storage.resolve(SMALL_NET).lastModified()

    installStockfish(StockfishVariant.LITE)

    storage.resolve(SMALL_NET).lastModified() shouldBe smallModified
    stockfishDownload.value shouldBe EngineDownload.Done
  }

  @Test
  fun concurrentInstallsInstallOnce() = runTest {
    val collected = mutableListOf<StockfishInstall>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      installedStockfish.drop(1).toList(collected)
    }

    withContext(Dispatchers.Default) {
      listOf(
          async { installStockfish(StockfishVariant.FULL) },
          async { installStockfish(StockfishVariant.FULL) },
        )
        .awaitAll()
    }

    collected shouldContainExactly listOf(StockfishInstall.Installed(StockfishVariant.FULL))
    storageFiles() shouldContainExactlyInAnyOrder listOf(SMALL_NET, BIG_NET)
  }

  @Test
  fun installWhileSearchingSwitchesVariant() = runTest {
    installStockfish(StockfishVariant.LITE)
    val liteEngine = getStockfish()
    liteEngine.setPosition()
    val search =
      async(Dispatchers.Default) {
        try {
          liteEngine.search(depth = 30)
        } catch (e: CancellationException) {
          null
        }
      }

    installStockfish(StockfishVariant.FULL)
    search.await()
    val bestMove =
      getStockfish().use { engine ->
        engine.setPosition()
        engine.search(depth = 5).bestMove
      }

    liteEngine.isClosed shouldBe true
    bestMove shouldMatch MOVE_PATTERN
  }

  @Test
  fun stalledServerFailsTheDownload() {
    ServerSocket(0).use { server ->
      thread(isDaemon = true) { runCatching { server.accept() } }
      stockfishSources = StockfishSources(networkBaseUrl = "http://127.0.0.1:${server.localPort}/")
      val store = NetworkStore(readTimeout = 300.milliseconds) { storage }
      var failure: Throwable? = null

      val download =
        thread(isDaemon = true) {
          failure =
            runCatching { runBlocking { store.fetch(StockfishVariant.LITE, null) { _, _ -> } } }
              .exceptionOrNull()
        }
      download.join(10_000)

      download.isAlive shouldBe false
      failure.shouldBeInstanceOf<java.net.SocketTimeoutException>()
    }
  }

  @Test
  fun uninstallKeepsFilesThatAreNotNetworks() = runTest {
    storage.resolve("notes.txt").writeText("not a network")
    installStockfish(StockfishVariant.LITE)

    uninstallStockfish()

    storageFiles() shouldContainExactly listOf("notes.txt")
  }

  @Test
  fun networksDeletedFromOutsideFailWithNotInstalled() = runTest {
    installStockfish(StockfishVariant.LITE)
    getStockfish().close()

    storage.resolve(SMALL_NET).delete()

    shouldThrow<StockfishNotInstalledException> { getStockfish() }
    installedStockfish.value shouldBe StockfishInstall.None
  }

  @Test
  fun bigNetworkDeletedFromOutsideStartsTheLiteEngine() = runTest {
    installStockfish(StockfishVariant.FULL)
    getStockfish().close()

    storage.resolve(BIG_NET).delete()
    val bestMove =
      getStockfish().use { engine ->
        engine.setPosition()
        engine.search(depth = 5).bestMove
      }

    installedStockfish.value shouldBe StockfishInstall.Installed(StockfishVariant.LITE)
    bestMove shouldMatch MOVE_PATTERN
  }

  private fun storageFiles(): List<String> = storage.list().orEmpty().sorted()

  private fun testNetworksUrl(): String =
    File(System.getProperty("stockfish.testNetworks")).toURI().toString()
}
