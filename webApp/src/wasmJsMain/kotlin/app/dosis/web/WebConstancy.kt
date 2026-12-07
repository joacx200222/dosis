package app.dosis.web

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Medicine
import app.dosis.core.schedule.ConstancyCalculator
import app.dosis.core.schedule.DayMark
import app.dosis.core.time.nowLocal
import app.dosis.core.ui.DosisPalette

private val Blue = Color(DosisPalette.Blue)
private val Pink = Color(DosisPalette.Pink)
private val Yellow = Color(DosisPalette.Yellow)
private val Muted = Color(DosisPalette.InkMuted)
private val Subtle = Color(DosisPalette.PaperSubtle)

private fun DayMark.color(): Color = when (this) {
    DayMark.TAKEN -> Blue
    DayMark.PARTIAL -> Yellow
    DayMark.SKIPPED -> Pink
    DayMark.MISSED, DayMark.NONE -> Subtle
}

/** Constancy for one medicine, 7/30/90 days; the web starts at 90 like the tablet. */
@Composable
fun WebConstancy(state: JournalState, medicine: Medicine, modifier: Modifier = Modifier) {
    var days by remember(medicine.id) { mutableIntStateOf(90) }
    val c = remember(state, medicine, days) { ConstancyCalculator.of(state, medicine, days, nowLocal()) }
    Column(modifier.fillMaxWidth()) {
        Text("CONSTANCIA", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConstancyCalculator.periods.forEach { p -> Chip("$p días", days == p) { days = p } }
        }
        c.days.chunked(30).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { d ->
                    val shape = RoundedCornerShape(3.dp)
                    Box(
                        Modifier.weight(1f).height(if (days == 7) 28.dp else 16.dp).background(d.mark.color(), shape)
                            .then(if (d.mark == DayMark.MISSED) Modifier.border(1.5.dp, Pink, shape) else Modifier),
                    )
                }
                repeat(minOf(days, 30) - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(ConstancyCalculator.summary(c), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Blue to "Tomada", Yellow to "A medias", Pink to "Omitida").forEach { (col, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(col, RoundedCornerShape(2.dp)))
                    Text(t, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).border(1.5.dp, Pink, RoundedCornerShape(2.dp)))
                Text("Sin registrar", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}
