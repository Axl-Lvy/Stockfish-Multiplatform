@file:OptIn(ExperimentalWasmJsInterop::class)

package fr.axl_lvy.stockfish_multiplatform

import kotlin.js.ExperimentalWasmJsInterop

private const val CHOICE_KEY = "stockfish-multiplatform.variant"

// Storage access throws in some privacy modes; the page then remembers no choice.
@JsFun("(key) => { try { return localStorage.getItem(key); } catch (e) { return null; } }")
private external fun readStorage(key: JsString): JsString?

@JsFun("(key, value) => { try { localStorage.setItem(key, value); } catch (e) {} }")
private external fun writeStorage(key: JsString, value: JsString)

@JsFun("(key) => { try { localStorage.removeItem(key); } catch (e) {} }")
private external fun removeStorage(key: JsString)

/**
 * Remembers the installed variant in `localStorage`. The browser keeps no engine file between
 * pages, so each page downloads the chosen build when its first engine starts.
 */
internal class WebChoiceStore : EngineStore {

  override fun installed(): StockfishVariant? {
    val stored = readStorage(CHOICE_KEY.toJsString())?.toString()
    return StockfishVariant.entries.firstOrNull { it.name == stored }
  }

  override fun downloadSize(target: StockfishVariant, current: StockfishVariant?): Long {
    val files = webFilesOf(target)
    return if (hasWebFiles(files)) 0 else files.wasmSizeBytes
  }

  override suspend fun fetch(
    target: StockfishVariant,
    current: StockfishVariant?,
    onProgress: (received: Long, total: Long) -> Unit,
  ) {
    fetchWebFiles(webFilesOf(target), onProgress)
  }

  override fun remove(keep: StockfishVariant?) {
    if (keep == null) removeStorage(CHOICE_KEY.toJsString())
    else writeStorage(CHOICE_KEY.toJsString(), keep.name.toJsString())
    releaseWebFilesExcept(keep?.let(::webFilesOf))
  }

  override fun sizeOnDisk(): Long = 0
}
