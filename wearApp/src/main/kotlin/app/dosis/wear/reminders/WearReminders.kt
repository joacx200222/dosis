package app.dosis.wear.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.dosis.core.journal.JournalState
import app.dosis.core.model.DoseStatus
import app.dosis.core.schedule.ReminderKind
import app.dosis.core.schedule.ReminderPlanner
import app.dosis.core.time.hhmm
import app.dosis.core.time.nowLocal
import app.dosis.wear.MainActivity
import app.dosis.wear.R
import app.dosis.wear.WearGraph
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/**
 * The watch's own reminders, from its own copy of the journal, so they arrive even when the
 * phone is far away. The phone's notifications are not bridged (see WearGraph.init), so each
 * reminder shows once, with Tomada / Posponer 10 min / Omitir handled right on the watch.
 */
@OptIn(ExperimentalTime::class)
object WearReminders {
    private const val CHANNEL = "reminders"
    private const val REQUEST_NEXT = 1
    const val EXTRA_MEDICINE = "medicine"
    const val EXTRA_SCHEDULED = "scheduled"

    private fun LocalDateTime.millis() = toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    private fun LocalDateTime.shift(d: kotlin.time.Duration) =
        (toInstant(TimeZone.currentSystemDefault()) + d).toLocalDateTime(TimeZone.currentSystemDefault())

    fun id(medicineId: String, at: LocalDateTime) = "$medicineId@$at".hashCode()

    /** One alarm for the next reminder; called whenever the journal changes. */
    fun reschedule(context: Context, state: JournalState) {
        val am = context.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(
            context, REQUEST_NEXT, Intent(context, WearReminderReceiver::class.java).setAction(WearReminderReceiver.ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = ReminderPlanner.nextBatch(state, nowLocal())
        if (next == null) am.cancel(fire) else set(am, next.first.millis(), fire)
    }

    fun snooze(context: Context, medicineId: String, at: LocalDateTime) {
        val pi = PendingIntent.getBroadcast(
            context, id(medicineId, at),
            Intent(context, WearReminderReceiver::class.java).setAction(WearReminderReceiver.ACTION_SNOOZE_FIRE)
                .putExtra(EXTRA_MEDICINE, medicineId).putExtra(EXTRA_SCHEDULED, at.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        set(context.getSystemService(AlarmManager::class.java), nowLocal().shift(10.minutes).millis(), pi)
    }

    private fun set(am: AlarmManager, millis: Long, pi: PendingIntent) {
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
    }

    fun show(context: Context, state: JournalState, medicineId: String, at: LocalDateTime, kind: ReminderKind) {
        val med = state.medicines[medicineId] ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_dosis_pill)
            .setColor(0xFFFF48B0.toInt())
            .setContentTitle(if (kind == ReminderKind.DUE) "Hora de tu ${med.displayName}" else "¿Ya tomaste ${med.name}?")
            .setContentText(if (kind == ReminderKind.DUE) "Programada a las ${at.hhmm()}." else "Era a las ${at.hhmm()}.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addExtras(Bundle().apply {
                putString(EXTRA_MEDICINE, medicineId)
                putString(EXTRA_SCHEDULED, at.toString())
            })
            .addAction(0, "Tomada", action(context, WearReminderReceiver.ACTION_TAKEN, medicineId, at))
            .addAction(0, "Posponer 10 min", action(context, WearReminderReceiver.ACTION_SNOOZE, medicineId, at))
            .addAction(0, "Omitir", action(context, WearReminderReceiver.ACTION_SKIP, medicineId, at))
            .build()
        NotificationManagerCompat.from(context).notify(id(medicineId, at), n)
    }

    private fun action(context: Context, action: String, medicineId: String, at: LocalDateTime): PendingIntent =
        PendingIntent.getBroadcast(
            context, "$action$medicineId$at".hashCode(),
            Intent(context, WearReminderReceiver::class.java).setAction(action)
                .putExtra(EXTRA_MEDICINE, medicineId).putExtra(EXTRA_SCHEDULED, at.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Removes reminders whose dose is already logged, here or on the phone (it arrives by sync). */
    fun clearHandled(context: Context, state: JournalState) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.activeNotifications }.getOrNull()?.forEach { sbn ->
            val extras = sbn.notification.extras
            val med = extras.getString(EXTRA_MEDICINE) ?: return@forEach
            val at = extras.getString(EXTRA_SCHEDULED)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return@forEach
            if (ReminderPlanner.isHandled(state, med, at)) nm.cancel(sbn.id)
        }
    }

    /** Every reminder due since the last check, the follow-up winning over the first one. */
    fun showDue(context: Context) {
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val now = nowLocal()
        val last = prefs.getString("lastCheck", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?.takeIf { it in now.shift(-12.hours)..now } ?: now.shift(-15.minutes)
        val state = WearGraph.journal.state.value
        ReminderPlanner.events(state, last).filter { it.fireAt <= now }
            .groupBy { it.medicineId to it.scheduledAt }.values.map { g -> g.maxBy { it.fireAt } }
            .forEach { show(context, state, it.medicineId, it.scheduledAt, it.kind) }
        prefs.edit().putString("lastCheck", now.toString()).apply()
        reschedule(context, state)
    }
}

class WearReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val med = intent.getStringExtra(WearReminders.EXTRA_MEDICINE)
        val at = intent.getStringExtra(WearReminders.EXTRA_SCHEDULED)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        val journal = WearGraph.journal
        when (intent.action) {
            ACTION_FIRE -> WearReminders.showDue(context)
            ACTION_TAKEN, ACTION_SKIP -> if (med != null && at != null) {
                journal.state.value.medicines[med]?.let {
                    journal.logDose(it, nowLocal(), addToCabinet = true, status = if (intent.action == ACTION_TAKEN) DoseStatus.TAKEN else DoseStatus.SKIPPED)
                }
                NotificationManagerCompat.from(context).cancel(WearReminders.id(med, at))
                WearGraph.flush()
            }
            ACTION_SNOOZE -> if (med != null && at != null) {
                NotificationManagerCompat.from(context).cancel(WearReminders.id(med, at))
                WearReminders.snooze(context, med, at)
            }
            ACTION_SNOOZE_FIRE -> if (med != null && at != null) {
                val state = journal.state.value
                if (!ReminderPlanner.isHandled(state, med, at)) WearReminders.show(context, state, med, at, ReminderKind.FOLLOW_UP)
            }
            // Boot, clock or time-zone change, app update.
            else -> WearReminders.reschedule(context, journal.state.value)
        }
    }

    companion object {
        const val ACTION_FIRE = "app.dosis.wear.reminder.FIRE"
        const val ACTION_TAKEN = "app.dosis.wear.reminder.TAKEN"
        const val ACTION_SKIP = "app.dosis.wear.reminder.SKIP"
        const val ACTION_SNOOZE = "app.dosis.wear.reminder.SNOOZE"
        const val ACTION_SNOOZE_FIRE = "app.dosis.wear.reminder.SNOOZE_FIRE"
    }
}
