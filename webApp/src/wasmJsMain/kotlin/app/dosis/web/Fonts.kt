@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.dosis.web

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.fetch.Response

/** Inter weights served from font/ (fonts/res/font in the repo, made by tools/make_fonts.py). */
private val InterFiles = listOf(
    "regular" to FontWeight.Normal,
    "medium" to FontWeight.Medium,
    "semibold" to FontWeight.SemiBold,
    "bold" to FontWeight.Bold,
    "extrabold" to FontWeight.ExtraBold,
    "black" to FontWeight.Black,
)

private suspend fun fetchBytes(url: String): ByteArray {
    val buffer = window.fetch(url).await<Response>().arrayBuffer().await<ArrayBuffer>()
    val view = Int8Array(buffer)
    return ByteArray(view.length) { view[it] }
}

/** Loads Inter; null if the files can't be fetched (the app then falls back to the default font). */
suspend fun loadInter(): FontFamily? = runCatching {
    coroutineScope {
        InterFiles.map { (name, weight) ->
            async { Font("Inter-$name", fetchBytes("font/inter_$name.ttf"), weight) }
        }.awaitAll()
    }.let { FontFamily(it) }
}.getOrNull()

/** Every Material style in [family], so plain `Text(...)` calls use Inter too. */
fun interTypography(family: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        t.displayLarge.f(), t.displayMedium.f(), t.displaySmall.f(),
        t.headlineLarge.f(), t.headlineMedium.f(), t.headlineSmall.f(),
        t.titleLarge.f(), t.titleMedium.f(), t.titleSmall.f(),
        t.bodyLarge.f(), t.bodyMedium.f(), t.bodySmall.f(),
        t.labelLarge.f(), t.labelMedium.f(), t.labelSmall.f(),
    )
}
