package dev.kwabena.focus.ui

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Zone

const val BREAK_OVER = "Break is over"

/** Everything the screen of a break shows. */
data class Resting(
    val left: Long,
    val length: Long,
    /** What focus is about when it starts again. */
    val task: Task?,
    /** 11:04 */
    val endsAt: String,
    /** The groups that focus closes and that are open now, by name, and their apps. */
    val open: List<String>,
    val apps: List<String>,
) {
    val over: Boolean get() = left <= 0
    /** How much of it is gone, from 0 to 1. */
    val part: Float get() = if (length <= 0) 1f else (1 - left.toFloat() / length).coerceIn(0f, 1f)
    val clock: String get() = countdown(left)
    val title: String get() = if (over) BREAK_OVER else "Take a break"
    val next: String get() = "Next is ${task?.title ?: ANYTHING.replaceFirstChar { it.lowercase() }}"
    val lasts: String get() = minutes(length / MINUTE)
    val ends: String get() = if (over) "ended at $endsAt" else "ends at $endsAt"
    /** "Social and Video are open", or nothing when none of them is. */
    val opens: String get() = if (open.isEmpty()) "" else "${open.together()} ${if (open.size == 1) "is" else "are"} open"
}

/** What to go on with: what focus was about last, unless that is done. */
fun nextTask(history: History, tasks: List<Task>): Task? = tasks.filter { it.doneAt == null }.let { left -> left.firstOrNull { it.id == history.sessions.lastOrNull()?.task } ?: left.firstOrNull() }

/** The break there is, or null. [alike] is what an app of another device is called here. */
fun resting(rules: Rules, config: Config, history: History, tasks: List<Task>, zone: Zone, now: Long, alike: (String) -> String = { it }): Resting? {
    val rest = rules.rest(config, history, now) ?: return null
    val open = config.groups.filter { it.id in config.focusCloses && it.kind != Group.Kind.Open && !it.empty && rules.group(it.id, config, history, now).closed == null }
    val apps = open.flatMap { config.shown(it.id) }.distinct().filter { config.opener(it) == null }
    return Resting(
        rest.left(now), rest.length, nextTask(history, tasks), clockTime(rest.end, zone),
        open.map { it.name }, if (EVERYTHING in apps) listOf(EVERYTHING) else apps.map(alike).distinct().sorted(),
    )
}
