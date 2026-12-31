package dev.kwabena.focus.desk

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.page.blockPage
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.AppUse
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.DAY
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Usage
import dev.kwabena.focus.rules.usage
import dev.kwabena.focus.share.MAC
import dev.kwabena.focus.share.Server
import dev.kwabena.focus.share.twins
import dev.kwabena.focus.ui.ANYTHING
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.DotFont
import dev.kwabena.focus.ui.EVERYTHING
import dev.kwabena.focus.ui.Question
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.blocked
import dev.kwabena.focus.ui.clockTime
import dev.kwabena.focus.ui.Closable
import dev.kwabena.focus.ui.closables
import dev.kwabena.focus.ui.countUp
import dev.kwabena.focus.ui.counting
import dev.kwabena.focus.ui.countdown
import dev.kwabena.focus.ui.differences
import dev.kwabena.focus.ui.explain
import dev.kwabena.focus.ui.forTomorrow
import dev.kwabena.focus.ui.fullDate
import dev.kwabena.focus.ui.headline
import dev.kwabena.focus.ui.minutes
import dev.kwabena.focus.ui.minutesUp
import dev.kwabena.focus.ui.nextTask
import dev.kwabena.focus.ui.question
import dev.kwabena.focus.ui.resting
import dev.kwabena.focus.ui.since
import dev.kwabena.focus.ui.standings
import dev.kwabena.focus.ui.weekday
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.Seen
import dev.kwabena.focus.watch.hasSite
import dev.kwabena.focus.watch.hostIn
import dev.kwabena.focus.watch.siteIn
import dev.kwabena.focus.watch.siteName
import dev.kwabena.focus.watch.siteOf
import kotlin.math.abs

/** The focus timer. */
data class Going(
    val running: Boolean,
    val paused: Boolean,
    /** 06:42, what is left or, after that, what was done. */
    val clock: String,
    val minutes: Long,
    /** How much of it is done, from 0 to 1. */
    val part: Double,
    val title: String,
    val next: String,
    /** "Started 10:02" */
    val line: String,
    /** A break after focus, which is not running or paused then. It is still there when it is [over], until somebody ends it. */
    val resting: Boolean = false,
    val over: Boolean = false,
    /** "Social is open", during a break. */
    val opens: String = "",
    /** What it is about, or what is next after a break. */
    val task: String = title,
) {
    /** There is something to stop. */
    val busy: Boolean get() = running || paused || resting
}

/** What the panel and Today show. */
data class Now(
    val date: String,
    val time: String,
    val timer: Going,
    /** Still to do. The first is the one to start with. */
    val tasks: List<Task>,
    val done: List<Task>,
    val standings: List<Standing>,
    val passes: Int,
    /** "Keep Social closed until ..." Null when there is no morning gate, or it is open, and it is not closed for the evening. */
    val gate: String?,
    val waiting: Boolean,
) {
    val closed: List<Standing> get() = standings.filter { it.closed }
    val open: List<Standing> get() = standings.filter { !it.closed && !it.quiet }
    val quiet: List<Standing> get() = standings.filter { !it.closed && it.quiet }
}

/** What the screen over a closed app says. */
data class Wall(
    val app: String,
    val name: String,
    val quiet: String,
    val loud: String,
    /** With the parts that matter between stars. */
    val why: String,
    val clock: String?,
    val label: String,
    val title: String,
    val next: String,
    val running: Boolean,
    /** What to do is for tomorrow, so there is no button for it. */
    val tomorrow: Boolean,
    /** "Use a pass, 2 left" */
    val pass: String?,
    val closed: Boolean,
)

/** One line of Usage. */
data class Used(val app: String, val name: String, val compared: String, val time: String)

/** A day of the week, and how warm each part of it is, from 0 to 3. */
data class WeekRow(val day: String, val heat: List<Int>)

data class Week(
    val title: String, val hours: Long, val minutes: Long, val mostly: String, val stops: String?,
    val rows: List<WeekRow>, val hoursAlong: List<String>, val apps: List<Used>,
    /** Total of the week, and of each of its days in minutes. */
    val total: String, val days: List<Long>,
)

data class Entry(val time: String, val lines: List<String>, val note: String)
data class LogDay(val day: String, val entries: List<Entry>)
data class DeviceLine(val id: String, val name: String, val mac: Boolean, val line: String, val leaving: Boolean)
data class Named(val id: String, val name: String)

/** Puts what a [desk] knows into what a Mac shows. */
class Face(private val desk: Desk) {
    /** Names of the apps on this Mac that can be opened, by id. */
    var names: Map<String, String> = emptyMap()
        set(value) {
            field = value
            same = emptyMap()
            known = -1
        }
    var fixed: Set<String> = emptySet()

    val here: List<String> get() = names.keys.sortedBy { name(it).lowercase() }
    val there: List<String> get() = others.values.sortedBy { it.name.lowercase() }.map { it.app }

    private var known = -1
    private var others = emptyMap<String, dev.kwabena.focus.share.Elsewhere>()
        get() {
            if (known != desk.version) {
                known = desk.version
                val list = desk.elsewhere()
                if (list != field.values.toList() || same.isEmpty()) {
                    field = list.associateBy { it.app }
                    same = twins(names, list)
                }
            }
            return field
        }
    private var same = emptyMap<String, String>()

    fun name(app: String): String = names[app] ?: when {
        app == EVERYTHING -> "Everything"
        app.startsWith(SITE) -> app.removePrefix(SITE)
        else -> others[app]?.name ?: siteOf(app)?.let(::siteName) ?: app.removePrefix(MAC).substringAfterLast('.')
    }

    fun alike(app: String): String = others.let { same[app] ?: app }

    /** The hash of the icon another device has for [app]. */
    fun iconOf(app: String): String? = others[app]?.icon
    /** The website that has the icon of [app]. */
    fun siteFor(app: String): String? = if (app.startsWith(SITE)) app.removePrefix(SITE) else if (app in names) null else siteOf(app)
    fun marked(app: String): Boolean = app !in names && hasSite(app)

    fun today(wanted: Config): Config = desk.today(wanted)

    // Watching

    /** Whether there is a website to look out for. */
    val looksAtSites: Boolean get() = chosen.any(::hasSite)
    private val chosen: Set<String> get() = desk.config.groups.flatMap { it.apps }.toSet()

    /** What to call the page at [address] in [browser]: the browser, the website if it is in a group, or both. */
    fun seen(browser: String, address: String?): List<Seen> {
        val config = desk.config
        val site = address?.let(::hostIn)?.let { siteIn(it, chosen) } ?: return listOf(Seen(browser))
        return listOfNotNull(Seen(site, browser = browser), Seen(browser).takeIf { config.countsBrowser(browser, site) })
    }

    /** Whether a rule says anything about [app], so it counts beside another window too. */
    fun ruled(app: String): Boolean = desk.status(app, desk.now()) != null

    /** "20 min", or null when nothing runs out. */
    fun left(standing: Standing): String? = standing.left?.let { "${minutesUp(it)} min" }

    /** 10:41 */
    fun clock(time: Long): String = clockTime(time, desk.zone)

    // Screens

    private fun timer(tasks: List<Task>): Going {
        val session = desk.session
        val now = desk.now()
        resting(desk.rules, desk.config, desk.history(), tasks, desk.zone, now, ::alike)?.run {
            return Going(
                false, false, clock, minutesUp(left), part.toDouble(), title, next, if (over) "Start when you are ready" else ends.replaceFirstChar { it.uppercase() },
                resting = true, over = over, opens = opens, task = task?.title.orEmpty(),
            )
        }
        val length = desk.config.focusLength
        val task = if (session == null) tasks.firstOrNull { it.doneAt == null } else tasks.firstOrNull { it.id == session.task }
        val done = session?.done(now) ?: 0
        val left = length - done
        return Going(
            session?.running == true, session != null && !session.running, if (left > 0) countdown(left) else countUp(done),
            (if (left > 0) left + MINUTE - 1 else done) / MINUTE, (done.toDouble() / length).coerceAtMost(1.0),
            task?.title ?: ANYTHING, task?.next.orEmpty(),
            when {
                session == null -> minutes(length / MINUTE) + if (desk.rules.gateLeft(desk.config, desk.history(), now) > 0 && desk.config.gate.closes.isNotEmpty() && !desk.rules.winding(desk.config, desk.history(), now)) ", then open" else ""
                session.running -> "Started ${clockTime(session.start, desk.zone)}"
                else -> "Paused at ${clockTime(session.runs.last().end ?: now, desk.zone)}"
            },
        )
    }

    fun now(): Now {
        val now = desk.now()
        val config = desk.config
        val tasks = desk.tasks
        val left = desk.rules.gateLeft(config, desk.history(), now)
        return Now(
            fullDate(now, desk.zone), clockTime(now, desk.zone), timer(tasks), tasks.filter { it.doneAt == null }, tasks.filter { it.doneAt != null },
            standings(desk.rules, config, desk.history(), desk.zone, now, desk.wanted, ::alike), desk.passesLeft,
            when {
                desk.rules.winding(config, desk.history(), now) -> "Closed until morning"
                left > 0 && config.gate.closes.isNotEmpty() -> "Opens after ${minutes((left + MINUTE - 1) / MINUTE)} of focus"
                else -> null
            }, desk.waiting,
        )
    }

    private fun blocked(app: String): Blocked = blocked(app, desk.rules, desk.config, desk.history(), desk.tasks, desk.zone, desk.now())

    fun wall(app: String): Wall {
        val state = blocked(app)
        val name = name(app)
        val (quiet, loud) = state.headline(name)
        val focusing = state.focused != null || state.paused
        val task = if (focusing) state.focusTask else state.tasks.firstOrNull()
        val reason = state.reason
        return Wall(
            app, name, quiet, loud, state.explain(),
            when {
                reason is Reason.Night -> null
                state.focused != null -> state.focused.let { if (it < state.focusLength) countdown(state.focusLength - it) else countUp(it) }
                else -> reason?.counting(state.now)?.let(::countdown)
            },
            if (state.paused) "You paused" else if (focusing) "You are on" else if (state.forTomorrow) "First thing tomorrow" else "Meanwhile", task?.title ?: ANYTHING, task?.next.orEmpty(), state.focused != null, state.forTomorrow,
            if (reason != null && !focusing && state.passesLeft > 0) "Use a pass, ${state.passesLeft} left" else null, reason != null,
        )
    }

    /** What to ask about [app], or null when there is nothing to ask. */
    fun question(app: String): Question? = if (desk.unsorted(app)) question(app, name(app), desk.rules, desk.config, desk.history(), desk.zone, desk.now()) else null

    /** Answers it, for the same app on other devices too. */
    fun answer(app: String, answer: Answer) { desk.answer(same(app), answer) }

    /** [app], and what it is on other devices. */
    fun same(app: String): Set<String> = others.keys.filter { alike(it) == app }.toSet() + app

    /** The apps nobody sorted yet, on this Mac and only on other devices. */
    fun unsorted(): Pair<List<String>, List<String>> {
        val left = desk.unsorted(names.keys + others.keys)
        if (left.isEmpty()) return Pair(emptyList(), emptyList())
        val mine = here.filter { it in left }
        return Pair(mine, there.filter { it in left && alike(it) !in mine })
    }

    /** "20 left", or null when all of them are sorted. */
    fun toSort(): String? = unsorted().let { (here, there) -> here.size + there.size }.let { if (it == 0) null else "$it left" }

    /** The same as a web page, for when [app] was open in a browser at [host]. */
    fun page(app: String, host: String): String = blockPage(blocked(app), name(app), host)

    /** Starts what is first, or goes on with what was paused or what there was a break from. */
    fun go() {
        if (desk.session != null) return desk.resumeFocus()
        val left = desk.tasks.filter { it.doneAt == null }
        desk.startFocus((if (desk.rest == null) left.firstOrNull() else nextTask(desk.history(), left))?.id)
    }

    /** Ends focus, or the break there is. */
    fun stop() { if (desk.session == null) desk.endRest() else desk.stopFocus() }

    /** The groups that can be closed for a while. */
    fun closables(): List<Closable> = closables(desk.rules, desk.config, desk.history(), desk.zone, desk.now(), ::alike)

    val groups: List<Named> get() = desk.config.groups.filter { it.kind != Group.Kind.Open && !it.empty }.map { Named(it.id, it.name) }

    fun week(group: String?): Week {
        val now = desk.now()
        val config = desk.config
        val days = desk.rules.days(config)
        val usage = usage(desk.history(), desk.stops(), days, now) { group == null || config.covers(group, it) }
        val from = usage.busiest
        val apps = usage.apps.groupBy { alike(it.app) }.map { (app, uses) -> AppUse(app, uses.sumOf { it.time }, uses.mapNotNull { it.usual }.takeIf { it.isNotEmpty() }?.sum()) }
        val perDay = usage.days.map { it.parts.sum() }
        return Week(
            if (desk.home?.others?.isNotEmpty() == true) "Today, on all devices" else "Today", usage.total / HOUR, usage.total % HOUR / MINUTE,
            when {
                usage.total < MINUTE -> "Nothing yet"
                from != null -> "Mostly between ${clockTime(from, desk.zone)} and ${clockTime(from + 2 * Usage.PART, desk.zone)}"
                usage.total < 10 * MINUTE -> "Hardly anything yet"
                else -> "Spread through the day"
            },
            usage.stops.let { if (it == 0) null else "You ran into a limit ${if (it == 1) "once" else "$it times"}" },
            usage.days.map { day -> WeekRow(weekday(day.day).take(1), day.parts.map { if (it < MINUTE) 0 else if (it < 15 * MINUTE) 1 else if (it < 45 * MINUTE) 2 else 3 }) },
            List(4) { ((config.dayStartHour + it * 3 * (Usage.PART / HOUR).toInt()) % 24).toString().padStart(2, '0') },
            apps.sortedByDescending { it.time }.map { Used(it.app, name(it.app), compared(it), spoken(it.time)) }, spoken(perDay.sum()), perDay.map { it / MINUTE },
        )
    }

    private fun compared(use: AppUse): String {
        val usual = use.usual ?: return ""
        return if (abs(use.time - usual) < maxOf(5 * MINUTE, usual / 5)) "usual" else if (use.time < usual) "less" else "more"
    }

    private fun spoken(time: Long): String {
        val hours = time / HOUR
        val minutes = time % HOUR / MINUTE
        return listOfNotNull("$hours h".takeIf { hours > 0 }, "$minutes min".takeIf { minutes > 0 || hours == 0L }).joinToString(" ")
    }

    /** Changes and passes, by day, the latest first. */
    fun log(): List<LogDay> {
        val now = desk.now()
        val edits = desk.edits.map { edit ->
            val time = edit.time("start")
            val after = configFrom(Json.body(edit.text("after")))
            val closed = (edit["closed"] as? String)?.let { app ->
                val ago = (time - (edit.timeOrNull("closed_at") ?: time)) / MINUTE
                "${if (ago == 0L) "Right" else minutes(ago)} after ${name(app)} closed"
            }
            val start = if (edit.timeOrNull("waits") != 1L) null else if (desk.rules.days(after).next(time) > now) "The looser part starts at 04:00" else "The looser part started at 04:00"
            time to Entry(clockTime(time, desk.zone), differences(configFrom(Json.body(edit.text("before"))), after, ::name), listOfNotNull(closed, start).joinToString(". "))
        }.filter { it.second.lines.isNotEmpty() }
        val passes = desk.history().passes.map { it.start to Entry(clockTime(it.start, desk.zone), listOf("Used a pass"), "") }
        return (edits + passes).sortedByDescending { it.first }.groupBy({ fullDate(it.first, desk.zone) }, { it.second }).map { LogDay(it.key, it.value) }
    }

    fun devices(): List<DeviceLine> {
        val home = desk.home ?: return emptyList()
        val now = desk.now()
        return home.devices.sortedBy { it.id != home.device }.map { device ->
            val ago = (now - device.seen) / MINUTE
            val leaving = device.id in home.leaving
            DeviceLine(device.id, device.name, device.kind == "mac", when {
                leaving -> if (device.id == home.device) "Stops sharing at 04:00" else "Goes at 04:00"
                device.id == home.device -> "This Mac"
                ago < 3 -> "Up to date"
                ago < 60 -> "Last seen ${minutes(ago)} ago"
                ago < DAY / MINUTE -> "Last seen at ${clockTime(device.seen, desk.zone)}"
                else -> "Last seen on ${fullDate(device.seen, desk.zone)}"
            }, leaving)
        }
    }

    /** How long something still lasts, like 04:41. */
    fun countdownTo(until: Long): String = countdown(until - desk.now())

    /** What this Mac misses because its version is too old for the server, in a few words. Null when it is not. */
    fun tooOld(): String? = desk.home?.run { old?.let { Server.missingShort(others.map { it.kind }, since(it, desk.now(), desk.zone)) } }

    fun draft(group: String?, newId: String) = Draft(desk, this, group ?: newId)

    /** Which dots are lit for [text], row by row, and null where there is none. */
    fun dots(text: String): List<DotFont.Dot> = DotFont.dots(text)
    fun dotsWide(text: String): Int = DotFont.width(text)
}
