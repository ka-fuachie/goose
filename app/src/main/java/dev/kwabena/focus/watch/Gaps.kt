package dev.kwabena.focus.watch

import android.app.AppOpsManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import dev.kwabena.focus.Core
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use

/** One line of Android's own usage record. */
data class Moment(val app: String, val screen: String, val time: Long, val kind: Kind) {
    enum class Kind { Shown, Hidden, ScreenOff }
}

/** Turns [moments] into uses. An app can have several screens, so it counts until the last one is hidden. */
fun usesFrom(moments: List<Moment>, until: Long): List<Use> {
    val uses = mutableListOf<Use>()
    val shown = mutableMapOf<String, MutableSet<String>>()
    val since = mutableMapOf<String, Long>()

    fun end(app: String, time: Long) {
        shown -= app
        since.remove(app)?.let { if (time > it) uses += Use(app, Span(it, time)) }
    }

    for (moment in moments.sortedBy { it.time }) {
        when (moment.kind) {
            Moment.Kind.Shown -> {
                // The next app can appear before Android says the last one is hidden.
                shown.keys.filter { it != moment.app }.forEach { end(it, moment.time) }
                shown.getOrPut(moment.app) { mutableSetOf() } += moment.screen
                since.getOrPut(moment.app) { moment.time }
            }
            Moment.Kind.Hidden -> {
                val screens = shown[moment.app] ?: continue
                screens -= moment.screen
                if (screens.isEmpty()) end(moment.app, moment.time)
            }
            Moment.Kind.ScreenOff -> since.keys.toList().forEach { end(it, moment.time) }
        }
    }
    since.keys.toList().forEach { end(it, until) }
    return uses.sortedBy { it.span.start }
}

@Suppress("DEPRECATION") // The replacement needs a newer Android than the app supports.
fun Context.canReadUsage(): Boolean {
    val ops = getSystemService(AppOpsManager::class.java)
    return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
}

/** Fills in what happened while the service was off, from Android's usage record. */
fun Context.fillGap(core: Core, counts: (String) -> Boolean) {
    val from = core.data.watchedAt ?: return
    val now = core.clock.now()
    if (now - from < MINUTE || !canReadUsage()) return

    val events = getSystemService(UsageStatsManager::class.java).queryEvents(core.clock.toWall(from), core.clock.toWall(now)) ?: return
    val moments = buildList {
        val event = Event()
        while (events.getNextEvent(event)) {
            val kind = when (event.eventType) {
                Event.ACTIVITY_RESUMED -> Moment.Kind.Shown
                Event.ACTIVITY_PAUSED, Event.ACTIVITY_STOPPED -> Moment.Kind.Hidden
                Event.SCREEN_NON_INTERACTIVE -> Moment.Kind.ScreenOff
                else -> continue
            }
            add(Moment(event.packageName.orEmpty(), event.className.orEmpty(), core.clock.fromWall(event.timeStamp), kind))
        }
    }
    core.store.addUses(usesFrom(moments, now).filter { counts(it.app) })
}
