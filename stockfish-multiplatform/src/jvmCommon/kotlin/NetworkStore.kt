package fr.axl_lvy.stockfish_multiplatform

import java.io.File
import java.net.URI
import java.security.MessageDigest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Keeps the NNUE networks in [directory], one checked file per network. Other files in [directory]
 * are left alone.
 */
internal class NetworkStore(
  private val connectTimeout: Duration = 15.seconds,
  private val readTimeout: Duration = 30.seconds,
  private val directory: () -> File,
) : EngineStore {

  override fun installed(): StockfishVariant? {
    val dir = directory()
    return when {
      !dir.resolve(SMALL_NETWORK).isFile -> null
      dir.resolve(BIG_NETWORK).isFile -> StockfishVariant.FULL
      else -> StockfishVariant.LITE
    }
  }

  override fun downloadSize(target: StockfishVariant, current: StockfishVariant?): Long =
    missingNetworks(target, current).sumOf { NETWORK_SIZES.getValue(it) }

  override suspend fun fetch(
    target: StockfishVariant,
    current: StockfishVariant?,
    onProgress: (received: Long, total: Long) -> Unit,
  ) =
    withContext(Dispatchers.IO) {
      val missing = missingNetworks(target, current)
      val total = missing.sumOf { NETWORK_SIZES.getValue(it) }
      var done = 0L
      val dir = directory().apply { mkdirs() }
      for (name in missing) {
        val tmp = dir.resolve("$name.tmp")
        try {
          download(name, tmp) { received ->
            ensureActive()
            onProgress(done + received, total)
          }
          if (!tmp.renameTo(dir.resolve(name))) error("Cannot store network $name in $dir")
        } finally {
          tmp.delete()
        }
        done += NETWORK_SIZES.getValue(name)
      }
    }

  override fun remove(keep: StockfishVariant?) {
    val needed = keep?.let(::networksOf).orEmpty()
    val dir = directory()
    for (name in NETWORK_SIZES.keys) {
      dir.resolve("$name.tmp").delete()
      if (name !in needed) dir.resolve(name).delete()
    }
  }

  override fun sizeOnDisk(): Long =
    directory().listFiles()?.filter { it.name in NETWORK_SIZES }?.sumOf { it.length() } ?: 0

  /** Networks [target] needs that [current] does not provide. */
  private fun missingNetworks(target: StockfishVariant, current: StockfishVariant?): List<String> {
    val present = current?.let(::networksOf).orEmpty()
    return networksOf(target).filter { it !in present }
  }

  /** Streams [name] into [tmp], failing unless its SHA-256 matches the hash in its name. */
  private fun download(name: String, tmp: File, onProgress: (Long) -> Unit) {
    val url = URI(stockfishSources.networkBaseUrl.trimEnd('/') + "/" + name).toURL()
    val digest = MessageDigest.getInstance("SHA-256")
    val connection =
      url.openConnection().apply {
        connectTimeout = this@NetworkStore.connectTimeout.inWholeMilliseconds.toInt()
        readTimeout = this@NetworkStore.readTimeout.inWholeMilliseconds.toInt()
      }
    connection.getInputStream().use { input ->
      tmp.outputStream().use { output ->
        val buffer = ByteArray(BUFFER_SIZE)
        var received = 0L
        while (true) {
          val read = input.read(buffer)
          if (read < 0) break
          output.write(buffer, 0, read)
          digest.update(buffer, 0, read)
          received += read
          onProgress(received)
        }
      }
    }
    val hash = digest.digest().joinToString("") { "%02x".format(it) }
    check(hash.startsWith(expectedHashPrefix(name))) { "Corrupt network $name" }
  }

  private companion object {
    const val BUFFER_SIZE = 64 * 1024

    val NETWORK_SIZES =
      mapOf(SMALL_NETWORK to SMALL_NETWORK_SIZE_BYTES, BIG_NETWORK to BIG_NETWORK_SIZE_BYTES)

    fun networksOf(variant: StockfishVariant): List<String> =
      when (variant) {
        StockfishVariant.LITE -> listOf(SMALL_NETWORK)
        StockfishVariant.FULL -> listOf(SMALL_NETWORK, BIG_NETWORK)
      }

    /** Stockfish names a network `nn-<first 12 hex digits of its SHA-256>.nnue`. */
    fun expectedHashPrefix(name: String): String = name.removePrefix("nn-").substringBefore('.')
  }
}
