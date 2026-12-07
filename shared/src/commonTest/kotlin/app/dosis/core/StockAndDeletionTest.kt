package app.dosis.core

import app.dosis.core.demo.DemoData
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StockAndDeletionTest {
    private val at = LocalDateTime(2026, 11, 8, 9, 0)
    private val ome = Medicine("ome", "Omeprazol", "20 mg", setOf("omeprazole"))

    private fun journal(state: JournalState = JournalState(), clock: Long = 100L): Journal {
        var n = 0
        var t = clock
        return Journal(InteractionEngine(DemoData.database), state, clock = { t++ }) { "id${++n}-$clock" }
    }

    private fun Journal.left(id: String = "ome") = state.value.stockOf(state.value.medicines.getValue(id))?.remaining

    /** Phone and watch start from the same journal: Omeprazol in the cabinet, 10 left. */
    private fun pair(): Pair<Journal, Journal> {
        val phone = journal(clock = 100)
        phone.upsertMedicine(ome)
        phone.setStock("ome", remaining = 10, alertAt = 3)
        val watch = journal(phone.state.value, clock = 1_000)
        return phone to watch
    }

    @Test
    fun dosesAndRefillsOnTwoDevicesAllCount() {
        val (phone, watch) = pair()
        watch.logDose(watch.state.value.medicines.getValue("ome"), at, addToCabinet = true)
        phone.logDose(phone.state.value.medicines.getValue("ome"), at.copyHour(20), addToCabinet = true)
        phone.refill("ome", 14)
        assertEquals(23, phone.left())
        assertEquals(9, watch.left())

        phone.merge(watch.state.value)
        watch.merge(phone.state.value)
        // 10 − 2 doses + 14: no decrement lost, the refill counted once.
        assertEquals(22, phone.left())
        assertEquals(phone.state.value, watch.state.value)
    }

    @Test
    fun aNewCountIgnoresEarlierDosesAndSkippedOnesNeverCount() {
        val (phone, _) = pair()
        val med = phone.state.value.medicines.getValue("ome")
        phone.logDose(med, at, addToCabinet = true)
        phone.logDose(med, at.copyHour(10), addToCabinet = true, status = DoseStatus.SKIPPED)
        assertEquals(9, phone.left())
        phone.setStock("ome", remaining = 30, alertAt = 5)
        assertEquals(30, phone.left())
        val d = phone.logDose(med, at.copyHour(20), addToCabinet = true)
        assertEquals(29, phone.left())
        // Correcting a dose to "Omitida" gives the pill back.
        phone.updateDose(d.copy(status = DoseStatus.SKIPPED))
        assertEquals(30, phone.left())
        assertEquals(false, phone.state.value.stockOf(phone.state.value.medicines.getValue("ome"))?.isLow)
    }

    @Test
    fun aDeletedDoseDoesNotComeBackFromAnotherDevice() {
        val (phone, watch) = pair()
        val d = phone.logDose(phone.state.value.medicines.getValue("ome"), at, addToCabinet = true)
        watch.merge(phone.state.value)
        assertEquals(9, watch.left())

        assertNotNull(phone.deleteDose(d.id))
        // The watch still has it and syncs back: it stays deleted on both.
        phone.merge(watch.state.value)
        watch.merge(phone.state.value)
        assertTrue(phone.state.value.doses.isEmpty())
        assertTrue(watch.state.value.doses.isEmpty())
        assertEquals(10, watch.left())
    }

    @Test
    fun undoBringsTheDoseBackEverywhere() {
        val (phone, watch) = pair()
        val d = phone.logDose(phone.state.value.medicines.getValue("ome"), at, addToCabinet = true)
        watch.merge(phone.state.value)
        val removed = phone.deleteDose(d.id)!!
        watch.merge(phone.state.value)
        assertTrue(watch.state.value.doses.isEmpty())

        phone.restoreDose(removed)
        watch.merge(phone.state.value)
        assertEquals(listOf(d.id), watch.state.value.doses.map { it.id })
        assertEquals(9, watch.left())
    }

    @Test
    fun deletingAMedicineTakesItsHistoryOnEveryDevice() {
        val (phone, watch) = pair()
        phone.logDose(phone.state.value.medicines.getValue("ome"), at, addToCabinet = true)
        phone.refill("ome", 14)
        watch.merge(phone.state.value)

        watch.deleteMedicine("ome")
        phone.merge(watch.state.value)
        watch.merge(phone.state.value)
        for (s in listOf(phone.state.value, watch.state.value)) {
            assertNull(s.medicines["ome"])
            assertTrue(s.doses.isEmpty())
            assertTrue(s.refills.isEmpty())
        }
    }

    @Test
    fun refillsAndTombstonesAreSaved() {
        val (phone, _) = pair()
        val d = phone.logDose(phone.state.value.medicines.getValue("ome"), at, addToCabinet = true)
        phone.refill("ome", 14)
        phone.deleteDose(d.id)
        val back = JournalCodec.decode(JournalCodec.encode(phone.state.value))
        assertEquals(phone.state.value, back)
        assertEquals(24, back.stockOf(back.medicines.getValue("ome"))?.remaining)
    }

    @Test
    fun countsFromVersionTwoFilesKeepTheirValue() {
        // Version 2 lowered "remaining" on every dose and stamped the medicine then.
        val v2 = """{"version":2,"medicines":[{"id":"m","name":"Omeprazol","stock":{"remaining":4,"alertAt":5},"updatedAt":500}],""" +
            """"doses":[{"id":"d","medicineId":"m","at":"2026-11-08T08:10","status":"TAKEN","updatedAt":500}]}"""
        val s = JournalCodec.decode(v2)
        assertEquals(4, s.stockOf(s.medicines.getValue("m"))?.remaining)
        assertEquals(1, s.lowStock.size)
        // A dose logged afterwards still counts.
        val j = journal(s, clock = 600)
        j.logDose(s.medicines.getValue("m"), at, addToCabinet = true)
        assertEquals(3, j.left("m"))
    }

    @Test
    fun renamingToAnUnknownNameKeepsTheIngredients() {
        val j = journal()
        val med = j.addToCabinet(Medicine("x", "Ibuprofeno", ingredients = setOf("ibuprofen")))
        j.editMedicine(med.id, "Mi pastilla", "400 mg")
        val m = j.state.value.medicines.getValue(med.id)
        assertEquals("Mi pastilla 400 mg", m.displayName)
        assertEquals(setOf("ibuprofen"), m.ingredients)
        assertTrue(m.inCabinet)
    }

    private fun LocalDateTime.copyHour(h: Int) = LocalDateTime(year, month, day, h, minute)
}
