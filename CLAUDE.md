# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Stockfish Multiplatform is a Kotlin Multiplatform library that brings the Stockfish chess engine to **every platform**: Android, iOS, JVM (Linux/macOS/Windows), and WebAssembly (browser). It compiles Stockfish from source via CMake/NDK and bundles it as a native library. Since 0.2.0 the full artifact installs its NNUE networks on demand (`installStockfish(variant)`); the lite artifact and iOS keep a built-in engine.

### Usage

Add the dependency to your project:

```kotlin
implementation("fr.axl-lvy:stockfish-multiplatform:<version>")
```

### API

The library exposes two levels of API through the `StockfishEngine` class (obtained via `getStockfish()`, a singleton — the native layer uses global state):

- **Simple (high-level) API** — Covers most use cases: `setPosition()`, `search()`, `setOption()`, `stop()`. The `search()` function is a suspend function that blocks until the engine returns a `bestmove`, and provides structured results (`SearchResult`, `SearchInfo`, `Score`).
- **Raw API** — For advanced users who need to send any UCI command directly to Stockfish: `postMessage(command)` (suspend, mutex-guarded) sends a raw UCI string, `unsafePostMessage(command)` sends without mutex, and `addMessageListener(listener)` / `removeMessageListener(listener)` let you observe all raw engine output.

## Build Commands

```bash
# Build the library
./gradlew :stockfish-multiplatform:build

# Download Stockfish source and compile native libraries for all platforms
./gradlew :stockfish-multiplatform:DownloadCompile

# Compile JVM native library (requires CMake)
./gradlew :stockfish-multiplatform:compileJvmNative

# Compile Android native library (requires NDK)
./gradlew :stockfish-multiplatform:compileAndroidNative

# Download NNUE network files
./gradlew :stockfish-multiplatform:downloadNnueNetworks

# Download/extract platform-specific resources
./gradlew :stockfish-multiplatform:downloadStockfishIOS
./gradlew :stockfish-multiplatform:extractStockfishWasm

# Run JVM tests
./gradlew :stockfish-multiplatform:jvmTest

# Run Android instrumented tests (requires connected device/emulator)
./gradlew :stockfish-multiplatform:connectedAndroidTest

# Clean (also removes downloaded Stockfish resources and compiled natives)
./gradlew :stockfish-multiplatform:clean

# Publish to Maven Central
./gradlew :stockfish-multiplatform:publishToMavenCentral
```

## Architecture

The library uses Kotlin Multiplatform's `expect`/`actual` pattern:

- **`commonMain/StockfishEngine.kt`** — The main `StockfishEngine` class exposing both the simple and raw APIs. Also defines `SearchResult`, `SearchInfo`, and `Score`.
- **`commonMain/StockfishEngineFactory.kt`** — `suspend fun getStockfish(): StockfishEngine` (singleton) — the entry point for consumers. Wraps `internal expect suspend fun createStockfishInternal(variant)` and throws `StockfishNotInstalledException` when nothing is installed.
- **`commonMain/StockfishInstall.kt`** — the public install API (`installStockfish`, `uninstallStockfish`, `installedStockfish`, `stockfishSources`, sizes). It drives the per-platform `EngineStore` (`commonMain/EngineStore.kt`): `NetworkStore` on JVM and Android (files, SHA-256 check), `WebChoiceStore` on wasm (choice in `localStorage`, build downloaded per page), none on iOS and in the lite artifact (`NETWORKS_BUNDLED` in the generated `ArtifactConfig`).
- **Runtime lite flag** — one native binary serves both variants: `patchStockfishForRuntimeLite` adds `Eval::LiteNet`, which the JNI bridge sets from the variant.
- **`commonMain/RawEngine.kt`** — Internal `RawEngine` interface (send/readLine/close) that platform implementations provide.
- **`commonMain/UciParser.kt`** — Parses UCI info lines and bestmove responses into structured data classes.
- **`jvmCommon`** — Shared source set between `jvmMain` and `androidMain` (both use JNI).
- **Platform `actual` implementations:**
  - `jvmMain` — Loads `libstockfishjni.so`/`.dylib`/`.dll` from JAR resources via JNI.
  - `androidMain` — Same JNI approach; ABI detection (arm64-v8a / armeabi-v7a / x86_64); `androidx.startup` initializer captures `applicationContext` automatically.
  - `iosMain` — cinterop to `cpp/ios_bridge.cpp`, linking the static `libstockfish_ios.a` built by `compileIosNative`.
  - `wasmJsMain` — wraps a Web Worker running the `stockfish` engine build of the chosen variant, fetched at runtime from `stockfishSources` (unpkg by default).

## Stockfish Source & Binaries

Stockfish is **compiled from source** for JVM, Android, and iOS via CMake. The source is downloaded from the official Stockfish GitHub releases (`sf_18`) by `downloadStockfishSource` and placed in `cpp/stockfish/`.

NNUE network files are downloaded to `build/networks/` and are not bundled in the full artifact: apps install them from the `networks-sf18` GitHub release of this repository (a `networks-*` release does not trigger `publish.yml`). Tests install them from `build/networks/` through the `stockfish.testNetworks` system property; the wasm tests install the npm builds that Karma serves at `/stockfish-test/`. The lite artifact still bundles its small network as a resource.

- JVM: native library compiled via CMake → `src/jvmMain/resources/stockfish/libstockfishjni.so`
- Android: native library compiled via NDK CMake → `src/androidMain/jniLibs/<abi>/libstockfishjni.so`
- iOS: static library `libstockfish_ios.a` compiled via CMake, linked through cinterop
- WASM: `stockfish-18[-lite].js`, `stockfish-18[-lite].wasm` fetched at runtime from `stockfishSources`

Nothing is committed to the repo — all binaries/sources are generated by Gradle tasks and cleaned by `clean`.

## Package / Coordinates

- Group: `fr.axl-lvy`
- Artifact: `stockfish-multiplatform` (and `stockfish-multiplatform-lite`)
- Version: see `library.version` in `gradle.properties`
- Package name: `fr.axl_lvy.stockfish_multiplatform`
