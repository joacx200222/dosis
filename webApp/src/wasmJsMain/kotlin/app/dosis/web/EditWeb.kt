package app.dosis.web

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.InkColor
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.schedule.ScheduleText
import app.dosis.core.ui.DosisPalette

private val Blue = Color(DosisPalette.Blue)
private val Pink = Color(DosisPalette.Pink)
private val Muted = Color(DosisPalette.InkMuted)
private val Ink = Color(DosisPalette.Ink)

/** Blue label above a pill field, as in the design. */
@Composable
fun WebField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String? = null, numeric: Boolean = false) {
    Column(modifier) {
        Text(label.uppercase(), color = Blue, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value, { v -> onChange(if (numeric) v.filter { it.isDigit() }.take(5) else v) },
            placeholder = placeholder?.let { { Text(it, color = Muted) } },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Blue, focusedBorderColor = Blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A white card on a dimmed page, like the design's web modals. */
@Composable
fun WebModal(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.92f).widthIn(max = 640.dp).background(Color.White, RoundedCornerShape(24.dp)).padding(36.dp)
                .verticalScroll(rememberScrollState()),
        ) { content() }
    }
}

/** "Tal como la tomas." on the web; [medicine] null creates a new one for the cabinet. */
@Composable
fun EditMedicineDialog(journal: Journal, state: JournalState, medicine: Medicine?, onClose: () -> Unit) {
    val level = medicine?.let { state.stockOf(it) }
    var name by remember { mutableStateOf(medicine?.name.orEmpty()) }
    var strength by remember { mutableStateOf(medicine?.strength.orEmpty()) }
    var have by remember { mutableStateOf(level?.remaining?.toString().orEmpty()) }
    var alertAt by remember { mutableStateOf((level?.alertAt ?: 5).toString()) }
    var appearance by remember { mutableStateOf(medicine?.appearance ?: PillAppearance(PillShape.ROUND, InkColor.BLUE)) }
    var styling by remember { mutableStateOf(false) }
    var refill by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) } // "remove" | "delete"

    WebModal(onClose) {
        Text("Tal como la tomas.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
        Row(Modifier.padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            WebPill(appearance, height = 44.dp, modifier = Modifier.clickable { styling = true })
            Text("Cambiar apariencia", color = Blue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp).clickable { styling = true })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WebField("Nombre", name, { name = it }, Modifier.weight(1f), "Omeprazol")
            WebField("Dosis", strength, { strength = it }, Modifier.weight(1f), "20 mg")
        }
        Text("EXISTENCIAS", color = Blue, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WebField("Tengo", have, { have = it }, Modifier.weight(1f), "No cuento", numeric = true)
            WebField("Avisarme al quedar", alertAt, { alertAt = it }, Modifier.weight(1f), numeric = true)
        }
        Text("Se descuenta una cada vez que registras una toma.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        if (medicine != null && level != null) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WebField("+ Reponer · cuántas trae la caja", refill, { refill = it }, Modifier.weight(1f), "14", numeric = true)
                OutlinedButton(
                    onClick = { refill.toIntOrNull()?.let { journal.refill(medicine.id, it) }; onClose() },
                    enabled = (refill.toIntOrNull() ?: 0) > 0,
                ) { Text("Sumar") }
            }
        }
        if (medicine != null) {
            Text(
                "Tratamiento: " + (ScheduleText.summary(medicine.treatment) ?: "sin horario"),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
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
                    if (haveN != level?.remaining || alertN != level?.alertAt) journal.setStock(target.id, haveN, alertN)
                    onClose()
                },
                enabled = name.isNotBlank(),
            ) { Text(if (medicine == null) "Guardar en mi botiquín" else "Guardar cambios") }
            OutlinedButton(onClick = onClose) { Text("Cancelar") }
        }
        if (medicine != null) {
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                if (medicine.inCabinet) OutlinedButton(onClick = { confirm = "remove" }) { Text("Quitar del botiquín") }
                Text("Borrar medicina y su historial", color = Pink, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { confirm = "delete" })
            }
            when (confirm) {
                "remove" -> ConfirmBox(
                    "¿Quitar ${medicine.name} de tu botiquín?", "Tu historial se queda. Puedes volver a agregarla cuando quieras.", "Quitar", false,
                    onYes = { journal.setInCabinet(medicine.id, false); onClose() }, onNo = { confirm = null },
                )
                "delete" -> ConfirmBox(
                    "¿Borrar ${medicine.name} y su historial?", "Esto no se puede deshacer.", "Borrar", true,
                    onYes = { journal.deleteMedicine(medicine.id); onClose() }, onNo = { confirm = null },
                )
            }
        }
    }
    if (styling) {
        AppearanceDialog(
            (medicine ?: Medicine("new", name.ifBlank { "Nueva medicina" })).copy(appearance = appearance),
            onSave = { appearance = it; styling = false },
            onClose = { styling = false },
        )
    }
}

@Composable
private fun ConfirmBox(title: String, body: String, yes: String, destructive: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).background(Color(DosisPalette.PaperSubtle), RoundedCornerShape(20.dp)).padding(20.dp)) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(body, color = Muted, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onYes,
                colors = if (destructive) ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Ink) else ButtonDefaults.buttonColors(),
            ) { Text(yes) }
            OutlinedButton(onClick = onNo) { Text("Cancelar") }
        }
    }
}
