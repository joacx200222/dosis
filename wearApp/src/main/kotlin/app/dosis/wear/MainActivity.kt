package app.dosis.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import app.dosis.core.interactions.InteractionReport
import app.dosis.core.interactions.Severity
import app.dosis.core.journal.Journal
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.time.hhmm
import app.dosis.core.time.nowLocal
import app.dosis.core.ui.DosisPalette

private val WatchBg = Color(DosisPalette.WatchBackground)
private val Pink = Color(DosisPalette.Pink)
private val Blue = Color(DosisPalette.Blue)
private val Yellow = Color(DosisPalette.Yellow)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WearGraph.loadInteractionData()
        // Reminders on the watch need this on Wear OS 4+ (Android 13+).
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { WearApp(WearGraph.journal) }
    }
}

private sealed interface WearScreen {
    data object Register : WearScreen
    data class Search(val query: String) : WearScreen
    data class Logged(val report: InteractionReport, val warnings: Boolean) : WearScreen
}

@Composable
fun WearApp(journal: Journal) {
    var screen by remember { mutableStateOf<WearScreen>(WearScreen.Register) }
    AppScaffold(modifier = Modifier.background(WatchBg)) {
        when (val s = screen) {
            WearScreen.Register -> RegisterScreen(journal, onSearch = { screen = WearScreen.Search(it) }) { med ->
                screen = log(journal, med)
            }
            is WearScreen.Search -> SearchScreen(journal, s.query, onBack = { screen = WearScreen.Register }) { med ->
                screen = log(journal, med)
            }
            is WearScreen.Logged -> LoggedScreen(s.report, s.warnings) { screen = WearScreen.Register }
        }
    }
}

/** Warnings only for a medicine that was not in the cabinet; the rest gets a short confirmation. */
private fun log(journal: Journal, med: Medicine): WearScreen {
    val alreadyInCabinet = journal.state.value.medicines[med.id]?.inCabinet == true
    journal.logDose(med, nowLocal(), addToCabinet = true)
    val saved = journal.state.value.medicines[med.id] ?: med
    return WearScreen.Logged(journal.preview(saved), warnings = !alreadyInCabinet)
}

@Composable
private fun RegisterScreen(journal: Journal, onSearch: (String) -> Unit, onLog: (Medicine) -> Unit) {
    val state by journal.state.collectAsState()
    val listState = rememberScalingLazyListState()
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onSearch)
    }
    val recent = state.recent(3).ifEmpty { state.cabinet.take(3) }
    val next = journal.nextDose(nowLocal())

    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(state = listState, modifier = Modifier.fillMaxSize().background(WatchBg)) {
            item { Text("Registrar toma", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White) }
            if (recent.isEmpty()) {
                item {
                    Text(
                        "Agrega medicinas en el teléfono: aparecen aquí cuando el reloj se sincroniza.",
                        color = Color.White,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            recent.forEachIndexed { i, med ->
                item {
                    Button(
                        onClick = { onLog(med) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (i == 0) ButtonDefaults.buttonColors(containerColor = Pink)
                        else ButtonDefaults.filledTonalButtonColors(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WatchPill(med.appearance, 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(med.displayName, color = Color.White)
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        voice.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es")
                                .putExtra(RecognizerIntent.EXTRA_PROMPT, "¿Qué tomaste?"),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true),
                ) { Text("Buscar por voz", color = Color.White) }
            }
            next?.let {
                item {
                    Text("Próxima: ${it.medicine.name} ${it.at.hhmm()}", color = Yellow, fontSize = 12.sp)
                }
            }
            item { Text("Hoy", fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = 8.dp)) }
            val today = state.dosesOn(nowLocal().date)
            if (today.isEmpty()) {
                item { Text("Nada registrado hoy.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp) }
            }
            today.forEach { d ->
                item {
                    val m = state.medicines[d.medicineId]
                    Text(
                        "${d.at.hhmm()}  ${m?.name ?: "?"}  ${if (d.status == DoseStatus.TAKEN) "✓" else "—"}",
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

/** What the voice search heard: matches from the cabinet and the catalog, or log it as said. */
@Composable
private fun SearchScreen(journal: Journal, query: String, onBack: () -> Unit, onLog: (Medicine) -> Unit) {
    val listState = rememberScalingLazyListState()
    val matches = remember(query) { journal.suggest(query).take(5) }
    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(state = listState, modifier = Modifier.fillMaxSize().background(WatchBg)) {
            item { Text("«$query»", fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center) }
            matches.forEach { med ->
                item {
                    Button(onClick = { onLog(med) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors()) {
                        Text(med.displayName, color = Color.White)
                    }
                }
            }
            item {
                Button(onClick = { onLog(journal.resolve(query)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Pink)) {
                    Text("Registrar «${query.trim()}»", color = Color.White)
                }
            }
            item { Button(onClick = onBack, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors()) { Text("Volver") } }
        }
    }
}

/** Short warning list, right after logging; full detail lives on the phone. */
@Composable
private fun LoggedScreen(report: InteractionReport, warnings: Boolean, onDone: () -> Unit) {
    val listState = rememberScalingLazyListState()
    val majors = report.alwaysConsider.filter { it.severity == Severity.MAJOR }.map { it.substance.label }
    val moderates = report.alwaysConsider.filter { it.severity == Severity.MODERATE && it.hasData }.map { it.substance.label }
    val noData = report.alwaysConsider.count { !it.hasData }

    ScreenScaffold(scrollState = listState) {
        ScalingLazyColumn(state = listState, modifier = Modifier.fillMaxSize().background(WatchBg)) {
            item {
                Text(
                    "✓ ${report.medicine.name} registrado",
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
            if (warnings) {
                report.withCabinet.forEach { w ->
                    item { WarningBar(w.interaction.severity, "${w.other.name} (botiquín)") }
                }
                if (majors.isNotEmpty()) item { WarningBar(Severity.MAJOR, majors.joinToString(" / ")) }
                if (moderates.isNotEmpty()) item { WarningBar(Severity.MODERATE, moderates.joinToString(" / ")) }
                if (noData > 0) item { WarningBar(Severity.MODERATE, "$noData más sin datos") }
                if (!report.dataReady) item { Text("Cargando datos…", color = Color.White, fontSize = 11.sp) }
                item { Text("Ver todo en el teléfono →", color = Blue, fontSize = 12.sp) }
            }
            item { Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Listo") } }
        }
    }
}

@Composable
private fun WarningBar(severity: Severity, text: String) {
    val bg = Color(DosisPalette.severity(severity))
    Text(
        "${severity.symbol} ${severity.label} · $text",
        color = Color.Black,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().background(bg, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun WatchPill(appearance: PillAppearance, height: Dp) {
    val a = Color(DosisPalette.ink(appearance.primary))
    val b = Color(DosisPalette.ink(appearance.secondary ?: appearance.primary))
    val w = if (appearance.shape == PillShape.CAPSULE || appearance.shape == PillShape.OVAL) height * 2 else height
    Canvas(Modifier.size(w, height)) {
        val r = CornerRadius(size.height / 2)
        clipRect(right = size.width / 2) { drawRoundRect(a, cornerRadius = r) }
        clipRect(left = size.width / 2) { drawRoundRect(b, cornerRadius = r) }
    }
}
