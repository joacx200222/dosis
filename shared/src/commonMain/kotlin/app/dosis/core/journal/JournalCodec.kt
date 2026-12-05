package app.dosis.core.journal

import app.dosis.core.model.Dose
import app.dosis.core.model.Medicine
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
    /** 2 added settings and updatedAt; version 1 files still load (missing fields take defaults). */
    private const val VERSION = 2

    @Serializable
    private data class Saved(
        val version: Int,
        val medicines: List<Medicine>,
        val doses: List<Dose>,
        val settings: Settings = Settings(),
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
        ),
    )

    fun decode(text: String): JournalState {
        val saved = json.decodeFromString(Saved.serializer(), text)
        return JournalState(saved.medicines.associateBy { it.id }, saved.doses, saved.settings)
    }

    /** Random ids, so ids from the phone, watch and web never collide once they sync. */
    @OptIn(ExperimentalUuidApi::class)
    fun newId(): String = Uuid.random().toString()
}
