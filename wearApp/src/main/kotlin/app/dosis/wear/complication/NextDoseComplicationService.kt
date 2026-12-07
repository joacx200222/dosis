package app.dosis.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import app.dosis.wear.MainActivity
import app.dosis.wear.NextDoseInfo
import app.dosis.wear.R

/** Complication for any watch face: the next dose (short or long text) or today's doses as a ring (2/3). */
class NextDoseComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val info = NextDoseInfo.now()
        return build(request.complicationType, info.medicine, info.time, info.takenToday, info.plannedToday)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, "Omeprazol", "20:00", 2, 3)

    private fun build(type: ComplicationType, medicine: String?, time: String?, taken: Int, planned: Int): ComplicationData? {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_dosis_pill)).build()
        val description = plain(if (medicine == null) "Sin tomas programadas" else "Próxima toma: $medicine a las $time")
        return when (type) {
            ComplicationType.SHORT_TEXT ->
                ShortTextComplicationData.Builder(plain(time ?: "—"), description)
                    .setTitle(plain(medicine?.take(8) ?: "dosis"))
                    .setMonochromaticImage(icon)
                    .setTapAction(tap)
                    .build()
            ComplicationType.LONG_TEXT ->
                LongTextComplicationData.Builder(plain(if (medicine == null) "Nada programado" else "$medicine · $time"), description)
                    .setTitle(plain("Próxima toma"))
                    .setMonochromaticImage(icon)
                    .setTapAction(tap)
                    .build()
            // Ring: doses taken today out of those planned, "2/3" in the middle.
            ComplicationType.RANGED_VALUE -> {
                val max = planned.coerceAtLeast(1).toFloat()
                RangedValueComplicationData.Builder(
                    taken.coerceAtMost(planned.coerceAtLeast(1)).toFloat(), 0f, max,
                    plain("Hoy: $taken de $planned tomas"),
                )
                    .setText(plain(if (planned == 0) "$taken" else "$taken/$planned"))
                    .setMonochromaticImage(icon)
                    .setTapAction(tap)
                    .build()
            }
            else -> null
        }
    }

    private fun plain(s: String) = PlainComplicationText.Builder(s).build()
}
