package dev.kwabena.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.watch.WatchService

/**
 * Lets the emulator checks set short limits and read back what happened. Not in release builds.
 * Only a shell may send to it, because it asks for the DUMP permission.
 */
class Remote : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val core = context.core
        val now = core.clock.now()
        when (intent.getStringExtra("do")) {
            "set" -> {
                val apps = intent.getStringExtra("apps").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
                fun seconds(name: String, default: Int) = intent.getIntExtra(name, default) * SECOND
                val first = Config.first(apps)
                val others = intent.getStringExtra("others").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
                val limited = first.copy(
                    limits = listOf(
                        first.limits[0].copy(allow = seconds("visit", 300), back = Back.Break(seconds("away", 300))),
                        first.limits[1].copy(allow = seconds("day", 2700)),
                    ),
                    gate = first.gate.copy(on = intent.getBooleanExtra("gate", false), focus = seconds("focus", 600)),
                    focusLength = seconds("focus", 600),
                )
                core.store.reset(
                    if (others.isEmpty()) limited
                    else limited.limited(Group("others", "Others", others), null, seconds("window", 900) to seconds("length", 3600), null),
                )
            }
            "task" -> core.store.addTask(intent.getStringExtra("title").orEmpty(), 10, intent.getStringExtra("next").orEmpty())
            "start" -> core.store.startFocus(core.data.tasks.firstOrNull { it.doneAt == null }?.id, now)
            "stop" -> core.store.stopFocus(now)
            "pass" -> core.usePass()
        }
        val app = intent.getStringExtra("app").orEmpty()
        val used = core.data.history.uses.groupBy { it.app }.mapValues { (_, uses) -> uses.sumOf { it.span.length } / SECOND }
        resultData = "on=${WatchService.isOn(context)} closed=${core.status(app)?.closed} left=${core.status(app)?.left?.div(SECOND)} used=$used stops=${core.data.stops.size}"
    }
}
