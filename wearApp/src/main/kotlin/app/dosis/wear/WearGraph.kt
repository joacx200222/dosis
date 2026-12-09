package app.dosis.wear

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.util.AtomicFile
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import app.dosis.core.data.InteractionDataParser
import app.dosis.core.data.InteractionDataStore
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.journal.Journal
import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import app.dosis.sync.JournalSync
import app.dosis.wear.complication.NextDoseComplicationService
import app.dosis.wear.reminders.WearReminders
import app.dosis.wear.tile.DosisTileService
import androidx.wear.phone.interactions.notifications.BridgingConfig
import androidx.wear.phone.interactions.notifications.BridgingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.File
import kotlin.concurrent.thread

class DosisWearApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WearGraph.init(this)
    }
}

/**
 * The watch keeps its own copy of the journal in files/journal.json, so it works without the
 * phone nearby, and syncs with the phone over the Wear Data Layer when they are connected.
 * The tile and the complication read the same copy.
 */
object WearGraph {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Same bundled interaction file as the phone; parsed only when the app UI opens (not for tiles). */
    val interactionData = InteractionDataStore()

    val journal: Journal by lazy {
        Journal(InteractionEngine(interactionData), load()) { JournalCodec.newId() }
    }

    @OptIn(FlowPreview::class)
    fun init(context: Context) {
        app = context.applicationContext
        // The watch shows its own reminders (WearReminders); don't also mirror the phone's.
        runCatching { BridgingManager.fromContext(app).setConfig(BridgingConfig.Builder(app, false).build()) }
        scope.launch {
            journal.state.collect { state ->
                save(state)
                refreshSurfaces()
                WearReminders.reschedule(app, state)
                WearReminders.clearHandled(app, state)
            }
        }
        scope.launch {
            JournalSync.pull(app).forEach { journal.merge(it) }
            JournalSync.push(app, journal.state.value)
            journal.state.drop(1).debounce(1_000).collect { JournalSync.push(app, it) }
        }
    }

    @Volatile private var loadingData = false

    fun loadInteractionData() {
        if (loadingData) return
        loadingData = true
        thread(name = "dosis-interactions", isDaemon = true) {
            val text = app.assets.open("interactions.tsv").bufferedReader().use { it.readText() }
            interactionData.set(InteractionDataParser.parse(text))
        }
    }

    /** Synchronous save, for the sync listener that may be stopped right after returning. */
    fun flush() {
        val state = journal.state.value
        save(state)
        refreshSurfaces()
        WearReminders.reschedule(app, state)
        WearReminders.clearHandled(app, state)
    }

    /** Asks the system to redraw the tile and the complication with the new next dose. */
    private fun refreshSurfaces() {
        runCatching { TileService.getUpdater(app).requestUpdate(DosisTileService::class.java) }
        runCatching {
            ComplicationDataSourceUpdateRequester
                .create(app, ComponentName(app, NextDoseComplicationService::class.java))
                .requestUpdateAll()
        }
    }

    private val file by lazy { AtomicFile(File(app.filesDir, "journal.json")) }

    private fun load(): JournalState =
        runCatching { JournalCodec.decode(file.readFully().decodeToString()) }.getOrElse { JournalState() }

    @Synchronized
    private fun save(state: JournalState) {
        val out = file.startWrite()
        try {
            out.write(JournalCodec.encode(state).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
        }
    }
}
