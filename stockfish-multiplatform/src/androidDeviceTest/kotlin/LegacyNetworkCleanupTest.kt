package fr.axl_lvy.stockfish_multiplatform

import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LegacyNetworkCleanupTest {

  @Test
  fun cacheDirLeftoverIsDeleted() = runTest {
    val leftover = File(appContext!!.cacheDir, LEGACY_NETWORK_FOLDER)
    leftover.mkdirs()
    leftover.resolve(SMALL_NETWORK).writeBytes(ByteArray(10))

    stockfishSizeOnDisk()

    leftover.exists() shouldBe false
  }
}
