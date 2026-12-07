package app.dosis.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.Chip
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.theme.Ink
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseNote
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.time.hhmm

/** Quick hints offered in the note; any can be picked, none is required. */
val NoteHints = listOf("Me dio sueño", "Náuseas", "Me sentí mejor", "Dolor de cabeza", "Mareo", "Sin cambios")

/** One line for lists: the text, else the hints, else the mood. */
fun noteSummary(note: DoseNote?): String? = when {
    note == null -> null
    !note.text.isNullOrBlank() -> note.text
    note.chips.isNotEmpty() -> note.chips.joinToString(" · ")
    note.mood != null -> "Ánimo ${note.mood} de 5"
    else -> null
}

/** Figma "Añadir nota" ("¿Cómo te sentiste?"): hints, your own words and how you are now (1–5). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteSheet(medicine: Medicine, dose: Dose, initial: DoseNote?, onSave: (DoseNote?) -> Unit, onDismiss: () -> Unit) {
    var chips by remember { mutableStateOf(initial?.chips.orEmpty()) }
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }
    var mood by remember { mutableStateOf(initial?.mood) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Paper) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("¿Cómo te sentiste?", style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(medicine.appearance, height = 28.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("${medicine.displayName} · ${dose.at.hhmm()}")
                    Text(if (dose.status == DoseStatus.TAKEN) "✓ Tomada" else "— Omitida", color = Ink.Muted)
                }
            }
            Label("Una pista, si te sirve")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteHints.forEach { h ->
                    Chip(h, h in chips) { chips = if (h in chips) chips - h else chips + h }
                }
            }
            Label("Con tus palabras")
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(500) },
                placeholder = { Text("El dolor bajó un poco…", color = Ink.Muted) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            )
            Label("¿Cómo estás ahora?")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { n -> Chip("$n", mood == n) { mood = if (mood == n) null else n } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("Muy mal", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, modifier = Modifier.weight(1f))
                Text("Muy bien", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Guardar nota", onClick = {
                val note = DoseNote(chips, text.trim().ifEmpty { null }, mood)
                onSave(note.takeIf { it.chips.isNotEmpty() || it.text != null || it.mood != null })
            })
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.Blue, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
}
