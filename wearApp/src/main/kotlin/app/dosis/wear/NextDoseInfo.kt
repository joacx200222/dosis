package app.dosis.wear

import app.dosis.core.model.DoseStatus
import app.dosis.core.schedule.ReminderPlanner
import app.dosis.core.time.hhmm
import app.dosis.core.time.nowLocal
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/** What the tile and the complication show, from the watch's copy of the journal. */
data class NextDoseInfo(
    val medicine: String?,
    val time: String?,
    val takenToday: Int,
    /** Doses planned for today by every schedule in the cabinet (the "2/3" ring). */
    val plannedToday: Int,
    /** When this stops being true (the planned time passes); null = nothing planned. */
    val validUntil: LocalDateTime?,
) {
    companion object {
        fun now(): NextDoseInfo {
            val now = nowLocal()
            val journal = WearGraph.journal
            val next = journal.nextDose(now)
            val state = journal.state.value
            val taken = state.dosesOn(now.date).count { it.status == DoseStatus.TAKEN }
            val planned = state.cabinet.sumOf {
                ReminderPlanner.plannedBetween(it, now.date.atTime(0, 0), now.date.atTime(23, 59, 59)).size
            }
            return NextDoseInfo(next?.medicine?.displayName, next?.at?.hhmm(), taken, planned, next?.at)
        }

        /** How long until the tile should ask again: just after the next dose, at least 1 min, at most 1 h. */
        @OptIn(ExperimentalTime::class)
        fun refreshIn(info: NextDoseInfo): Duration {
            val until = info.validUntil ?: return 60.minutes
            val tz = TimeZone.currentSystemDefault()
            val left = until.toInstant(tz) - nowLocal().toInstant(tz) + 1.minutes
            return left.coerceIn(1.minutes, 60.minutes)
        }
    }
}
