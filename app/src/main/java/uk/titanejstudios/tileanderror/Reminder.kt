package uk.titanejstudios.tileanderror

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalTime
import java.time.ZonedDateTime

/** The optional once-a-day reminder. Off until the player turns it on in Settings. */
object Reminder {
    const val EXTRA_DAILY = "daily"
    const val ACTION = "uk.titanejstudios.tileanderror.REMIND"
    private const val CHANNEL = "daily"
    private const val KEY = "reminder"

    fun time(context: Context): String = Progress.prefs(context).getString(KEY, "") ?: ""

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun set(context: Context, time: String) {
        val ok = time.isEmpty() || runCatching { LocalTime.parse(time) }.isSuccess
        if (!ok) return
        Progress.prefs(context).edit().putString(KEY, time).apply()
        schedule(context)
    }

    /** Sets the next alarm, or cancels it. Android may deliver it up to 15 minutes late to save battery. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION)
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = runCatching { LocalTime.parse(time(context)) }.getOrNull()
        if (at == null) {
            alarms.cancel(pending)
            return
        }
        alarms.setWindow(
            AlarmManager.RTC_WAKEUP, next(ZonedDateTime.now(), at).toInstant().toEpochMilli(), 15 * 60_000L, pending
        )
    }

    fun next(now: ZonedDateTime, at: LocalTime): ZonedDateTime {
        val today = now.with(at)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun show(context: Context) {
        if (!allowed(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_DAILY, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            1,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(context.getColor(R.color.felt))
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}

/** Runs at reminder time, and after a restart, an update or a clock change to set the alarm again. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminder.ACTION && !Progress.dailyDone(context)) Reminder.show(context)
        Reminder.schedule(context)
    }
}
