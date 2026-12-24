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
)

/** Where every group stands. */
fun standings(rules: Rules, config: Config, history: History, zone: Zone, now: Long): List<Standing> {
    return config.groups.map { group ->
        val status = rules.group(group.id, config, history, now)
        val reason = status.closed
        // What is left today says most. Without a daily total, it is what is left before the next break.
        val allow = (config.window(group.id) ?: config.visit(group.id))?.allow
        Standing(
            id = group.id,
            name = group.name,
            apps = config.shown(group.id),
            closed = reason != null,
            line = when (reason) {
                null -> if (status.passUntil != null) "open on a pass until ${clockTime(status.passUntil!!, zone)}" else "open"
                is Reason.Break -> "opens at ${clockTime(reason.until, zone)}"
                is Reason.Window -> "opens at ${clockTime(reason.until, zone)}"
                is Reason.Day -> "opens tomorrow"
                is Reason.Gate -> "opens after ${minutes(minutesUp(reason.left))}"
                Reason.Focus -> "closed until you stop"
            },
            countdown = reason?.takeIf { it is Reason.Break || it is Reason.Window }?.until?.let { countdown(it - now) },
            limits = config.describe(group.id),
            // Closed for another reason, there is nothing to say about what is left before the next break.
            left = status.dayLeft ?: allow?.takeIf { reason == null }?.let { minOf(it, status.left ?: it) },
            leftOf = if (status.dayLeft != null) "left today" else "left for now",
            quiet = !config.closes(group.id),
        )
    }
}
