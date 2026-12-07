@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.dosis.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dosis.core.ui.DosisPalette
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import kotlin.js.Promise

private val Blue = Color(DosisPalette.Blue)
private val Pink = Color(DosisPalette.Pink)
private val Muted = Color(DosisPalette.InkMuted)

private fun pbkdf2Js(pass: String, salt: String, iterations: Int): Promise<JsString> = js(
    """(async function () {
  var enc = new TextEncoder();
  var saltBytes = Uint8Array.from(atob(salt), function (c) { return c.charCodeAt(0); });
  var key = await crypto.subtle.importKey('raw', enc.encode(pass), 'PBKDF2', false, ['deriveBits']);
  var bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt: saltBytes, iterations: iterations }, key, 256);
  return btoa(String.fromCharCode.apply(null, new Uint8Array(bits)));
})()""",
)

private fun randomSaltJs(): String = js("btoa(String.fromCharCode.apply(null, crypto.getRandomValues(new Uint8Array(16))))")
private fun lsGet(key: String): String? = js("(function () { try { return localStorage.getItem(key); } catch (e) { return null; } })()")
private fun lsSet(key: String, value: String): Unit = js("(function () { try { localStorage.setItem(key, value); } catch (e) {} })()")
private fun lsRemove(key: String): Unit = js("(function () { try { localStorage.removeItem(key); } catch (e) {} })()")

/**
 * "Bloquear con clave" on the web: optional, off by default, only in this browser. It keeps
 * people who use the same computer out of the app; the browser's own storage is not encrypted.
 */
object WebLock {
    private const val KEY = "dosis.lock"
    private const val ITERATIONS = 600_000

    fun isSet(): Boolean = lsGet(KEY) != null

    suspend fun set(pass: String) {
        val salt = randomSaltJs()
        lsSet(KEY, "$salt|${pbkdf2Js(pass, salt, ITERATIONS).await<JsString>()}")
    }

    fun clear() = lsRemove(KEY)

    suspend fun check(pass: String): Boolean {
        val (salt, hash) = lsGet(KEY)?.split('|')?.takeIf { it.size == 2 } ?: return true
        return runCatching { pbkdf2Js(pass, salt, ITERATIONS).await<JsString>().toString() == hash }.getOrDefault(false)
    }
}

@Composable
fun WebLockScreen(onUnlocked: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
        Column(Modifier.width(420.dp).padding(32.dp)) {
            Text("dosis", color = Blue, fontSize = 42.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp)
            Text("Tu diario está bloqueado.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, modifier = Modifier.padding(top = 16.dp))
            OutlinedTextField(
                pass, { pass = it; wrong = false },
                placeholder = { Text("Tu clave") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.padding(top = 20.dp).fillMaxWidth(),
            )
            if (wrong) Text("Esa no es la clave.", color = Pink, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        if (WebLock.check(pass)) onUnlocked() else wrong = true
                        busy = false
                    }
                },
                enabled = pass.isNotEmpty() && !busy,
                modifier = Modifier.padding(top = 16.dp),
            ) { Text(if (busy) "Un momento…" else "Desbloquear") }
        }
    }
}

/** The "Bloqueo" part of Ajustes on the web. */
@Composable
fun WebLockSettings() {
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(WebLock.isSet()) }
    var editing by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip("Bloquear con clave", on || editing) {
            if (on) {
                WebLock.clear()
                on = false
            } else {
                editing = !editing
            }
        }
    }
    Text("Opcional. Pide una clave al abrir dosis en este navegador.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    if (editing) {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(pass, { pass = it }, placeholder = { Text("Clave (4 o más)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f))
            OutlinedTextField(repeat, { repeat = it }, placeholder = { Text("Repítela") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        WebLock.set(pass)
                        on = true
                        editing = false
                        pass = ""
                        repeat = ""
                    }
                },
                enabled = pass.length >= 4 && pass == repeat,
            ) { Text("Activar") }
            OutlinedButton(onClick = { editing = false }) { Text("Cancelar") }
        }
    }
}
