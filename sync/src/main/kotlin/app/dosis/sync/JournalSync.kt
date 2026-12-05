package app.dosis.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

/**
 * Phone <-> watch sync over the Wear Data Layer.
 *
 * Each device publishes its whole journal (JSON, as an Asset so there is no 100 KB limit) under
 * [PATH]. Each device merges what the other publishes ([JournalState.mergedWith] keeps every dose
 * and the newest copy of each medicine), saves, and publishes the merged result. Merging is
 * idempotent and the encoding is stable, so the two copies converge and then go quiet.
 *
 * Every call blocks: use it off the main thread. Without Google Play services or a paired
 * device the calls fail quietly and the app keeps working on its own copy.
 */
object JournalSync {
    const val PATH = "/journal"
    private const val KEY = "journal"
    private const val TAG = "dosis-sync"
    private const val TIMEOUT_S = 15L

    /** Publishes this device's journal. */
    fun push(context: Context, state: JournalState) {
        runCatching {
            val bytes = JournalCodec.encode(state).encodeToByteArray()
            val request = PutDataMapRequest.create(PATH).apply {
                dataMap.putAsset(KEY, Asset.createFromBytes(bytes))
            }.asPutDataRequest().setUrgent()
            Tasks.await(Wearable.getDataClient(context).putDataItem(request), TIMEOUT_S, TimeUnit.SECONDS)
        }.onFailure { Log.i(TAG, "push skipped: ${it.message}") }
    }

    /** Journals the OTHER devices have published (e.g. when the app starts). */
    fun pull(context: Context): List<JournalState> = runCatching {
        val local = localNodeId(context)
        val client = Wearable.getDataClient(context)
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(PATH).build()
        val buffer = Tasks.await(client.getDataItems(uri, DataClient.FILTER_LITERAL), TIMEOUT_S, TimeUnit.SECONDS)
        try {
            buffer.filter { it.uri.host != local }.mapNotNull { decode(context, it) }
        } finally {
            buffer.release()
        }
    }.getOrElse {
        Log.i(TAG, "pull skipped: ${it.message}")
        emptyList()
    }

    /** Journals from a WearableListenerService.onDataChanged batch, ignoring this device's own. */
    fun fromEvents(context: Context, events: DataEventBuffer): List<JournalState> {
        val local = runCatching { localNodeId(context) }.getOrNull()
        return events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == PATH }
            .map { it.dataItem.freeze() }
            .filter { it.uri.host != local }
            .mapNotNull { decode(context, it) }
    }

    private fun localNodeId(context: Context): String =
        Tasks.await(Wearable.getNodeClient(context).localNode, TIMEOUT_S, TimeUnit.SECONDS).id

    private fun decode(context: Context, item: DataItem): JournalState? = runCatching {
        val asset = DataMapItem.fromDataItem(item).dataMap.getAsset(KEY) ?: return null
        val response = Tasks.await(Wearable.getDataClient(context).getFdForAsset(asset), TIMEOUT_S, TimeUnit.SECONDS)
        val text = response.inputStream.use { it.readBytes().decodeToString() }
        JournalCodec.decode(text)
    }.onFailure { Log.w(TAG, "could not read a synced journal", it) }.getOrNull()
}
