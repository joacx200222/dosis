package app.dosis.android.sync

import app.dosis.android.AppGraph
import app.dosis.sync.JournalSync
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

/** The watch published its journal: merge it, save, and re-plan reminders. Runs on a background thread. */
class SyncListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val remote = JournalSync.fromEvents(this, dataEvents)
        if (remote.isEmpty()) return
        remote.forEach { AppGraph.journal.merge(it) }
        AppGraph.flush()
    }
}
