package dev.kwabena.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.share.Invite
import dev.kwabena.focus.watch.WatchService
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
                // "*" for everything, and what is always open.
                val open = intent.getStringExtra("open").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
                val limited = first.copy(
                    groups = first.groups + if (open.isEmpty()) emptyList() else listOf(Group(Config.ESSENTIALS, "Essentials", open, kind = Group.Kind.Open)),
                    limits = listOf(
                        first.limits[0].copy(allow = seconds("visit", 300), back = Back.Break(seconds("away", 300))),
                        first.limits[1].copy(allow = seconds("day", 2700)),
                    ),
                    gate = first.gate.copy(on = intent.getBooleanExtra("gate", false), focus = seconds("focus", 600)),
                    focusLength = seconds("focus", 600),
                    rest = seconds("rest", 300),
                    // So many seconds from now, whatever the time is.
                    night = if (!intent.hasExtra("night")) null else core.rules.days(first).run { Night(true, first.gate.closes, now + seconds("night", 0) - timeOf(dayOf(now), 0)) },
                )
                core.store.reset(
                    if (others.isEmpty()) limited
                    else limited.limited(Group(
                        "others", intent.getStringExtra("name") ?: "Others", others - "*", kind = if ("*" in others) Group.Kind.Everything else Group.Kind.Picked,
                    ), null, seconds("window", 900) to seconds("length", 3600), null).let { it.copy(focusCloses = it.focusCloses + "others") },
                )
            }
            "task" -> core.store.addTask(intent.getStringExtra("title").orEmpty(), 10, intent.getStringExtra("next").orEmpty())
            "start" -> core.store.startFocus(core.data.tasks.firstOrNull { it.doneAt == null }?.id, now)
            // Use that just ended, and a week of it to look at.
            "used" -> core.store.addUses(listOf(Use(intent.getStringExtra("app").orEmpty(), Span(now - intent.getIntExtra("seconds", 60) * SECOND, now))))
            "week" -> {
                val apps = intent.getStringExtra("apps").orEmpty().split(',')
                val random = Random(7)
                core.store.addUses((0..6).flatMap { day ->
                    val from = core.rules.days(core.config).start(now) - day * 24 * HOUR
                    listOf(3, 4, 5, 8, 9, 13, 14, 16, 17, 18).filter { random.nextInt(4) > 0 }.map { hour ->
                        val start = from + hour * HOUR + random.nextLong(30 * MINUTE)
                        Use(apps[random.nextInt(apps.size)], Span(start, start + random.nextLong(4, 48) * MINUTE))
                    }.filter { it.span.end < now }
                }.sortedBy { it.span.start })
                repeat(4) { core.store.stopped(apps[0], now) }
            }
            "news" -> context.updates.run { place = intent.getStringExtra("at").orEmpty(); look(again = true) }
            "stop" -> { core.store.stopFocus(now); core.store.endRest(now) }
            "pass" -> core.usePass()
            // For less time than there is a button for.
            "shut" -> core.store.shut(listOf(intent.getStringExtra("group") ?: Config.SOCIAL), now + intent.getIntExtra("seconds", 20) * SECOND, now)
            "join" -> CoroutineScope(Dispatchers.Main).launch {
                context.link.join(Invite(intent.getStringExtra("server").orEmpty(), "key", intent.getStringExtra("key").orEmpty()), "Pixel 5")?.let { Log.w("Link", it) }
            }
        }
        val app = intent.getStringExtra("app").orEmpty()
        val used = core.data.history.uses.groupBy { it.app }.mapValues { (_, uses) -> uses.sumOf { it.span.length } / SECOND }
        resultData = "on=${WatchService.isOn(context)} closed=${core.status(app)?.closed} left=${core.status(app)?.left?.div(SECOND)} open=${core.config.opener(app)?.id} asks=${core.unsorted(app)} link=${if (core.data.home == null) null else context.link.status.value} focus=${core.data.history.session?.running} rest=${core.rules.rest(core.config, core.data.history, now)?.left(now)?.div(SECOND)} used=$used stops=${core.data.stops.size}"
    }
}
