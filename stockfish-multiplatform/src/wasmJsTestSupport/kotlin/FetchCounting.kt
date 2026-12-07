@file:OptIn(ExperimentalWasmJsInterop::class)

package fr.axl_lvy.stockfish_multiplatform

import kotlin.js.ExperimentalWasmJsInterop

@JsFun(
  """() => {
  globalThis.__fetchCounts = {};
  if (globalThis.__originalFetch) return;
  globalThis.__originalFetch = globalThis.fetch;
  globalThis.fetch = function (input, init) {
    var url = String((input && input.url) || input);
    globalThis.__fetchCounts[url] = (globalThis.__fetchCounts[url] || 0) + 1;
    return globalThis.__originalFetch.call(globalThis, input, init);
  };
}"""
)
private external fun resetFetchCountsJs()

@JsFun("(url) => globalThis.__fetchCounts[url] || 0")
private external fun fetchCountJs(url: JsString): Int

/** Starts counting the page's `fetch` calls from zero. */
internal fun resetFetchCounting() = resetFetchCountsJs()

/** How many times the page fetched [url] since [resetFetchCounting]. */
internal fun fetchCount(url: String): Int = fetchCountJs(url.toJsString())
