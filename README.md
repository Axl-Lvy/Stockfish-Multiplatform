# Stockfish Multiplatform

[![Maven Central](https://img.shields.io/maven-central/v/fr.axl-lvy/stockfish-multiplatform?label=Maven%20Central)](https://central.sonatype.com/artifact/fr.axl-lvy/stockfish-multiplatform)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/docs/multiplatform.html)

**The only Kotlin Multiplatform library that bundles the [Stockfish](https://stockfishchess.org/) 18 chess engine as a native library for JVM, Android, iOS, and WebAssembly.** Add one dependency and call the engine from common code: no manual binaries, no UCI subprocess wiring, no per-platform setup.

Stockfish is compiled from source and packaged for every target, so consumers ship a working engine with a single Gradle coordinate.

## Quick start

```kotlin
// Full — the app installs the lite or full engine on demand
implementation("fr.axl-lvy:stockfish-multiplatform:<version>")

// Lite — the small NNUE network is built in, nothing to install
implementation("fr.axl-lvy:stockfish-multiplatform-lite:<version>")
```

With the full artifact, install an engine once (see [Installing the engine](#installing-the-engine)).
`installStockfish()`, `getStockfish()` and `search()` are `suspend` functions, so call them from a
coroutine:

```kotlin
suspend fun bestMove(): String {
  installStockfish(StockfishVariant.LITE) // returns at once when LITE is already installed
  val engine = getStockfish()
  engine.setPosition(fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")
  val result = engine.search(depth = 20)
  return result.bestMove // e.g. "e7e5"
}
```

`getStockfish()` returns a shared singleton, so most apps never close it. If you do call `close()`,
the next `getStockfish()` creates a fresh engine.

## Platforms

| Platform    | Targets                             | How the engine runs                              |
|-------------|-------------------------------------|--------------------------------------------------|
| JVM         | Linux, macOS, Windows (x86_64)      | bundled native library via JNI                   |
| Android     | arm64-v8a, armeabi-v7a, x86_64      | bundled native library via JNI                   |
| iOS         | arm64 device, arm64 + x64 simulator | bundled static library via cinterop              |
| WebAssembly | browser (wasmJs)                    | Web Worker; engine build downloaded once per page |

All targets are implemented and exercised in CI on every change.

## Installing the engine

> **Breaking change in 0.2.0**: the full artifact `stockfish-multiplatform` no longer bundles its
> NNUE networks. Call `installStockfish()` before `getStockfish()`, or depend on
> `stockfish-multiplatform-lite` to keep a built-in engine. The lite artifact is unchanged.

With the full artifact, the app chooses a variant and calls `installStockfish(variant)`. The library
downloads what that variant needs, checks the SHA-256 of each network, and keeps the files across
restarts. Until an install succeeds, `getStockfish()` throws `StockfishNotInstalledException`.

| Variant | JVM and Android download            | WebAssembly download | Strength        |
|---------|-------------------------------------|----------------------|-----------------|
| `LITE`  | small network, 3.5 MB               | lite build, 7.1 MB   | Slightly weaker |
| `FULL`  | small + large networks, 112.4 MB    | full build, 113.0 MB | Maximum         |

The full variant re-evaluates positions with the large network when the small network's evaluation is uncertain, giving it a slight accuracy edge. The lite variant always uses the small network.

```kotlin
installedStockfish.collect { install ->
  when (install) {
    StockfishInstall.None -> showInstallButtons(
      lite = stockfishDownloadSize(StockfishVariant.LITE),
      full = stockfishDownloadSize(StockfishVariant.FULL),
    )
    is StockfishInstall.Installed -> showInstalled(install.variant, stockfishSizeOnDisk())
    is StockfishInstall.BuiltIn -> hideInstallSettings()
  }
}
```

- **Switching**: install the other variant. `LITE` → `FULL` downloads only the large network; `FULL` → `LITE` deletes it without a download. A running engine is closed, and the next `getStockfish()` starts the new variant.
- **Removing**: `uninstallStockfish()` closes the engine and deletes its files.
- **Failures**: a failed or cancelled install changes nothing. A network whose SHA-256 does not match its file name is deleted and the install throws.
- **Storage**: Android keeps the networks in `noBackupFilesDir/stockfish-nnue`, outside cloud backup and outside the cache the system can clear; it deletes the 0.1.x copy in `cacheDir/stockfish-nnue` on first use. The desktop JVM uses `stockfishStorageDirectory`, which defaults to the `stockfish-multiplatform.storageDirectory` system property, else `~/.stockfish-multiplatform/networks`. A browser keeps no file: the page remembers the choice in `localStorage` (key `stockfish-multiplatform.variant`) and downloads the build when its first engine starts.
- **Hosting**: the networks come from the [`networks-sf18`](https://github.com/Axl-Lvy/Stockfish-Multiplatform/releases/tag/networks-sf18) release of this repository, and the web builds from `https://unpkg.com/stockfish@18.0.5/bin/`. Set `stockfishSources` to serve them yourself; `networkBaseUrl` also accepts a `file:` URL.
- **Built in**: iOS and the lite artifact ship their engine. `installedStockfish` is `BuiltIn(variant)`, and `installStockfish()` / `uninstallStockfish()` do nothing.

## WebAssembly setup

Stockfish uses multi-threaded WebAssembly, which requires the browser to have `SharedArrayBuffer` enabled. Browsers only expose `SharedArrayBuffer` when the page is served with specific HTTP headers.

**Kotlin/WASM with webpack** — create `webpack.config.d/headers.js` in your module directory:

```javascript
if (config.devServer) {
  config.devServer.headers = Object.assign(config.devServer.headers || {}, {
    "Cross-Origin-Opener-Policy": "same-origin",
    "Cross-Origin-Embedder-Policy": "credentialless"
  });
}
```

**Production** — configure your web server to add the same headers to all responses:

```
Cross-Origin-Opener-Policy: same-origin
Cross-Origin-Embedder-Policy: credentialless
```

> These headers are a browser requirement for any multi-threaded WebAssembly application, not specific to this library.

> **Runtime download**: on WebAssembly the engine build comes from `stockfishSources` (by default the public CDN `https://unpkg.com/stockfish@18.0.5/bin/`). A page downloads it once, during `installStockfish()` or its first `getStockfish()`; engines created after a `close()` reuse it. That download needs network access, and your Content-Security-Policy must allow the host.

### Download progress

`stockfishDownload` is a `StateFlow<EngineDownload>` you can observe to show a loading indicator while the engine downloads. It goes `NotStarted` → `InProgress(receivedBytes, totalBytes)` → `Done`, or `Failed(message)`, in which case the next `installStockfish()` (or, on WebAssembly, `getStockfish()`) retries. It reports the downloads of `installStockfish()` and, on WebAssembly, the build download of a page's first engine. A built-in engine on JVM, Android, or iOS reports `Done`.

```kotlin
stockfishDownload.collect { download ->
  when (download) {
    is EngineDownload.InProgress -> showProgress(download.fraction)
    EngineDownload.Done -> hideProgress()
    else -> {}
  }
}
```

## Important notes

- **Install first**: with the full artifact, `getStockfish()` throws `StockfishNotInstalledException` until `installStockfish()` succeeds.
- **Singleton**: The native Stockfish bridge uses global static state — only one engine instance can exist per process. `getStockfish()` enforces this by returning the same instance on subsequent calls, unless the previous one was closed.
- **Thread-safety**: The high-level API (`setPosition`, `search`, `setOption`, `postMessage`) is mutex-serialized and safe to call from any coroutine. `stop()` and `unsafePostMessage()` are intentionally unguarded so they can be called while the mutex is held (e.g. to interrupt a search).
- **`stop()` usage**: Because `search()` holds the mutex until the engine emits `bestmove`, `stop()` must be called from a separate coroutine or thread.
- **`close()` behavior**: After `close()`, `isClosed` returns `true` and the next call to `getStockfish()` creates a fresh engine instance.
- **Platform support**: JVM (Linux/macOS/Windows), Android, iOS, and WebAssembly. All targets are implemented and exercised in CI.
- **Closed engine**: calling `setPosition`, `setOption`, `postMessage`, or `search` after `close()` throws `IllegalStateException`. If `close()` is called while a `search()` is in flight, that `search()` throws `IllegalStateException` instead of returning a result.
