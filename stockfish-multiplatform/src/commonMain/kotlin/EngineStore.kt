package fr.axl_lvy.stockfish_multiplatform

/** Keeps the files of an installable engine on one platform. */
internal interface EngineStore {

  /** The variant whose files are complete and checked, or `null`. */
  fun installed(): StockfishVariant?

  /** Bytes [fetch] downloads to go from [current] to [target]. */
  fun downloadSize(target: StockfishVariant, current: StockfishVariant?): Long

  /** Downloads and checks what [target] needs beyond [current]. Leaves no partial file. */
  suspend fun fetch(
    target: StockfishVariant,
    current: StockfishVariant?,
    onProgress: (received: Long, total: Long) -> Unit,
  )

  /** Deletes every file [keep] does not need; all of them when [keep] is `null`. */
  fun remove(keep: StockfishVariant?)

  /** Bytes the stored files take. */
  fun sizeOnDisk(): Long
}

/** This platform's store, or `null` when the artifact ships its engine built in. */
internal expect fun platformEngineStore(): EngineStore?

/** The engine shipped in the artifact, used when [platformEngineStore] is `null`. */
internal expect val builtInVariant: StockfishVariant
