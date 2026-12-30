package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Zone
import dev.kwabena.focus.rules.closes

/** Where a group stands, for the cards on Today and on Limits. */
data class Standing(
    val id: String,
    val name: String,
    val apps: List<String>,
    val closed: Boolean,
    /** "opens at 10:41" */
    val line: String,
    /** Time until it opens, while it is counting down. */
    val countdown: String?,
    /** "5 min on, 5 off, 45 a day" */
    val limits: String,
    /** Null when nothing runs out. */
    val left: Long?,
    /** "left today" */
    val leftOf: String,
    /** Nothing closes it, so it is only there for other groups or to stay open. */
    val quiet: Boolean = false,
    /** Something about it was changed and starts at 04:00. [apps] are what was picked, so they are the ones the picker shows. */
    val waits: Boolean = false,
) {
    /** What it is limited to, for a list of groups. */
    val about: String get() = if (waits) "$limits. Changes at 04:00" else limits
}

/** Where every group stands. [wanted] is what [config] will be from 04:00 on, and [alike] what an app of another device is called here. */
fun standings(rules: Rules, config: Config, history: History, zone: Zone, now: Long, wanted: Config = config, alike: (String) -> String = { it }): List<Standing> {
    return config.groups.map { group ->
        val status = rules.group(group.id, config, history, now)
        val reason = status.closed
        // What is left today says most. Without a daily total, it is what is left before the next break.
        val allow = (config.window(group.id) ?: config.visit(group.id))?.allow
        Standing(
            id = group.id,
            name = group.name,
            apps = (if (wanted.find(group.id) != null) wanted else config).shown(group.id).map(alike).distinct(),
            closed = reason != null,
            line = when (reason) {
                null -> if (status.passUntil != null) "open on a pass until ${clockTime(status.passUntil!!, zone)}" else "open"
                is Reason.Break -> "opens at ${clockTime(reason.until, zone)}"
                is Reason.Window -> "opens at ${clockTime(reason.until, zone)}"
                is Reason.Day -> "opens tomorrow"
                is Reason.Gate -> "opens after ${minutes(minutesUp(reason.left))}"
                is Reason.Night -> "closed until morning"
                Reason.Focus -> "closed until you stop"
                is Reason.Shut -> untilWhen(reason.until, now, rules.days(config), zone).let { if (it == "morning") "closed until morning" else "opens at $it" }
            },
            countdown = reason?.counting(now)?.let(::countdown),
            limits = config.describe(group.id),
            // Closed for another reason, there is nothing to say about what is left before the next break.
            left = status.dayLeft ?: allow?.takeIf { reason == null }?.let { minOf(it, status.left ?: it) },
            leftOf = if (status.dayLeft != null) "left today" else "left for now",
            quiet = !config.closes(group.id) && reason !is Reason.Shut,
            waits = config.differs(wanted, group.id),
        )
    }
}
