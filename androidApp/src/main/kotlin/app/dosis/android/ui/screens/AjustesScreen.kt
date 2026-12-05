package app.dosis.android.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.dosis.android.export.PdfExport
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import app.dosis.core.export.JournalReport
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.ReminderLevel
import app.dosis.core.time.nowLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Export periods: label and days back (null = since the first logged dose). */
private enum class Period(val label: String, val days: Int?) {
    MONTH("30 días", 30),
    QUARTER("3 meses", 90),
    ALL("Todo", null),
}

@Composable
fun AjustesScreen(journal: Journal, state: JournalState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = state.settings
    var name by remember { mutableStateOf(settings.name.orEmpty()) }
    var period by remember { mutableStateOf(Period.MONTH) }
    var exporting by remember { mutableStateOf(false) }
    val data by journal.interactionData.collectAsState()

    fun range(): Pair<LocalDate, LocalDate> {
        val today = nowLocal().date
        val from = period.days?.let { today.minus(DatePeriod(days = it - 1)) }
            ?: state.doses.minOfOrNull { it.at.date } ?: today
        return from to today
    }

    val createPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exporting = true
        scope.launch {
            val (from, to) = range()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val report = JournalReport.build(journal, from, to, nowLocal())
                    context.contentResolver.openOutputStream(uri)!!.use { PdfExport.write(report, it) }
                }.isSuccess
            }
            exporting = false
            Toast.makeText(context, if (ok) "PDF guardado" else "No se pudo guardar el PDF", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)
            .widthIn(max = 640.dp),
    ) {
        Text("Ajustes.", style = MaterialTheme.typography.displayLarge)

        SectionLabel("Tu nombre")
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                journal.updateSettings { s -> s.copy(name = it.trim().ifEmpty { null }) }
            },
            placeholder = { Text("Opcional, para saludarte") },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel("Recordatorios nuevos")
        Text("Así empieza cada recordatorio que crees; luego puedes cambiarlo en cada medicina.", color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val strong = settings.defaultReminderLevel == ReminderLevel.STRONG
            FilterChip(
                selected = !strong,
                onClick = { journal.updateSettings { it.copy(defaultReminderLevel = ReminderLevel.SOFT) } },
                label = { Text("Aviso suave") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink.Blue, selectedLabelColor = Ink.Paper),
            )
            FilterChip(
                selected = strong,
                onClick = { journal.updateSettings { it.copy(defaultReminderLevel = ReminderLevel.STRONG) } },
                label = { Text("Aviso fuerte") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink.Pink),
            )
        }
        ToggleRow("Repetir a los 30 min si no la registras", settings.defaultFollowUpMinutes != null) { on ->
            journal.updateSettings { it.copy(defaultFollowUpMinutes = if (on) 30 else null) }
        }

        SectionLabel("Exportar PDF")
        Text(
            "Un resumen para tu médico o farmacéutico: botiquín, horarios, cumplimiento, tomas con notas e interacciones.",
            color = Ink.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { p ->
                FilterChip(
                    selected = period == p,
                    onClick = { period = p },
                    label = { Text(p.label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink.Yellow),
                )
            }
        }
        Button(
            onClick = {
                val (_, to) = range()
                createPdf.launch("dosis-$to.pdf")
            },
            enabled = !exporting,
            colors = ButtonDefaults.buttonColors(containerColor = Ink.Pink),
            modifier = Modifier.padding(top = 8.dp),
        ) { Text(if (exporting) "Generando…" else "Exportar PDF") }

        SectionLabel("Reloj")
        Text(
            "El diario se sincroniza solo con tu reloj Wear OS cuando están conectados. " +
                "Lo que registres en uno aparece en el otro.",
            color = Ink.Muted,
            style = MaterialTheme.typography.bodySmall,
        )

        SectionLabel("Datos de interacciones")
        Text(
            data?.builtOn?.takeIf { it.isNotBlank() }?.let { "Generados el $it." } ?: "Cargando…",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "DDInter 2.0 (CC BY-NC-SA 4.0), fichas técnicas de la FDA (openFDA), TripSit, CIMA (AEMPS), " +
                "INVIMA, RxNorm y tablas propias de dosis.",
            color = Ink.Muted,
            style = MaterialTheme.typography.bodySmall,
        )

        SectionLabel("Aviso")
        Text(
            "dosis es un diario personal y no reemplaza a un médico ni a un farmacéutico. " +
                "Los avisos son una referencia general y pueden estar incompletos.",
            color = Ink.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = { journal.updateSettings { it.copy(onboarded = false) } }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Ver la bienvenida otra vez")
        }
        Spacer(Modifier.height(24.dp))
    }
}
