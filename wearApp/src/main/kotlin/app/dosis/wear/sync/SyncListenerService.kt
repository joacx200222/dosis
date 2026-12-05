package app.dosis.wear.sync

import app.dosis.sync.JournalSync
import app.dosis.wear.WearGraph
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

/** The phone published its journal: merge it, save, and refresh the tile and complication. */
class SyncListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val remote = JournalSync.fromEvents(this, dataEvents)
        if (remote.isEmpty()) return
        remote.forEach { WearGraph.journal.merge(it) }
        WearGraph.flush()
    }
}
