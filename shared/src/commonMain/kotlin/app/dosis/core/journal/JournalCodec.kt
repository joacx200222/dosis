package app.dosis.core.journal

import app.dosis.core.model.Dose
import app.dosis.core.model.Medicine
import app.dosis.core.model.Refill
import app.dosis.core.model.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Saves the journal as JSON (a local file on Android). The same text is what gets
 * encrypted and synced to Supabase later.
 */
object JournalCodec {
    /**
     * 2 added settings and updatedAt; 3 derived stock (refills, Stock.countedAt, Dose.loggedAt) and
     * tombstones. Older files still load: missing fields take defaults, and [decode] dates old counts.
     */
    private const val VERSION = 3

    @Serializable
    private data class Saved(
        val version: Int,
        val medicines: List<Medicine>,
        val doses: List<Dose>,
        val settings: Settings = Settings(),
        val refills: List<Refill> = emptyList(),
        val deleted: Map<String, Long> = emptyMap(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    /** Same state gives the same text (sorted), so phone and watch never ping-pong identical copies. */
    fun encode(state: JournalState): String = json.encodeToString(
        Saved.serializer(),
        Saved(
            VERSION,
            state.medicines.values.sortedBy { it.id },
            state.doses.sortedWith(compareBy({ it.at }, { it.id })),
            state.settings,
            state.refills.sortedWith(compareBy({ it.at }, { it.id })),
            state.deleted.entries.sortedBy { it.key }.associate { it.key to it.value },
        ),
    )

    fun decode(text: String): JournalState {
        val saved = json.decodeFromString(Saved.serializer(), text)
        // Before version 3 the count was lowered on every dose and the medicine stamped then, so the
        // stored number was right as of its updatedAt; doses from then on carry loggedAt.
        val medicines = saved.medicines.map { m ->
            val st = m.stock
            if (st != null && st.countedAt == 0L) m.copy(stock = st.copy(countedAt = m.updatedAt)) else m
        }
        return JournalState(medicines.associateBy { it.id }, saved.doses, saved.settings, saved.refills, saved.deleted)
    }

    /** Random ids, so ids from the phone, watch and web never collide once they sync. */
    @OptIn(ExperimentalUuidApi::class)
    fun newId(): String = Uuid.random().toString()
}
