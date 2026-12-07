package app.dosis.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.LocalUndo
import app.dosis.android.ui.components.Chip
import app.dosis.android.ui.components.HairlineDivider
import app.dosis.android.ui.components.LabeledField
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseStatus
import app.dosis.core.time.dayLabel
import app.dosis.core.time.hhmm
import app.dosis.core.time.nowLocal
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

/** Figma "Corregir toma" ("Corrige con calma."): status, day, time, amount and note; or delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrectDoseSheet(journal: Journal, state: JournalState, dose: Dose, onDismiss: () -> Unit) {
    val med = state.medicines[dose.medicineId] ?: return
    val undo = LocalUndo.current
    val today = remember { nowLocal().date }
    var status by remember { mutableStateOf(dose.status) }
    var date by remember { mutableStateOf(dose.at.date) }
    var time by remember { mutableStateOf(dose.at.time) }
    var amount by remember { mutableStateOf(dose.amount.orEmpty()) }
    var note by remember { mutableStateOf(dose.note) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Paper) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Corrige con calma.", style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(med.appearance, height = 28.dp)
                Spacer(Modifier.width(12.dp))
                Text(med.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Label("Estado")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Tomada", status == DoseStatus.TAKEN) { status = DoseStatus.TAKEN }
                Chip("Omitida", status == DoseStatus.SKIPPED) { status = DoseStatus.SKIPPED }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PickerField("Día", date.dayLabel(today), Modifier.weight(1f)) { pickDate = true }
                PickerField("Hora", date.atTime(time).hhmm(), Modifier.weight(1f)) { pickTime = true }
            }
            LabeledField("Cantidad", amount, { amount = it }, Modifier.padding(top = 16.dp), placeholder = "1 tableta")
            Label("Nota")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(noteSummary(note) ?: "Sin nota", color = Ink.Muted, modifier = Modifier.weight(1f))
                Text(
                    if (note == null) "Añadir nota" else "Editar nota",
                    color = Ink.Blue, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { editNote = true }.padding(8.dp),
                )
            }
            HairlineDivider()
            Text(
                "Borrar esta toma",
                color = Ink.Pink,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 20.dp).clickable {
                    journal.deleteDose(dose.id)?.let { removed -> undo("Toma borrada") { journal.restoreDose(removed) } }
                    onDismiss()
                },
            )
            PrimaryButton("Guardar", onClick = {
                journal.updateDose(
                    dose.copy(status = status, at = date.atTime(time), amount = amount.trim().ifEmpty { null }, note = note),
                )
                onDismiss()
            })
        }
    }

    if (pickDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDays() * DAY_MS,
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS <= today.toEpochDays()
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { date = LocalDate.fromEpochDays(it / DAY_MS) }
                    pickDate = false
                }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancelar") } },
        ) { DatePicker(picker) }
    }
    if (pickTime) {
        val picker = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            containerColor = Ink.Paper,
            confirmButton = { TextButton(onClick = { time = LocalTime(picker.hour, picker.minute); pickTime = false }) { Text("Listo") } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancelar") } },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(picker) } },
        )
    }
    if (editNote) {
        NoteSheet(
            medicine = med,
            dose = dose.copy(status = status, at = date.atTime(time)),
            initial = note,
            onSave = { note = it; editNote = false },
            onDismiss = { editNote = false },
        )
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

/** Looks like [LabeledField] but opens a picker. */
@Composable
private fun PickerField(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(bottom = 6.dp))
        Box(
            Modifier.fillMaxWidth().height(56.dp)
                .then(app.dosis.android.ui.components.pillOutline())
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Text(value, style = MaterialTheme.typography.bodyLarge) }
    }
}
