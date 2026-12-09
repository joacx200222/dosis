package app.dosis.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import kotlinx.datetime.atTime
import kotlinx.datetime.LocalTime
import app.dosis.core.model.Dose
import app.dosis.android.ui.components.pillOutline
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.components.LabeledField
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import app.dosis.android.ui.LocalUndo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.components.SeverityTag
import app.dosis.android.ui.theme.Ink
import app.dosis.core.interactions.InteractionReport
import app.dosis.core.interactions.Severity
import app.dosis.core.journal.Journal
import app.dosis.core.model.Medicine
import app.dosis.core.time.hhmm
import app.dosis.core.time.nowLocal

/**
 * Figma "Registrar toma" → "Un momento para ti.". A medicine already in the cabinet is just logged
 * (with Deshacer): its warnings were seen when it was added and stay on its ficha. A new medicine,
 * or one not in the cabinet, shows what the data says about mixing it with the cabinet and,
 * always, alcohol, tobacco, drugs, foods and supplements, with an optional note.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogDoseSheet(journal: Journal, medicine: Medicine, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var at by remember { mutableStateOf(nowLocal()) }
    var amount by remember { mutableStateOf("") }
    var addToCabinet by remember { mutableStateOf(true) }
    var pickTime by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf<Dose?>(null) }
    var noting by remember { mutableStateOf(false) }
    val data by journal.interactionData.collectAsState()
    val undo = LocalUndo.current
    // Decided once, before logging: logging can add it to the cabinet.
    val alreadyInCabinet = remember { journal.state.value.medicines[medicine.id]?.inCabinet == true }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Ink.Paper) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            val dose = logged
            if (dose == null) {
                Text("Cada toma cuenta.", style = MaterialTheme.typography.headlineLarge)
                Row(Modifier.padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(medicine.appearance, height = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(medicine.displayName, style = MaterialTheme.typography.headlineMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LabeledField("Cantidad", amount, { amount = it }, Modifier.weight(1f), placeholder = "1 tableta")
                    Column(Modifier.weight(1f)) {
                        Text("HORA", style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(bottom = 6.dp))
                        Box(
                            Modifier.fillMaxWidth().height(56.dp).then(pillOutline()).clickable { pickTime = true }.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(if (at.date == nowLocal().date) "Hoy · ${at.hhmm()}" else at.hhmm(), style = MaterialTheme.typography.bodyLarge) }
                    }
                }
                if (!medicine.inCabinet) {
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Agregar a mi botiquín")
                            Text("Guardar para encontrarla fácilmente", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                        }
                        Switch(
                            checked = addToCabinet,
                            onCheckedChange = { addToCabinet = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = Ink.Pink),
                        )
                    }
                }
                Text(
                    if (alreadyInCabinet) "Sus avisos de interacción están en su ficha del botiquín."
                    else "Después de registrar, verás la información disponible sobre interacciones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.Muted,
                    modifier = Modifier.padding(top = 20.dp, bottom = 24.dp),
                )
                PrimaryButton("Registrar", onClick = {
                    val d = journal.logDose(
                        medicine, at,
                        addToCabinet = addToCabinet || medicine.inCabinet,
                        amount = amount.trim().ifEmpty { null },
                    )
                    if (alreadyInCabinet) {
                        onDismiss()
                        undo("${medicine.name} registrado · ${d.at.hhmm()}") { journal.deleteDose(d.id) }
                    } else {
                        logged = d
                    }
                })
            } else {
                val saved = journal.state.value.medicines[dose.medicineId] ?: medicine
                Text(
                    "${saved.displayName} registrado · ${dose.at.hhmm()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.Blue,
                )
                Text("Un momento para ti.", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 4.dp))
                InteractionSections(remember(saved, data) { journal.preview(saved) })
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { noting = true }, modifier = Modifier.weight(1f).height(54.dp)) { Text("Añadir nota") }
                    PrimaryButton("Listo", onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (pickTime) {
        val picker = rememberTimePickerState(at.hour, at.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            containerColor = Ink.Paper,
            confirmButton = {
                TextButton(onClick = { at = at.date.atTime(LocalTime(picker.hour, picker.minute)); pickTime = false }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancelar") } },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(picker) } },
        )
    }
    logged?.let { dose ->
        if (noting) {
            NoteSheet(
                medicine = medicine,
                dose = dose,
                initial = null,
                onSave = { note -> note?.let { journal.addNote(dose.id, it) }; noting = false; onDismiss() },
                onDismiss = { noting = false },
            )
        }
    }
}

@Composable
fun InteractionSections(report: InteractionReport) {
    if (!report.dataReady) {
        Text(
            "Cargando datos de interacciones…",
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
    if (report.withCabinet.isNotEmpty()) {
        SectionLabel("Con tu botiquín")
        report.withCabinet.forEach { w ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                SeverityTag(w.interaction.severity)
                Spacer(Modifier.width(8.dp))
                Text("${report.medicine.name} + ${w.other.name}", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "${w.interaction.description} ${w.other.name} está en tu botiquín.",
                style = MaterialTheme.typography.bodySmall,
                color = Ink.Muted,
            )
        }
    }

    SectionLabel("Ten en cuenta siempre")
    if (report.noSubstanceData) {
        Text(
            "Sin datos específicos para esta medicina. Por precaución, considéralo al menos moderado.",
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
        )
    }
    report.alwaysByGroup.forEach { (group, warnings) ->
        Text(
            group.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 16.dp),
        )
        warnings.filter { it.hasData }.forEach { w ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                SeverityTag(w.severity)
                Spacer(Modifier.width(8.dp))
                Text(w.substance.label, style = MaterialTheme.typography.titleMedium)
            }
            Text(w.description ?: "Consulta a tu farmacéutico.", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
        }
        // Every substance is still listed: the ones without data share one "al menos moderada" line.
        val noData = warnings.filterNot { it.hasData }
        if (noData.isNotEmpty() && !report.noSubstanceData) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 10.dp)) {
                SeverityTag(Severity.MODERATE)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(noData.joinToString(" · ") { it.substance.label }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Sin datos específicos. Por precaución, considéralas al menos moderadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink.Muted,
                    )
                }
            }
        } else if (report.noSubstanceData) {
            Text(
                noData.joinToString(" · ") { it.substance.label },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    if (report.sources.isNotEmpty()) {
        Text(
            "Fuente: ${report.sources.joinToString(" · ")}",
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}
