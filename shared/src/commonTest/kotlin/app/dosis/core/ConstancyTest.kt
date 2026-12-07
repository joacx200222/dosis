package app.dosis.core

import app.dosis.core.journal.JournalState
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.model.Schedule
import app.dosis.core.model.Treatment
import app.dosis.core.schedule.ConstancyCalculator
import app.dosis.core.schedule.DayMark
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConstancyTest {
    private val med = Medicine(
        "m", "Omeprazol",
        treatment = Treatment(Schedule.Daily(listOf(LocalTime(8, 0), LocalTime(20, 0))), LocalDate(2026, 11, 1)),
    )
    private var n = 0
    private fun dose(day: Int, hour: Int, status: DoseStatus = DoseStatus.TAKEN) =
        Dose("d${++n}", med.id, LocalDateTime(2026, 11, day, hour, 0), status)

    @Test
    fun marksEachDayAndCountsOnlyWhatHasAlreadyHappened() {
        val state = JournalState(
            mapOf(med.id to med),
            listOf(dose(5, 8), dose(5, 20), dose(6, 8), dose(7, 8, DoseStatus.SKIPPED), dose(9, 8)),
        )
        // Today is the 9th at 12:00: the 20:00 dose has not come yet.
        val c = ConstancyCalculator.of(state, med, 7, LocalDateTime(2026, 11, 9, 12, 0))
        assertEquals(LocalDate(2026, 11, 3), c.days.first().date)
        assertEquals(
            listOf(DayMark.MISSED, DayMark.MISSED, DayMark.TAKEN, DayMark.PARTIAL, DayMark.SKIPPED, DayMark.MISSED, DayMark.TAKEN),
            c.days.map { it.mark },
        )
        assertEquals(13, c.planned)
        assertEquals(4, c.taken)
        assertEquals("4 de 13 tomas · 30 %", ConstancyCalculator.summary(c))
    }

    @Test
    fun withoutScheduleItCountsDaysWithDoses() {
        val asNeeded = med.copy(treatment = null)
        val state = JournalState(mapOf(med.id to asNeeded), listOf(dose(8, 9), dose(8, 15), dose(9, 9)))
        val c = ConstancyCalculator.of(state, asNeeded, 30, LocalDateTime(2026, 11, 9, 12, 0))
        assertEquals(30, c.days.size)
        assertNull(c.percent)
        assertEquals("2 días con tomas", ConstancyCalculator.summary(c))
    }
}
