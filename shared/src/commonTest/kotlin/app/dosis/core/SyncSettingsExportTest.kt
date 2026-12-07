package app.dosis.core

import app.dosis.core.demo.DemoData
import app.dosis.core.export.JournalReport
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseNote
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.InkColor
import app.dosis.core.model.Medicine
import app.dosis.core.model.PillAppearance
import app.dosis.core.model.PillShape
import app.dosis.core.model.ReminderLevel
import app.dosis.core.model.Schedule
import app.dosis.core.model.Treatment
import app.dosis.core.schedule.ScheduleText
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncSettingsExportTest {
    private val at = LocalDateTime(2026, 11, 8, 9, 0)

    private fun journal(state: JournalState = JournalState(), clock: Long = 100L): Journal {
        var n = 0
        var t = clock
        return Journal(InteractionEngine(DemoData.database), state, clock = { t++ }) { "id${++n}-$clock" }
    }

    @Test
    fun mergeKeepsEverythingFromBothSides() {
        val phone = journal(clock = 100)
        val watch = journal(clock = 500)
        val ibu = Medicine("ibu", "Ibuprofeno", ingredients = setOf("ibuprofen"))
        phone.upsertMedicine(ibu)
        watch.merge(phone.state.value)
        // Both log a dose of the same medicine while apart.
        phone.logDose(phone.state.value.medicines.getValue("ibu"), at, addToCabinet = true)
        watch.logDose(watch.state.value.medicines.getValue("ibu"), LocalDateTime(2026, 11, 8, 13, 0), addToCabinet = true)

        phone.merge(watch.state.value)
        watch.merge(phone.state.value)
        assertEquals(2, phone.state.value.doses.size)
        assertEquals(phone.state.value, watch.state.value)
        // Merging again changes nothing (no sync ping-pong).
        val before = phone.state.value
        phone.merge(watch.state.value)
        assertEquals(before, phone.state.value)
    }

    @Test
    fun newerEditWins() {
        val old = Medicine("m", "Losartán", updatedAt = 10)
        val new = old.copy(appearance = PillAppearance(PillShape.CAPSULE, InkColor.PINK, InkColor.YELLOW), updatedAt = 20)
        val a = JournalState(mapOf("m" to old))
        val b = JournalState(mapOf("m" to new))
        assertEquals(new, a.mergedWith(b).medicines["m"])
        assertEquals(new, b.mergedWith(a).medicines["m"])
        // A note added later on another device replaces the bare dose.
        val d = Dose("d", "m", at, DoseStatus.TAKEN, updatedAt = 1)
        val noted = d.copy(note = DoseNote(text = "Con comida"), updatedAt = 2)
        assertEquals(noted, JournalState(doses = listOf(d)).mergedWith(JournalState(doses = listOf(noted))).doses.single())
    }

    @Test
    fun settingsAreSavedAndMerged() {
        val j = journal()
        j.updateSettings { it.copy(name = "Ana", onboarded = true, defaultReminderLevel = ReminderLevel.STRONG) }
        val s = j.state.value.settings
        assertEquals("Ana", s.name)
        assertTrue(s.updatedAt > 0)
        val decoded = JournalCodec.decode(JournalCodec.encode(j.state.value))
        assertEquals(j.state.value, decoded)
        // The newer settings win in a merge.
        assertEquals("Ana", JournalState().mergedWith(decoded).settings.name)
    }

    @Test
    fun versionOneFilesStillLoad() {
        val v1 = """{"version":1,"medicines":[{"id":"m","name":"Omeprazol"}],"doses":[{"id":"d","medicineId":"m","at":"2026-11-08T08:10","status":"TAKEN"}]}"""
        val s = JournalCodec.decode(v1)
        assertEquals("Omeprazol", s.medicines.getValue("m").name)
        assertEquals(1, s.doses.size)
        assertEquals(false, s.settings.onboarded)
    }

    @Test
    fun encodingIsStableForTheSameState() {
        val a = JournalState(mapOf("b" to Medicine("b", "B"), "a" to Medicine("a", "A")))
        val b = JournalState(mapOf("a" to Medicine("a", "A"), "b" to Medicine("b", "B")))
        assertEquals(JournalCodec.encode(a), JournalCodec.encode(b))
    }

    @Test
    fun scheduleText() {
        val start = LocalDate(2026, 11, 1)
        assertEquals(
            "Diario · 08:00 y 20:00 · Recordatorio fuerte",
            ScheduleText.summary(Treatment(Schedule.Daily(listOf(LocalTime(20, 0), LocalTime(8, 0))), start, reminderLevel = ReminderLevel.STRONG)),
        )
        assertEquals("L V · 09:05", ScheduleText.schedule(Schedule.SpecificDays(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY), listOf(LocalTime(9, 5)))))
        assertEquals("Cuando lo necesite", ScheduleText.summary(Treatment(Schedule.AsNeeded, start)))
    }

    @Test
    fun reportHasCabinetLogAdherenceAndInteractions() {
        val j = DemoData.journal()
        val report = JournalReport.build(j, LocalDate(2026, 11, 1), LocalDate(2026, 11, 8), LocalDateTime(2026, 11, 8, 22, 0))
        assertEquals(listOf("Botiquín", "Cumplimiento", "Registro de tomas", "Interacciones dentro del botiquín"), report.sections.map { it.title })
        val log = report.sections[2]
        assertEquals(3, log.rows.size)
        assertEquals(listOf("08/11/2026", "08:10"), log.rows.first().take(2))
        assertTrue(log.rows.any { it[3] == "Omitida" })
        assertTrue(report.sections[3].rows.isNotEmpty(), "demo cabinet has ibuprofen + naproxen")
        val html = report.toHtml()
        assertTrue(html.contains("<table>") && html.contains("no reemplaza a un médico"))
        // Text is escaped.
        j.addNote("d1", DoseNote(text = "<b>hola</b>"))
        val escaped = JournalReport.build(j, LocalDate(2026, 11, 1), LocalDate(2026, 11, 8), LocalDateTime(2026, 11, 8, 22, 0)).toHtml()
        assertTrue(escaped.contains("&lt;b&gt;hola"))
    }

    @Test
    fun reportCanLeaveNotesOutAndDatesParse() {
        val j = DemoData.journal()
        j.addNote("d1", DoseNote(text = "privado"))
        val r = JournalReport.build(j, LocalDate(2026, 11, 1), LocalDate(2026, 11, 8), LocalDateTime(2026, 11, 8, 22, 0), includeNotes = false)
        val log = r.sections[2]
        assertEquals(4, log.header.size)
        assertTrue(log.rows.all { it.size == 4 })
        assertTrue(!r.toHtml().contains("privado"))
        assertEquals(LocalDate(2026, 11, 8), app.dosis.core.time.parseNumericDate("08/11/2026"))
        assertEquals(LocalDate(2026, 1, 5), app.dosis.core.time.parseNumericDate("5/1/26"))
        assertEquals(null, app.dosis.core.time.parseNumericDate("31/02/2026"))
    }
}
