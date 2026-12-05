package app.dosis.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import app.dosis.wear.MainActivity
import app.dosis.wear.NextDoseInfo
import app.dosis.wear.R

/** Complication for any watch face: the time (short) or medicine and time (long) of the next dose. */
class NextDoseComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val info = NextDoseInfo.now()
        return build(request.complicationType, info.medicine, info.time)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, "Omeprazol", "20:00")

    private fun build(type: ComplicationType, medicine: String?, time: String?): ComplicationData? {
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
            else -> null
        }
    }

    private fun plain(s: String) = PlainComplicationText.Builder(s).build()
}
