package app.dosis.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.dosis.android.ui.theme.Ink
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Medicine
import app.dosis.core.schedule.ConstancyCalculator
import app.dosis.core.schedule.DayMark
import app.dosis.core.time.nowLocal

fun DayMark.color(): Color = when (this) {
    DayMark.TAKEN -> Ink.Blue
    DayMark.PARTIAL -> Ink.Yellow
    DayMark.SKIPPED -> Ink.Pink
    DayMark.MISSED, DayMark.NONE -> Ink.PaperSubtle
}

/** "Constancia" on the ficha: pick 7, 30 or 90 days (30 on the phone, 90 on the tablet by default). */
@Composable
fun ConstancyBlock(state: JournalState, medicine: Medicine, modifier: Modifier = Modifier) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    var days by rememberSaveable(medicine.id) { mutableIntStateOf(if (wide) 90 else 30) }
    val c = remember(state, medicine, days) { ConstancyCalculator.of(state, medicine, days, nowLocal()) }
    Column(modifier.fillMaxWidth()) {
        SectionLabel("Constancia")
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConstancyCalculator.periods.forEach { p -> Chip("$p días", days == p) { days = p } }
        }
        // One mark per day, oldest first; rows of up to 30 so 90 days fit as three lines.
        c.days.chunked(30).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { d ->
                    val shape = RoundedCornerShape(3.dp)
                    Box(
                        Modifier.weight(1f).height(if (days == 7) 28.dp else 18.dp).background(d.mark.color(), shape)
                            .then(if (d.mark == DayMark.MISSED) Modifier.border(1.5.dp, Ink.Pink, shape) else Modifier),
                    )
                }
                repeat(minOf(days, 30) - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(ConstancyCalculator.summary(c), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(Ink.Blue, "Tomada")
            Legend(Ink.Yellow, "A medias")
            Legend(Ink.Pink, "Omitida")
            Box(Modifier.size(10.dp).border(1.5.dp, Ink.Pink, RoundedCornerShape(2.dp)))
            Text("Sin registrar", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, modifier = Modifier.padding(start = 0.dp))
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Ink.Muted, modifier = Modifier.padding(start = 4.dp))
    }
}
