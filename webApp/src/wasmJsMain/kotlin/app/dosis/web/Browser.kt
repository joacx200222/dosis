@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.dosis.web

import kotlinx.coroutines.await
import kotlin.js.Promise

/*
 * Small browser bridges. The journal lives in IndexedDB (key "journal" in store "kv" of database
 * "dosis"), so it survives reloads and is only in this browser. Every bridge fails soft: private
 * windows or blocked storage just mean nothing is saved.
 */

private fun idbGet(key: String): Promise<JsAny?> = js(
    """new Promise(function (resolve) {
  try {
    var open = indexedDB.open('dosis', 1);
    open.onupgradeneeded = function () { open.result.createObjectStore('kv'); };
    open.onerror = function () { resolve(null); };
    open.onsuccess = function () {
      try {
        var req = open.result.transaction('kv', 'readonly').objectStore('kv').get(key);
        req.onsuccess = function () { resolve(req.result === undefined ? null : req.result); };
        req.onerror = function () { resolve(null); };
      } catch (e) { resolve(null); }
    };
  } catch (e) { resolve(null); }
})""",
)

private fun idbPut(key: String, value: String): Promise<JsAny?> = js(
    """new Promise(function (resolve) {
  try {
    var open = indexedDB.open('dosis', 1);
    open.onupgradeneeded = function () { open.result.createObjectStore('kv'); };
    open.onerror = function () { resolve(false); };
    open.onsuccess = function () {
      try {
        var tx = open.result.transaction('kv', 'readwrite');
        tx.objectStore('kv').put(value, key);
        tx.oncomplete = function () { resolve(true); };
        tx.onerror = function () { resolve(false); };
      } catch (e) { resolve(false); }
    };
  } catch (e) { resolve(false); }
})""",
)

/** Prints an HTML document from a hidden iframe; the browser's dialog offers "Guardar como PDF". */
private fun printHtmlJs(html: String): Boolean = js(
    """(function () {
  try {
    var f = document.createElement('iframe');
    f.setAttribute('aria-hidden', 'true');
    f.style.position = 'fixed'; f.style.right = '0'; f.style.bottom = '0';
    f.style.width = '0'; f.style.height = '0'; f.style.border = '0';
    document.body.appendChild(f);
    var d = f.contentWindow.document;
    d.open(); d.write(html); d.close();
    setTimeout(function () {
      f.contentWindow.focus();
      f.contentWindow.print();
      setTimeout(function () { f.remove(); }, 2000);
    }, 300);
    return true;
  } catch (e) { return false; }
})()""",
)

object WebStorage {
    private const val KEY = "journal"

    suspend fun load(): String? = runCatching { idbGet(KEY).await<JsAny?>()?.let { (it as JsString).toString() } }.getOrNull()

    suspend fun save(text: String): Boolean = runCatching { idbPut(KEY, text).await<JsAny?>()?.toString() == "true" }.getOrDefault(false)
}

fun printHtml(html: String): Boolean = runCatching { printHtmlJs(html) }.getOrDefault(false)
