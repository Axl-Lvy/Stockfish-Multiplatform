package fr.axl_lvy.stockfish_multiplatform

/** Strength of the engine, which decides the networks it needs. */
public enum class StockfishVariant {
  /** Uses only the small network: a much smaller download, slightly weaker play. */
  LITE,

  /** Uses both the big and the small network, for full strength. */
  FULL,
}
