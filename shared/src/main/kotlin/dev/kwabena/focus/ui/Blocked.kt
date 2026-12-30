package dev.kwabena.focus.ui

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Zone

const val ANYTHING = "Ten minutes of anything"

/** Everything the block screen shows. */
data class Blocked(
    val app: String,
    val group: String,
    /** The apps closed along with it. */
    val apps: List<String>,
    val reason: Reason?,
    val now: Long,
    /** 10:41, when the reason has an end. Or "morning". */
    val opensAt: String?,
    val dayAllow: Long?,
    val dayLeft: Long?,
    val visit: Long?,
    /** How much each window allows, and how long it is. */
    val window: Pair<Long, Long>? = null,
    /** Focus time so far, while it is running, and what it is for. */
    val focused: Long?,
    val focusTask: Task?,
    /** There is a timer, but it is paused. */
    val paused: Boolean = false,
    val focusLength: Long,
    /** Focus the gate asks for. */
    val gateFocus: Long,
    val tasks: List<Task>,
    val passesLeft: Int,
)

/** What to do is for tomorrow, so there is nothing to start. */
val Blocked.forTomorrow: Boolean get() = reason is Reason.Night && focused == null && !paused

/** The quiet first line and the loud second one. */
fun Blocked.headline(name: String): Pair<String, String> = when (reason) {
    null -> if (visit == null) "$name is" to "open" else "$name is open" to "for ${minutes(minutesUp(visit))}"
    is Reason.Day -> "$name is closed" to "until tomorrow"
    is Reason.Night -> "$name is done" to "for today"
    Reason.Focus -> "$name is closed" to "until you stop"
    is Reason.Gate -> "$name opens after" to minutes(minutesUp(reason.left)) + if (reason.left < gateFocus) " more" else ""
    else -> "$name is closed" to "until $opensAt"
}

/** Why, with the parts that matter between stars. */
fun Blocked.explain(): String {
    val left = minutesUp(dayLeft ?: 0)
    val had = minutesUp(dayAllow ?: 0) - left
    val today = if (dayAllow == null) "" else "There ${if (left == 1L) "is" else "are"} *$left left* today"
    return when (reason) {
        is Reason.Day -> "You have had your *${minutes(had)}* of $group today."
        is Reason.Night -> "$group stays closed until morning."
        Reason.Focus -> "$group opens again when you stop or pause."
        is Reason.Shut -> "You closed ${if (group.isEmpty()) "it" else "*$group*"} yourself.\nIt can't be ended early."
        is Reason.Gate ->
            if (focused != null) "The timer is running. Go back to it and these open by themselves."
            else if (paused) "Pick up where you left off and these open by themselves."
            else "Anything on your list counts. You only have to start."
        is Reason.Window -> {
            val (allow, length) = window ?: return ""
            val every = if (length == HOUR) "for this hour" else "for these ${minutes(length / MINUTE)}"
            "You have had your *${minutes(minutesUp(allow))}* of $group $every." + if (today.isEmpty()) "" else "\n$today."
        }
        else -> when {
            dayAllow == null -> if (visit == null) "" else "$group opens for *${minutes(minutesUp(visit))}* at a time, with a break after."
            visit == null || reason == null -> "You have had *${minutes(had)}* of $group today.\n$today."
            else -> "You have had *${minutes(had)}* of $group today.\n" +
                "There ${if (left == 1L) "is" else "are"} *$left left*, in ${minutesUp(visit)} minute visits."
        }
    }
}

/** What there is to say about [app], which is closed or was. */
fun blocked(app: String, rules: Rules, config: Config, history: History, tasks: List<Task>, zone: Zone, now: Long): Blocked {
    val status = rules.app(app, config, history, now)
    val groups = config.groupsWith(app)
    val group = config.groups.firstOrNull { it.id == status?.by } ?: config.groups.firstOrNull { it.id in groups && status?.closed !is Reason.Shut }
    // An app can be in two groups. The day's total is that of the one it is about.
    val own = group?.let { rules.group(it.id, config, history, now) }
    val session = history.session
    return Blocked(
        app = app,
        group = group?.name.orEmpty(),
        apps = listOf(app) + (if (group?.kind == Group.Kind.Picked) config.apps(group.id) else emptySet()).filter { it != app && config.opener(it) == null }.sorted(),
        reason = status?.closed,
        now = now,
        opensAt = status?.closed?.let { reason -> reason.until?.let { if (reason is Reason.Shut) untilWhen(it, now, rules.days(config), zone) else clockTime(it, zone) } },
        dayAllow = own?.dayAllow,
        dayLeft = own?.dayLeft,
        // The evening is hours away most of the time, and nothing to say about an app that has no other limit.
        visit = if (status?.closed == null) status?.left?.takeIf { status.passUntil != null || it <= HOUR || config.limits.any { limit -> limit.closes in groups } } else group?.let { config.visit(it.id)?.allow },
        window = group?.let { config.window(it.id) }?.let { it.allow to (it.back as Back.Window).length },
        focused = session?.takeIf { it.running }?.done(now),
        paused = session != null && !session.running,
        focusTask = tasks.firstOrNull { it.id == session?.task },
        focusLength = config.focusLength,
        gateFocus = config.gate.focus,
        tasks = tasks.filter { it.doneAt == null },
        passesLeft = rules.passesLeft(config, history, now),
    )
}
