package app.dosis.android.ui.screens

import androidx.compose.foundation.clickable
import app.dosis.android.ui.theme.NavIcons
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.LocalUndo
import app.dosis.android.ui.components.HairlineDivider
import app.dosis.android.ui.components.MedicineRow
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.time.hhmm
import app.dosis.core.time.longSpanishDate
import app.dosis.core.time.nowLocal

@Composable
fun HoyScreen(
    journal: Journal,
    state: JournalState,
    twoPane: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pending by remember { mutableStateOf<Medicine?>(null) }
    var correcting by remember { mutableStateOf<Dose?>(null) }

    if (twoPane) {
        Row(modifier.fillMaxSize().padding(32.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            QuickLog(journal, state, onPick = { pending = it }, modifier = Modifier.weight(1f))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { TodayTimeline(state) { correcting = it } }
        }
    } else {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
            QuickLog(journal, state, onPick = { pending = it }, onOpenSettings = onOpenSettings)
            TodayTimeline(state) { correcting = it }
        }
    }

    correcting?.let { d -> CorrectDoseSheet(journal, state, d, onDismiss = { correcting = null }) }

    pending?.let { med ->
        LogDoseSheet(
            journal = journal,
            medicine = med,
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun QuickLog(
    journal: Journal,
    state: JournalState,
    onPick: (Medicine) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val now = nowLocal()

    Column(modifier) {
        if (onOpenSettings != null) {
            // Phone: logo and the Ajustes gear. On the tablet both live in the side rail.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("dosis", style = MaterialTheme.typography.headlineMedium, color = Ink.Blue, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) { Icon(NavIcons.Ajustes, contentDescription = "Ajustes", tint = Ink.Blue, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(8.dp))
        } else {
            SectionLabel("Tu diario personal")
        }
        val name = state.settings.name?.takeIf { it.isNotBlank() }
        Text(if (name != null) "Hola, $name. ¿Cómo vas?" else "Hola, ¿cómo vas?", style = MaterialTheme.typography.headlineLarge)
        Text(now.longSpanishDate(), style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
        ReminderSetupCard(state)
        Spacer(Modifier.height(24.dp))
        Text("¿Qué tomaste?", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Busca una medicina") },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Blue, focusedBorderColor = Ink.Blue),
            modifier = Modifier.fillMaxWidth(),
        )

        if (query.isNotBlank()) {
            val results = journal.suggest(query)
            results.forEach { m ->
                Row(Modifier.fillMaxWidth().clickable { onPick(m); query = "" }) {
                    MedicineRow(
                        m.appearance, m.displayName,
                        when {
                            m.inCabinet -> "En tu botiquín"
                            journal.isBrandName(m) -> journal.ingredientNames(m).joinToString(" + ")
                            m.id.startsWith(Journal.LEXICON_ID) -> "Medicina conocida"
                            else -> null
                        },
                    )
                }
            }
            Text(
                "+ Registrar \"${query.trim()}\" como nueva medicina",
                color = Ink.Blue,
                modifier = Modifier.padding(vertical = 12.dp).clickable { onPick(journal.resolve(query)); query = "" },
            )
        } else {
            SectionLabel("Tus recientes · toca para registrar")
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                state.recent(3).forEach { m ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onPick(m) },
                    ) {
                        Pill(m.appearance, height = 32.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(m.name, style = MaterialTheme.typography.bodySmall)
                        m.strength?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Ink.Muted) }
                    }
                }
            }
        }

        journal.nextDose(now)?.let { next ->
            val undo = LocalUndo.current
            SectionLabel("Próxima toma · programada")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(next.medicine.appearance, height = 18.dp)
                Spacer(Modifier.width(10.dp))
                Text("${next.medicine.displayName} · ${next.at.hhmm()}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                // "Hoy no la necesito": log it as skipped at its planned time.
                Text(
                    "Omitir",
                    color = Ink.Blue,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) {
                        val d = journal.logDose(next.medicine, next.at, addToCabinet = false, status = DoseStatus.SKIPPED)
                        undo("${next.medicine.name} omitida") { journal.deleteDose(d.id) }
                    }.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TodayTimeline(state: JournalState, onEdit: (Dose) -> Unit) {
    val today = nowLocal().date
    val doses = state.dosesOn(today)
    SectionLabel("Hoy")
    if (doses.isEmpty()) {
        Text("Todavía no registras nada hoy.", color = Ink.Muted)
    }
    doses.forEach { d ->
        DoseRow(state, d) { onEdit(d) }
        HairlineDivider()
    }
    state.lowStock.forEach { (m, level) ->
        Text(
            "Te quedan ${level.remaining} de ${m.name}",
            color = Ink.Blue,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** One logged dose; tapping it (or the pen) opens "Corregir toma". */
@Composable
fun DoseRow(state: JournalState, d: Dose, onEdit: (() -> Unit)? = null) {
    val m = state.medicines[d.medicineId] ?: return
    Row(if (onEdit != null) Modifier.fillMaxWidth().clickable(onClick = onEdit) else Modifier.fillMaxWidth()) {
        MedicineRow(
            appearance = m.appearance,
            title = m.displayName,
            subtitle = noteSummary(d.note),
            leading = d.at.hhmm(),
            trailing = {
                Text(
                    if (d.status == DoseStatus.TAKEN) "✓ Tomada" else "— Omitida",
                    color = if (d.status == DoseStatus.TAKEN) Ink.Blue else Ink.Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (onEdit != null) {
                    Icon(NavIcons.Editar, contentDescription = "Corregir toma", tint = Ink.Blue, modifier = Modifier.padding(start = 12.dp).size(20.dp))
                }
            },
        )
    }
}
