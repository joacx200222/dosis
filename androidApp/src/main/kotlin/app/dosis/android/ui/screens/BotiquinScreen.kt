package app.dosis.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.BackHeader
import app.dosis.android.ui.components.ConstancyBlock
import app.dosis.android.ui.components.HairlineDivider
import app.dosis.android.ui.components.MedicineRow
import app.dosis.android.ui.components.Pill
import app.dosis.android.ui.components.PrimaryButton
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Medicine
import app.dosis.core.schedule.ScheduleText

/** What the Botiquín pane shows besides the list. */
private sealed interface Pane {
    data class Detail(val id: String) : Pane
    data class Edit(val id: String) : Pane
    data object New : Pane
}

@Composable
fun BotiquinScreen(journal: Journal, state: JournalState, twoPane: Boolean, modifier: Modifier = Modifier) {
    var paneKey by rememberSaveable { mutableStateOf<String?>(null) } // "d:<id>", "e:<id>", "new"
    val pane: Pane? = paneKey?.let {
        when {
            it == "new" -> Pane.New
            it.startsWith("e:") -> it.removePrefix("e:").takeIf { id -> id in state.medicines }?.let(Pane::Edit)
            else -> it.removePrefix("d:").takeIf { id -> id in state.medicines }?.let(Pane::Detail)
        }
    }
    var logging by remember { mutableStateOf<Medicine?>(null) }

    // Back goes one step: edit → ficha → list.
    BackHandler(enabled = pane != null && !(twoPane && pane is Pane.Detail)) {
        paneKey = when (pane) {
            is Pane.Edit -> "d:${pane.id}"
            else -> null
        }
    }

    val openDetail = { id: String -> paneKey = "d:$id" }
    val list: @Composable (Modifier) -> Unit = { m -> CabinetList(journal, state, m, onOpen = openDetail, onNew = { paneKey = "new" }) }
    val side: @Composable (Pane, Modifier) -> Unit = { p, m ->
        when (p) {
            is Pane.Detail -> MedicineDetail(
                journal, state, state.medicines.getValue(p.id), m,
                onEdit = { paneKey = "e:${p.id}" },
                onLog = { logging = state.medicines[p.id] },
            )
            is Pane.Edit -> EditMedicineScreen(journal, state, state.medicines.getValue(p.id), onClose = { paneKey = "d:${p.id}".takeIf { p.id in journal.state.value.medicines } }, modifier = m)
            Pane.New -> EditMedicineScreen(journal, state, null, onClose = { paneKey = null }, modifier = m, onAdded = openDetail)
        }
    }

    if (twoPane) {
        Row(modifier.fillMaxSize()) {
            list(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(32.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Ink.PaperSubtle))
            val shown = pane ?: state.cabinet.firstOrNull()?.let { Pane.Detail(it.id) }
            Box(Modifier.weight(1.3f).fillMaxHeight().padding(vertical = 16.dp)) {
                if (shown != null) side(shown, Modifier.fillMaxSize())
            }
        }
    } else {
        Column(modifier.fillMaxSize()) {
            when (pane) {
                null -> list(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp))
                is Pane.Detail -> {
                    BackHeader("Mi medicina") { paneKey = null }
                    side(pane, Modifier.weight(1f))
                }
                is Pane.Edit -> {
                    BackHeader("Editar medicina") { paneKey = "d:${pane.id}" }
                    side(pane, Modifier.weight(1f))
                }
                Pane.New -> {
                    BackHeader("Nueva medicina") { paneKey = null }
                    side(pane, Modifier.weight(1f))
                }
            }
        }
    }

    logging?.let { LogDoseSheet(journal, it, onDismiss = { logging = null }) }
}

@Composable
private fun CabinetList(journal: Journal, state: JournalState, modifier: Modifier, onOpen: (String) -> Unit, onNew: () -> Unit) {
    Column(modifier) {
        Text("Tu botiquín.", style = MaterialTheme.typography.displayLarge)
        val n = state.cabinet.size
        Text(
            when (n) {
                0 -> "Aquí guardas lo que tomas seguido. Al registrar una toma puedes agregarla."
                1 -> "Lo que guardas para cuidarte. 1 medicina, a tu manera."
                else -> "Lo que guardas para cuidarte. $n medicinas, a tu manera."
            },
            color = Ink.Muted,
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
        state.cabinet.forEach { med ->
            Row(Modifier.fillMaxWidth().clickable { onOpen(med.id) }) {
                MedicineRow(med.appearance, med.displayName, cabinetLine(state, med))
            }
            HairlineDivider()
        }
        if (state.oneOffs.isNotEmpty()) {
            SectionLabel("Tomadas alguna vez")
            state.oneOffs.forEach { med ->
                MedicineRow(med.appearance, med.displayName, null, trailing = {
                    OutlinedButton(onClick = { journal.setInCabinet(med.id, true) }) { Text("+ Agregar") }
                })
            }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("+ Nueva medicina", onClick = onNew)
    }
}

private fun cabinetLine(state: JournalState, m: Medicine): String =
    listOfNotNull(
        ScheduleText.summary(m.treatment) ?: "Sin horario",
        state.stockOf(m)?.let { "Quedan ${it.remaining}" },
    ).joinToString(" · ")

/** Figma "Ficha": the medicine, what's left, warnings; Editar and Registrar ahora at the bottom. */
@Composable
private fun MedicineDetail(
    journal: Journal,
    state: JournalState,
    medicine: Medicine,
    modifier: Modifier,
    onEdit: () -> Unit,
    onLog: () -> Unit,
) {
    var refilling by remember { mutableStateOf(false) }
    Column(modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Pill(medicine.appearance, height = 56.dp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            Text(medicine.name, style = MaterialTheme.typography.displayLarge)
            medicine.strength?.let { Text(it, style = MaterialTheme.typography.headlineMedium) }
            ScheduleText.summary(medicine.treatment)?.let { Text(it, color = Ink.Muted, modifier = Modifier.padding(top = 4.dp)) }
            state.stockOf(medicine)?.let {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Quedan ${it.remaining}", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { refilling = true }, shape = RoundedCornerShape(50)) { Text("+ Reponer") }
                }
                Text("Avisarme al quedar ${it.alertAt}", style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
            }
            ConstancyBlock(state, medicine, Modifier.padding(top = 24.dp))
            val data by journal.interactionData.collectAsState()
            InteractionSections(remember(medicine, data, state.cabinet) { journal.preview(medicine) })
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).height(54.dp)) { Text("Editar") }
            PrimaryButton("Registrar ahora", onClick = onLog, modifier = Modifier.weight(2f))
        }
    }
    if (refilling) RefillDialog(journal, state, medicine) { refilling = false }
}
