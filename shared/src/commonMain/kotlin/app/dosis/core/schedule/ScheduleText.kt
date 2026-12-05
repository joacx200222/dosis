package app.dosis.core.schedule

import app.dosis.core.model.ReminderLevel
import app.dosis.core.model.Schedule
import app.dosis.core.model.Treatment
import kotlinx.datetime.LocalTime

/** Spanish one-line descriptions of a schedule, shared by every screen and the PDF report. */
object ScheduleText {

    fun time(t: LocalTime): String = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"

    /** "Diario · 08:00 y 20:00", "L X V · 09:00", "Cada 8 h desde las 06:00"… */
    fun schedule(s: Schedule): String = when (s) {
        is Schedule.Daily -> "Diario · " + s.times.sorted().joinToString(" y ") { time(it) }
        is Schedule.SpecificDays -> s.days.sortedBy { it.ordinal }.joinToString(" ") { "LMXJVSD"[it.ordinal].toString() } +
            " · " + s.times.sorted().joinToString(" y ") { time(it) }
        is Schedule.EveryHours -> "Cada ${s.hours} h desde las ${time(s.firstDose)}"
        is Schedule.Cyclic -> "Cíclico ${s.daysOn}/${s.daysOff} · " + s.times.sorted().joinToString(" y ") { time(it) }
        Schedule.AsNeeded -> "Cuando lo necesite"
    }

    /** Schedule plus the reminder kind, or null without a treatment. */
    fun summary(t: Treatment?): String? {
        t ?: return null
        val schedule = schedule(t.schedule)
        if (t.schedule == Schedule.AsNeeded) return schedule
        val level = if (t.reminderLevel == ReminderLevel.STRONG) "Recordatorio fuerte" else "Recordatorio suave"
        return "$schedule · $level"
    }
}
