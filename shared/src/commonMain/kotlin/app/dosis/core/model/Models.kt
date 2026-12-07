package app.dosis.core.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.serializers.DayOfWeekSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Riso inks for drawing a pill. The pickers offer [choices]: pink, blue, yellow and a white pill with
 * a blue outline. BLACK and GRAY are no longer offered; they stay so older journals still load.
 */
@Serializable
enum class InkColor {
    PINK, BLUE, YELLOW, BLACK, GRAY, WHITE;

    companion object {
        val choices = listOf(PINK, BLUE, YELLOW, WHITE)
    }
}

@Serializable
enum class PillShape { ROUND, OVAL, CAPSULE, LIQUID, INJECTION, DROPS }

@Serializable
data class PillAppearance(
    val shape: PillShape,
    val primary: InkColor,
    /** Second half of a capsule; ignored for other shapes. */
    val secondary: InkColor? = null,
)

/**
 * A medicine the user has taken or keeps.
 *
 * Nothing has to be created up front: logging a free-typed name creates a
 * [Medicine] on the fly. [inCabinet] decides whether it takes part in
 * "Con tu botiquín" interaction checks.
 */
@Serializable
data class Medicine(
    val id: String,
    val name: String,
    val strength: String? = null,
    /** Normalized active ingredients (see [app.dosis.core.text.normalizeName]). Empty = unknown. */
    val ingredients: Set<String> = emptySet(),
    val appearance: PillAppearance = PillAppearance(PillShape.ROUND, InkColor.BLUE),
    val inCabinet: Boolean = true,
    val treatment: Treatment? = null,
    val stock: Stock? = null,
    /** Epoch millis of the last change; the newer copy wins when phone, watch and web merge. */
    val updatedAt: Long = 0,
) {
    val displayName: String get() = if (strength.isNullOrBlank()) name else "$name $strength"
}

/**
 * What you said you had ("Tengo 14") and when. The current amount is never stored: it is this count
 * plus refills minus doses logged after [countedAt] (see [app.dosis.core.journal.JournalState.stockOf]),
 * so a dose logged on the watch and a refill on the phone both count after they sync.
 */
@Serializable
data class Stock(
    /** The count when you last set it. */
    val remaining: Int,
    /** Warn when this many or fewer are left. */
    val alertAt: Int,
    /** Epoch millis of that count. 0 only in files written before derived stock (the codec fills it). */
    val countedAt: Long = 0,
)

/** The derived amount left of a medicine right now. */
data class StockLevel(val remaining: Int, val alertAt: Int) {
    val isLow: Boolean get() = remaining <= alertAt
}

/** "+ Reponer": [amount] more units of a medicine, added at epoch millis [at]. */
@Serializable
data class Refill(val id: String, val medicineId: String, val amount: Int, val at: Long)

@Serializable
enum class ReminderLevel {
    /** Regular notification. */
    SOFT,

    /** Full-screen alert that sounds even in Do Not Disturb. */
    STRONG,
}

@Serializable
data class Treatment(
    val schedule: Schedule,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val reminderLevel: ReminderLevel = ReminderLevel.SOFT,
    /** Minutes after a missed dose to remind again; null = no follow-up. */
    val followUpMinutes: Int? = 30,
)

@Serializable
sealed interface Schedule {
    @Serializable @SerialName("daily")
    data class Daily(val times: List<LocalTime>) : Schedule
    @Serializable @SerialName("days")
    data class SpecificDays(val days: Set<@Serializable(with = DayOfWeekSerializer::class) DayOfWeek>, val times: List<LocalTime>) : Schedule

    @Serializable @SerialName("every_hours")
    /** Every [hours] hours starting at [firstDose] each day. */
    data class EveryHours(val hours: Int, val firstDose: LocalTime) : Schedule {
        init { require(hours in 1..24) { "hours must be 1..24" } }
    }

    @Serializable @SerialName("cyclic")
    /** [daysOn] days taking it, then [daysOff] days resting, counted from the treatment start. */
    data class Cyclic(val daysOn: Int, val daysOff: Int, val times: List<LocalTime>) : Schedule {
        init { require(daysOn > 0 && daysOff >= 0) { "invalid cycle" } }
    }

    @Serializable @SerialName("as_needed")
    data object AsNeeded : Schedule
}

@Serializable
enum class DoseStatus { TAKEN, SKIPPED }

@Serializable
data class DoseNote(
    val chips: Set<String> = emptySet(),
    val text: String? = null,
    /** 1 (muy mal) .. 5 (muy bien). */
    val mood: Int? = null,
)

@Serializable
data class Dose(
    val id: String,
    val medicineId: String,
    val at: LocalDateTime,
    val status: DoseStatus,
    val amount: String? = null,
    val note: DoseNote? = null,
    /** Epoch millis of the last change (e.g. a note added later); the newer copy wins on merge. */
    val updatedAt: Long = 0,
    /** Epoch millis when it was logged (never changes); decides whether it lowers the stock count. */
    val loggedAt: Long = 0,
)

/** App preferences, saved and synced with the journal. */
@Serializable
data class Settings(
    /** How the app greets you ("Hola, Ana"). Optional. */
    val name: String? = null,
    /** False until the welcome screens are finished (shown on first launch). */
    val onboarded: Boolean = false,
    /** Starting values for a new reminder; each reminder can still change them. */
    val defaultReminderLevel: ReminderLevel = ReminderLevel.SOFT,
    val defaultFollowUpMinutes: Int? = 30,
    val updatedAt: Long = 0,
)
