package dev.kwabena.focus.rules

/** Why something is closed. */
sealed interface Reason {
    /** When it ends by itself, if it does. */
    val until: Long?

    data class Day(override val until: Long) : Reason
    data class Gate(val left: Long) : Reason { override val until = null }
    /** Closed for the evening, until the next day starts. */
    data class Night(override val until: Long) : Reason
    data object Focus : Reason { override val until = null }
    data class Break(override val until: Long) : Reason
    data class Window(override val until: Long) : Reason
    /** Somebody closed it for a while. */
    data class Shut(override val until: Long) : Reason
}

/** Where a group stands right now. */
data class Status(
    /** Why it is closed, or null when it is open. When several apply, this is the one that lasts longest. */
    val closed: Reason?,
    /** How long it can stay open if it is used from now on. Null when nothing limits it. */
    val left: Long?,
    /** When the running pass ends. */
    val passUntil: Long?,
    /** Left for today, and the most there can be. Null without a daily limit. */
    val dayLeft: Long?,
    val dayAllow: Long?,
    /** When to look again, assuming nothing else happens. */
    val next: Long,
    /** The group whose rule closed it. */
    val by: String? = null,
)

/**
 * Decides what is open. The same answer always follows from the same settings, history and time.
 *
 * [settings] are those of before too, for groups that somebody closed: they stay closed with all that was in them then.
 */
class Rules(private val zone: Zone, private val settings: List<Dated> = emptyList()) {
    fun days(config: Config) = Days(zone, config.dayStartHour)

    /** Null when no rule covers [app]. */
    fun app(app: String, config: Config, history: History, now: Long): Status? {
        val groups = config.groupsWith(app)
        val covered = config.limits.any { it.closes in groups } ||
            (config.gate.on && config.gate.closes.any { it in groups }) ||
            (config.night?.on == true && config.night.closes.any { it in groups }) ||
            config.focusCloses.any { it in groups }
        val shut = history.shut(now).filter { shuts(it, app, config) }
        return if (covered || shut.isNotEmpty()) look(groups, shut, config, history, now) else null
    }

    /**
     * Whether [app] is closed with [shut]. What was in the group when it was closed stays in it, whatever is changed since, or
     * changing it would open it early. Only an app nobody had sorted can still be left out, because that is asked about.
     */
    private fun shuts(shut: Shut, app: String, config: Config): Boolean {
        if (config.covers(shut.group, app)) return true
        val then = if (settings.isEmpty()) return false else settings.at(shut.start)
        return then.covers(shut.group, app) && !then.unsorted(app)
    }

    fun group(group: String, config: Config, history: History, now: Long): Status =
        look(setOf(group), history.shut(now).filter { it.group == group }, config, history, now)

    private fun look(groups: Set<String>, shut: List<Shut>, config: Config, history: History, now: Long): Status {
        val days = days(config)
        val today = days.start(now)
        val tomorrow = days.next(now)
        val passes = history.passes.filter { it.start <= now }.map { Span(it.start, it.end) }
        val pass = passes.filter { it.end > now }.maxByOrNull { it.end }

        val reasons = mutableListOf<Pair<Reason, String>>()
        val lefts = mutableListOf<Long>()
        var dayLeft: Long? = null
        var dayAllow: Long? = null

        for (limit in config.limits.filter { it.closes in groups }) {
            val counts = HashMap<String, Boolean>()
            val use = history.uses.filter { counts.getOrPut(it.app) { config.covers(limit.counts, it.app) } }.map { it.span }.within(Long.MIN_VALUE, now)
            fun close(reason: Reason) { reasons += reason to limit.closes }
            when (val back = limit.back) {
                is Back.Break -> {
                    val visit = visit(use, passes, limit.allow, back.away, now)
                    if (visit.closedUntil != null) close(Reason.Break(visit.closedUntil))
                    else lefts += limit.allow - visit.used
                }
                is Back.Window -> {
                    val window = window(use, limit.allow, back.length, now)
                    if (window.closedUntil != null) close(Reason.Window(window.closedUntil)) else lefts += window.left
                }
                Back.Morning -> {
                    val left = maxOf(0, limit.allow - use.merged().within(today, now).total())
                    if (left == 0L) close(Reason.Day(tomorrow)) else lefts += left
                    if (dayLeft == null || left < dayLeft) {
                        dayLeft = left
                        dayAllow = limit.allow
                    }
                }
            }
        }

        val gateLeft = gateLeft(config, history, now)
        val gated = config.gate.closes.firstOrNull { it in groups }
        if (gated != null && gateLeft > 0) reasons += Reason.Gate(gateLeft) to gated
        val focused = config.focusCloses.firstOrNull { it in groups }
        if (focused != null && history.session?.running == true) reasons += Reason.Focus to focused

        val evening = config.night?.takeIf { it.on }?.closes?.firstOrNull { it in groups }
        // Worked out from the clock where the phone is now, so it moves along on a journey.
        val falls = if (evening == null) null else days.timeOf(days.dayOf(now), config.night!!.from)
        if (falls != null) if (now >= falls) reasons += Reason.Night(tomorrow) to evening!! else lefts += falls - now

        // Closing something counts at once, also during a pass. One that is used after that opens it.
        val held = shut.filter { one -> passes.none { it.end > now && it.start >= one.start } }.maxByOrNull { it.end }
        if (pass != null) {
            if (held != null) return Status(Reason.Shut(held.end), 0, null, dayLeft, dayAllow, minOf(tomorrow, held.end), held.group)
            return Status(null, pass.end - now, pass.end, dayLeft, dayAllow, pass.end)
        }

        val first = reasons.minWithOrNull(compareBy({ rank(it.first) }, { -(it.first.until ?: 0) }))
        // One that somebody closed has an end of its own. It is what to say unless something else lasts longer for sure.
        val latest = held?.takeIf { shut -> reasons.none { (reason, _) -> ends(reason, now) > shut.end } }
        val closed = if (latest != null) Reason.Shut(latest.end) else first?.first
        val left = if (closed == null) lefts.minOrNull() else 0
        val next = listOfNotNull(tomorrow, falls?.takeIf { it > now }, closed?.until, left?.takeIf { it > 0 }?.let { now + it }).min()
        return Status(closed, left, null, dayLeft, dayAllow, next, latest?.group ?: first?.second)
    }

    /** Longest lasting first. */
    private fun rank(reason: Reason) = when (reason) {
        is Reason.Night -> -1
        is Reason.Day -> 0
        is Reason.Gate -> 1
        Reason.Focus -> 2
        is Reason.Break, is Reason.Window, is Reason.Shut -> 3
    }

    /** The earliest it can be over. Focus can be stopped any moment, and the gate opens after as much focus as is left. */
    private fun ends(reason: Reason, now: Long): Long = reason.until ?: if (reason is Reason.Gate) now + reason.left else now

    /** Focus still to do before the gate opens, or 0. */
    fun gateLeft(config: Config, history: History, now: Long): Long {
        if (!config.gate.on) return 0
        val from = days(config).start(now) - config.gate.early
        val done = history.sessions.flatMap { it.spans(now) }.merged().within(from, now).total()
        return maxOf(0, config.gate.focus - done)
    }

    /**
     * The break there is, on whatever device it was started. It stays when its time is over, until somebody starts focus or ends it,
     * or the next day starts.
     */
    fun rest(config: Config, history: History, now: Long): Rest? = history.rests.lastOrNull()?.takeIf { rest ->
        rest.open && history.session == null && history.sessions.none { it.start > rest.start } && (rest.end > now || rest.start >= days(config).start(now))
    }

    /** Whether something is closed for the evening, so that focus does not open it. */
    fun winding(config: Config, history: History, now: Long): Boolean =
        config.night?.closes.orEmpty().any { group(it, config, history, now).closed is Reason.Night }

    fun passesLeft(config: Config, history: History, now: Long): Int {
        val week = days(config).weekStart(now)
        return maxOf(0, config.passes.perWeek - history.passes.count { it.start in week..now })
    }
}
