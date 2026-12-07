package app.dosis.android.ui.screens

import androidx.compose.foundation.background
import app.dosis.android.ui.components.Chip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.components.HairlineDivider
import app.dosis.android.ui.components.SectionLabel
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalState
import app.dosis.core.model.DoseStatus
import app.dosis.core.time.monthName
import app.dosis.core.time.nowLocal
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** History has NO interaction warnings — by design. */
@Composable
fun HistorialScreen(journal: Journal, state: JournalState, twoPane: Boolean, modifier: Modifier = Modifier) {
    val today = remember { nowLocal().date }
    var selected by remember { mutableStateOf(today) }
    var correcting by remember { mutableStateOf<app.dosis.core.model.Dose?>(null) }
    var weekView by rememberSaveable { mutableStateOf(false) }

    val calendar: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text("Tu historial.", style = MaterialTheme.typography.displayLarge)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Mes", !weekView) { weekView = false }
                Chip("Semana", weekView) { weekView = true }
            }
            Calendar(state, selected, today, weekView) { selected = it }
        }
    }
    val day: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            SectionLabel("${selected.day} de ${monthName(selected.month.ordinal).lowercase()}")
            val doses = state.dosesOn(selected)
            if (doses.isEmpty()) Text("Nada registrado este día.", color = Ink.Muted)
            doses.forEach { d -> DoseRow(state, d) { correcting = d }; HairlineDivider() }
        }
    }

    correcting?.let { d -> CorrectDoseSheet(journal, state, d, onDismiss = { correcting = null }) }

    if (twoPane) {
        Row(modifier.fillMaxSize().padding(32.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            calendar(Modifier.weight(1f))
            day(Modifier.weight(1f).verticalScroll(rememberScrollState()))
        }
    } else {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            calendar(Modifier)
            day(Modifier)
        }
    }
}

/** Month or week of [selected]; the arrows move the selection by a month or a week. */
@Composable
private fun Calendar(
    state: JournalState,
    selected: LocalDate,
    today: LocalDate,
    weekView: Boolean,
    onSelect: (LocalDate) -> Unit,
) {
    val step = if (weekView) DatePeriod(days = 7) else DatePeriod(months = 1)
    val monday = selected.minus(DatePeriod(days = selected.dayOfWeek.ordinal))
    val title = if (weekView) {
        val sunday = monday.plus(DatePeriod(days = 6))
        "${monday.day} ${monthName(monday.month.ordinal).take(3).lowercase()} – ${sunday.day} ${monthName(sunday.month.ordinal).take(3).lowercase()}"
    } else {
        "${monthName(selected.month.ordinal)} ${selected.year}"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = { onSelect(selected.minus(step)) }) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
        TextButton(onClick = { onSelect(selected.plus(step)) }) { Text("›", style = MaterialTheme.typography.headlineMedium) }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("L", "M", "X", "J", "V", "S", "D").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Ink.Blue, style = MaterialTheme.typography.labelSmall)
        }
    }
    val cells: List<LocalDate?> = if (weekView) {
        List(7) { monday.plus(DatePeriod(days = it)) }
    } else {
        val first = LocalDate(selected.year, selected.month, 1)
        val daysInMonth = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1)).day
        List(first.dayOfWeek.ordinal) { null } + (1..daysInMonth).map { LocalDate(selected.year, selected.month, it) }
    }
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    week.getOrNull(i)?.let { DayCell(state, it, it == selected, today, onSelect) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(state: JournalState, date: LocalDate, isSel: Boolean, today: LocalDate, onSelect: (LocalDate) -> Unit) {
    val doses = state.dosesOn(date)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .size(40.dp)
            .background(if (isSel) Ink.Pink else Color.Transparent, CircleShape)
            .clickable { onSelect(date) },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${date.day}",
            color = when {
                isSel -> Color.White
                date > today -> Ink.Muted
                else -> Ink.Text
            },
        )
        if (doses.isNotEmpty()) {
            Text(
                if (doses.all { it.status == DoseStatus.TAKEN }) "✓" else "—",
                style = MaterialTheme.typography.bodySmall,
                color = if (isSel) Color.White else Ink.Blue,
            )
        }
    }
}
