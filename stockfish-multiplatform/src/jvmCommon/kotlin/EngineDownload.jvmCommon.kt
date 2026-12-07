package fr.axl_lvy.stockfish_multiplatform

internal actual val initialEngineDownload: EngineDownload =
  if (NETWORKS_BUNDLED) EngineDownload.Done else EngineDownload.NotStarted
