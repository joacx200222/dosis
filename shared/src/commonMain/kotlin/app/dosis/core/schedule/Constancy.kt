package app.dosis.core.schedule

import app.dosis.core.journal.JournalState
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** How one day went for one medicine. */
enum class DayMark {
    /** Every planned dose taken (or, with no schedule, at least one dose taken). */
    TAKEN,

    /** Some planned doses taken, not all. */
    PARTIAL,

    /** Doses marked as skipped and none taken. */
    SKIPPED,

    /** Planned doses that passed with nothing logged. */
    MISSED,

    /** Nothing planned and nothing logged, or the day has not happened yet. */
    NONE,
}

data class ConstancyDay(val date: LocalDate, val planned: Int, val taken: Int, val mark: DayMark)

/** Constancy over the last [days] days, today included. [percent] is null when nothing was planned. */
data class Constancy(val days: List<ConstancyDay>, val planned: Int, val taken: Int) {
    val percent: Int? get() = if (planned == 0) null else (taken.coerceAtMost(planned) * 100) / planned
}

object ConstancyCalculator {

    /** The periods the user can pick on the ficha and in Historial. */
    val periods = listOf(7, 30, 90)

    fun of(state: JournalState, medicine: Medicine, days: Int, now: LocalDateTime): Constancy {
        val first = now.date.minus(DatePeriod(days = days - 1))
        val doses = state.doses.filter { it.medicineId == medicine.id && it.at.date >= first && it.at <= now }
            .groupBy { it.at.date }
        val out = ArrayList<ConstancyDay>(days)
        var date = first
        while (date <= now.date) {
            val dayStart = date.atTime(LocalTime(0, 0))
            val dayEnd = if (date == now.date) now else date.atTime(LocalTime(23, 59, 59))
            val planned = ReminderPlanner.plannedBetween(medicine, dayStart, dayEnd).size
            val logged = doses[date].orEmpty()
            val taken = logged.count { it.status == DoseStatus.TAKEN }
            val skipped = logged.count { it.status == DoseStatus.SKIPPED }
            val mark = when {
                planned == 0 -> if (taken > 0) DayMark.TAKEN else if (skipped > 0) DayMark.SKIPPED else DayMark.NONE
                taken >= planned -> DayMark.TAKEN
                taken > 0 -> DayMark.PARTIAL
                skipped > 0 -> DayMark.SKIPPED
                else -> DayMark.MISSED
            }
            out += ConstancyDay(date, planned, taken, mark)
            date = date.plus(DatePeriod(days = 1))
        }
        return Constancy(out, out.sumOf { it.planned }, out.sumOf { minOf(it.taken, it.planned) })
    }

    /** "28 de 30 tomas · 93 %", or a plain count when the medicine has no schedule. */
    fun summary(c: Constancy): String = c.percent?.let { "${c.taken} de ${c.planned} tomas · $it %" }
        ?: c.days.count { it.mark == DayMark.TAKEN }.let { if (it == 1) "1 día con tomas" else "$it días con tomas" }
}
