package app.dosis.core.demo

import app.dosis.core.interactions.InMemoryInteractionDatabase
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.interactions.KnownInteraction
import app.dosis.core.interactions.Severity
import app.dosis.core.interactions.Substance
import app.dosis.core.journal.Journal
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
import app.dosis.core.model.Stock
import app.dosis.core.model.Treatment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.atTime
import kotlinx.datetime.DatePeriod

/**
 * DEMO JOURNAL — the medicines and doses from the Figma mockups, so the UIs have something to show.
 * The apps check them against the real bundled data (pass an engine to [journal]); the tiny
 * [database] below is only a test fixture, NOT clinical data.
 */
object DemoData {
    private const val DEMO = "Datos de prueba"

    val today = LocalDate(2026, 11, 8)

    val ibuprofeno = Medicine(
        "ibu", "Ibuprofeno", "400 mg", setOf("ibuprofen"),
        PillAppearance(PillShape.ROUND, InkColor.PINK),
        treatment = Treatment(Schedule.AsNeeded, today),
    )
    val loratadina = Medicine(
        "lora", "Loratadina", "10 mg", setOf("loratadine"),
        PillAppearance(PillShape.ROUND, InkColor.BLUE),
        treatment = Treatment(Schedule.Daily(listOf(LocalTime(15, 0))), LocalDate(2026, 10, 1)),
    )
    val omeprazol = Medicine(
        "ome", "Omeprazol", "20 mg", setOf("omeprazole"),
        PillAppearance(PillShape.CAPSULE, InkColor.BLUE, InkColor.YELLOW),
        treatment = Treatment(
            Schedule.Daily(listOf(LocalTime(8, 0), LocalTime(20, 0))),
            LocalDate(2026, 11, 8), LocalDate(2026, 11, 15), ReminderLevel.STRONG,
        ),
        stock = Stock(remaining = 4, alertAt = 5),
    )
    val naproxeno = Medicine(
        "napro", "Naproxeno", "550 mg", setOf("naproxen"),
        PillAppearance(PillShape.OVAL, InkColor.YELLOW),
        treatment = Treatment(Schedule.AsNeeded, today),
    )
    val paracetamol = Medicine(
        "para", "Paracetamol", "500 mg", setOf("acetaminophen"),
        PillAppearance(PillShape.ROUND, InkColor.BLUE), inCabinet = false,
    )

    val catalog = listOf(ibuprofeno, loratadina, omeprazol, naproxeno, paracetamol)

    val database = InMemoryInteractionDatabase(
        drugPairs = mapOf(
            ("ibuprofen" to "naproxen") to KnownInteraction(
                Severity.MODERATE, "Dos antiinflamatorios juntos: más riesgo estomacal y renal.", DEMO,
            ),
        ),
        substances = mapOf(
            ("ibuprofen" to Substance.ALCOHOL) to KnownInteraction(
                Severity.MAJOR, "Mayor riesgo de sangrado estomacal.", DEMO,
            ),
            ("ibuprofen" to Substance.COCAINE) to KnownInteraction(
                Severity.MAJOR, "Más carga para el corazón y los riñones.", DEMO,
            ),
            ("naproxen" to Substance.ALCOHOL) to KnownInteraction(
                Severity.MAJOR, "Mayor riesgo de sangrado estomacal.", DEMO,
            ),
            ("loratadine" to Substance.ALCOHOL) to KnownInteraction(
                Severity.MINOR, "Puede sumar algo de somnolencia.", DEMO,
            ),
        ),
    )

    fun journal(engine: InteractionEngine = InteractionEngine(database)): Journal {
        var counter = 0
        val doses = listOf(
            Dose("d1", "ome", LocalDateTime(2026, 11, 8, 8, 10), DoseStatus.TAKEN, note = DoseNote(text = "Antes de desayunar.")),
            Dose("d2", "ibu", LocalDateTime(2026, 11, 8, 13, 30), DoseStatus.TAKEN, note = DoseNote(setOf("Me sentí mejor"))),
            Dose("d3", "lora", LocalDateTime(2026, 11, 8, 15, 0), DoseStatus.SKIPPED, note = DoseNote(text = "Hoy no la necesité.")),
        )
        val state = JournalState(
            medicines = catalog.associateBy { it.id },
            doses = doses,
        )
        return Journal(engine, state) { "n${++counter}" }
    }

    /**
     * Example journal for screenshots and "Probar con datos de ejemplo": the same five medicines
     * with 45 days of believable history ending at [now], so Hoy, Historial and Constancia have
     * something to show. Deterministic: the same [now] always gives the same journal.
     */
    fun showcase(now: LocalDateTime, name: String? = "Ana"): JournalState {
        val start = now.date.minus(DatePeriod(days = 44))
        val meds = listOf(
            omeprazol.copy(treatment = omeprazol.treatment?.copy(startDate = start, endDate = null, reminderLevel = ReminderLevel.SOFT)),
            loratadina.copy(treatment = loratadina.treatment?.copy(startDate = start)),
            ibuprofeno.copy(treatment = ibuprofeno.treatment?.copy(startDate = start)),
            naproxeno.copy(treatment = naproxeno.treatment?.copy(startDate = start)),
            paracetamol,
        )
        var seed = 20261208L
        fun chance(percent: Int): Boolean {
            seed = (seed * 1103515245 + 12345) and 0x7FFFFFFF
            return seed % 100 < percent
        }
        val notes = listOf(
            DoseNote(text = "Antes de desayunar."),
            DoseNote(setOf("Me sentí mejor"), mood = 4),
            DoseNote(setOf("Me dio sueño"), mood = 3),
            DoseNote(text = "Con el almuerzo."),
        )
        val doses = ArrayList<Dose>()
        var n = 0
        fun add(id: String, at: LocalDateTime, status: DoseStatus = DoseStatus.TAKEN, note: DoseNote? = null) {
            if (at <= now) doses += Dose("s${++n}", id, at, status, note = note)
        }
        var date = start
        while (date < now.date) {
            // Omeprazol: almost always in the morning, a few evenings forgotten.
            if (chance(96)) add("ome", date.atTime(8, 5 + (seed % 20).toInt()), note = if (chance(12)) notes[0] else null)
            when {
                chance(85) -> add("ome", date.atTime(20, (seed % 25).toInt()))
                chance(40) -> add("ome", date.atTime(20, 30), DoseStatus.SKIPPED)
            }
            // Loratadina: allergy season, skipped on calm days.
            when {
                chance(80) -> add("lora", date.atTime(15, (seed % 15).toInt()), note = if (chance(10)) notes[2] else null)
                chance(50) -> add("lora", date.atTime(15, 10), DoseStatus.SKIPPED, DoseNote(text = "Hoy no la necesité."))
            }
            // Ibuprofeno now and then for a headache.
            if (chance(12)) add("ibu", date.atTime(13, 30), note = if (chance(60)) notes[1] else null)
            date = date.plus(DatePeriod(days = 1))
        }
        // Today: the morning dose with a note and an ibuprofen at lunch; the rest is still to come.
        add("ome", now.date.atTime(8, 10), note = notes[0])
        add("ibu", now.date.atTime(13, 30), note = notes[1])
        return JournalState(
            medicines = meds.associateBy { it.id },
            doses = doses,
            settings = app.dosis.core.model.Settings(name = name, onboarded = true),
        )
    }
}
