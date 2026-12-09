package app.dosis.core

import app.dosis.core.demo.DemoData
import app.dosis.core.journal.JournalCodec
import app.dosis.core.schedule.ConstancyCalculator
import app.dosis.core.time.nowLocal
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShowcaseTest {
    @Test
    fun showcaseHasHistoryAndRoundTrips() {
        val now = nowLocal()
        val state = DemoData.showcase(now)
        assertEquals(state, DemoData.showcase(now), "deterministic")
        assertTrue(state.doses.size > 80)
        assertTrue(state.doses.all { it.at <= now })
        val c = ConstancyCalculator.of(state, state.medicines.getValue("ome"), 30, now)
        assertTrue(c.percent!! in 70..99, "believable constancy, got ${c.percent}")
        val text = JournalCodec.encode(state)
        assertEquals(state.doses.size, JournalCodec.decode(text).doses.size)
        // Pushed to the emulators by tools/screenshots.sh.
        File("build/showcase").mkdirs()
        File("build/showcase/journal.json").writeText(text)
    }
}
