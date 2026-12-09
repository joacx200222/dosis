package app.dosis.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.ConfirmSheet
import app.dosis.android.ui.components.HairlineDivider
import app.dosis.android.ui.components.LabeledField
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.model.InkColor
import app.dosis.core.schedule.ScheduleText

/**
 * Figma "Editar medicina" ("Tal como la tomas."). With [medicine] null it creates a new one for the
 * cabinet ("+ Nueva medicina"). The count ("Tengo") is the derived amount left; saving a different
 * number starts a new count from now.
 */
@Composable
fun EditMedicineScreen(
    journal: Journal,
    state: JournalState,
    medicine: Medicine?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** A new medicine was saved: open its ficha, where its interaction warnings are. */
    onAdded: (String) -> Unit = { onClose() },
) {
    val level = medicine?.let { state.stockOf(it) }
    var name by remember(medicine?.id) { mutableStateOf(medicine?.name.orEmpty()) }
    var strength by remember(medicine?.id) { mutableStateOf(medicine?.strength.orEmpty()) }
    var have by remember(medicine?.id) { mutableStateOf(level?.remaining?.toString().orEmpty()) }
    var alertAt by remember(medicine?.id) { mutableStateOf((level?.alertAt ?: 5).toString()) }
    var appearance by remember(medicine?.id) { mutableStateOf(medicine?.appearance ?: PillAppearance(PillShape.ROUND, InkColor.BLUE)) }
    var styling by remember { mutableStateOf(false) }
    var refilling by remember { mutableStateOf(false) }
    var treating by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun save() {
        val haveN = have.toIntOrNull()
        val alertN = alertAt.toIntOrNull() ?: 0
        val target = if (medicine == null) {
            journal.addToCabinet(journal.resolve(name, strength.ifBlank { null }).copy(appearance = appearance))
        } else {
            journal.editMedicine(medicine.id, name, strength)
            if (appearance != medicine.appearance) {
                journal.state.value.medicines[medicine.id]?.let { journal.upsertMedicine(it.copy(appearance = appearance)) }
            }
            medicine
        }
        // Only a changed number starts a new count; leaving it as shown keeps the doses counting.
        if (haveN != level?.remaining || alertN != level?.alertAt) journal.setStock(target.id, haveN, alertN)
        if (medicine == null) onAdded(target.id) else onClose()
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text("Tal como la tomas.", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 16.dp))
            Row(Modifier.padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(appearance, height = 48.dp, modifier = Modifier.clickable { styling = true })
                Spacer(Modifier.width(16.dp))
                Text(
                    "Cambiar apariencia",
                    color = Ink.Blue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { styling = true }.padding(vertical = 12.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LabeledField("Nombre", name, { name = it }, Modifier.weight(1f), placeholder = "Omeprazol")
                LabeledField("Dosis", strength, { strength = it }, Modifier.weight(1f), placeholder = "20 mg")
            }
            Text("EXISTENCIAS", style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LabeledField("Tengo", have, { have = it }, Modifier.weight(1f), placeholder = "No cuento", numeric = true)
                LabeledField("Avisarme al quedar", alertAt, { alertAt = it }, Modifier.weight(1f), numeric = true)
            }
            Text(
                "Se descuenta una cada vez que registras una toma.",
                style = MaterialTheme.typography.bodySmall,
                color = Ink.Muted,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (medicine != null && level != null) {
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "+ Reponer",
                        color = Ink.Blue,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { refilling = true }.padding(vertical = 8.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Suma una caja nueva", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                }
            }
            if (medicine != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Tratamiento: " + (ScheduleText.summary(medicine.treatment) ?: "sin horario"),
                        modifier = Modifier.weight(1f),
                    )
                    Text("Cambiar", color = Ink.Blue, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { treating = true }.padding(8.dp))
                }
                HairlineDivider()
                Spacer(Modifier.height(20.dp))
                if (medicine.inCabinet) {
                    OutlinedButton(onClick = { confirmRemove = true }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("Quitar del botiquín")
                    }
                }
                Text(
                    "Borrar medicina y su historial",
                    color = Ink.Pink,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 20.dp).clickable { confirmDelete = true },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        PrimaryButton(
            if (medicine == null) "Guardar en mi botiquín" else "Guardar cambios",
            onClick = ::save,
            enabled = name.isNotBlank(),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
    }

    if (styling) {
        PillAppearanceSheet(
            medicine = (medicine ?: Medicine("new", name.ifBlank { "Nueva medicina" })).copy(appearance = appearance),
            onSave = { appearance = it; styling = false },
            onDismiss = { styling = false },
        )
    }
    if (refilling && medicine != null) RefillDialog(journal, state, medicine) { refilling = false }
    if (treating && medicine != null) {
        ReminderEditorSheet(
            medicine = medicine,
            onSave = { t -> journal.upsertMedicine(medicine.copy(treatment = t, inCabinet = true)); treating = false },
            onDismiss = { treating = false },
            defaults = state.settings,
        )
    }
    if (confirmRemove && medicine != null) {
        ConfirmSheet(
            title = "¿Quitar ${medicine.name} de tu botiquín?",
            body = "Tu historial se queda. Puedes volver a agregarla cuando quieras.",
            confirm = "Quitar",
            destructive = false,
            onConfirm = { journal.setInCabinet(medicine.id, false); confirmRemove = false; onClose() },
            onDismiss = { confirmRemove = false },
        )
    }
    if (confirmDelete && medicine != null) {
        ConfirmSheet(
            title = "¿Borrar ${medicine.name} y su historial?",
            body = "Esto no se puede deshacer.",
            confirm = "Borrar",
            destructive = true,
            onConfirm = { journal.deleteMedicine(medicine.id); confirmDelete = false; onClose() },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** "+ Reponer": how many came in the new box. Remembers the last amount for this medicine. */
@Composable
fun RefillDialog(journal: Journal, state: JournalState, medicine: Medicine, onDismiss: () -> Unit) {
    val last = state.refills.lastOrNull { it.medicineId == medicine.id }?.amount
    var amount by remember { mutableStateOf(last?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ink.Paper,
        title = { Text("Reponer ${medicine.name}", style = MaterialTheme.typography.headlineMedium) },
        text = { LabeledField("¿Cuántas trae la caja?", amount, { amount = it }, numeric = true, placeholder = "14") },
        confirmButton = {
            TextButton(
                onClick = { amount.toIntOrNull()?.let { journal.refill(medicine.id, it) }; onDismiss() },
                enabled = (amount.toIntOrNull() ?: 0) > 0,
            ) { Text("Sumar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
