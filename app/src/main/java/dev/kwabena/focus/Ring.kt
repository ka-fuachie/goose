package dev.kwabena.focus

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.at

/** Rings when the first stretch of focus is done, also when the phone is asleep. */
class Ring : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Focus", NotificationManager.IMPORTANCE_HIGH))
        val minutes = context.core.config.focusLength / MINUTE
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_done)
            .setContentTitle(if (minutes == 10L) "You did your ten" else "You did your $minutes minutes")
            .setContentText("Stop or keep going, both count.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    companion object {
        private const val CHANNEL = "focus"

        /** Call whenever focus starts, pauses or stops. */
        fun set(context: Context, core: Core, data: Data) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val ring = PendingIntent.getBroadcast(context, 0, Intent(context, Ring::class.java), PendingIntent.FLAG_IMMUTABLE)
            alarms.cancel(ring)
            if (data.history.session == null) context.getSystemService(NotificationManager::class.java).cancel(1)
            val now = core.clock.now()
            val session = data.history.session?.takeIf { it.running } ?: return
            val left = data.configs.at(now).focusLength - session.done(now)
            if (left <= 0) return
            val time = core.clock.toWall(now + left)
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            try {
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(time, open), ring)
            } catch (_: SecurityException) {
                // Not allowed to be exact, so it may ring a little late.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, ring)
            }
        }
    }
}
