package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.DAY
import dev.kwabena.focus.rules.Days
import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Zone

/** How long a group can be closed for. The last one is until the next day starts. */
val CLOSE_FOR = listOf("30 min", "1 hour", "2 hours", "Until morning")
private val LENGTHS = listOf(30 * MINUTE, HOUR, 2 * HOUR)

/** When the one of [CLOSE_FOR] with this number is over. Never more than 24 hours, which is what other devices take. */
fun closeUntil(choice: Int, now: Long, days: Days): Long = LENGTHS.getOrNull(choice)?.let { now + it } ?: minOf(days.next(now), now + DAY)

/** A group that can be closed for a while. */
data class Closable(val id: String, val name: String, val apps: List<String>, /** "3 apps" */ val about: String)

/** Every group but those that never close. [alike] is what an app of another device is called here. */
fun closables(rules: Rules, config: Config, history: History, zone: Zone, now: Long, alike: (String) -> String = { it }): List<Closable> =
    config.groups.filter { it.kind != Kind.Open && !it.empty }.map { group ->
        val apps = config.apps(group.id).map(alike).distinct()
        val count = if (apps.size == 1) "1 app" else "${apps.size} apps"
        val shut = history.shut(now).filter { it.group == group.id }.maxOfOrNull { it.end }
        Closable(
            group.id, group.name, config.shown(group.id).map(alike).distinct(),
            when {
                shut != null -> "You closed it until ${untilWhen(shut, now, rules.days(config), zone)}"
                group.kind == Kind.Picked -> count
                apps.isEmpty() -> "Everything but essentials"
                else -> "Everything but $count"
            },
        )
    }

/** "Close Social for 30 min" */
fun closeWords(names: List<String>, choice: Int): String {
    val what = if (names.size > 2) "${names.size} groups" else names.together()
    val length = CLOSE_FOR[choice]
    return if (names.isEmpty()) "Pick what to close" else "Close $what ${if (choice < LENGTHS.size) "for $length" else length.replaceFirstChar { it.lowercase() }}"
}

/** What to know before it closes. */
fun closeWarning(passesLeft: Int): String = "You can't end this early. " + if (passesLeft > 0) "Passes still work." else "No passes left this week."

/** 11:37, or morning when that is when the next day starts. */
fun untilWhen(until: Long, now: Long, days: Days, zone: Zone): String = if (until == days.next(now)) "morning" else clockTime(until, zone)

/** What is left of it, for as long as that is worth counting down. */
fun Reason.counting(now: Long): Long? = when (this) {
    is Reason.Break, is Reason.Window -> until!! - now
    // Only as long as there are two digits for the minutes.
    is Reason.Shut -> (until - now).takeIf { it < 100 * MINUTE }
    else -> null
}
