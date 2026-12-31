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
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.ui.BREAK_OVER

/** Rings when the first stretch of focus is done and when a break is over, also when the phone is asleep. */
class Ring : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Focus", NotificationManager.IMPORTANCE_HIGH))
        val core = context.core
        val rest = core.rules.rest(core.config, core.data.history, core.clock.now())
        val minutes = core.config.focusLength / MINUTE
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_done)
            .setContentTitle(if (rest != null) BREAK_OVER else if (minutes == 10L) "You did your ten" else "You did your $minutes minutes")
            .setContentText(if (rest != null) "Start focus when you are ready." else "Stop or keep going, both count.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    companion object {
        private const val CHANNEL = "focus"

        /** Call whenever focus or a break starts, pauses or stops. */
        fun set(context: Context, core: Core, data: Data) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val ring = PendingIntent.getBroadcast(context, 0, Intent(context, Ring::class.java), PendingIntent.FLAG_IMMUTABLE)
            alarms.cancel(ring)
            val now = core.clock.now()
            val config = data.configs.at(now)
            val rest = core.rules.rest(config, data.history, now)
            val session = data.history.session
            val left = rest?.left(now) ?: session?.let { config.focusLength - it.done(now) }
            // What it said last stays for as long as it is true.
            if (left == null || left > SECOND) context.getSystemService(NotificationManager::class.java).cancel(1)
            if (left == null || session?.running == false) return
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
