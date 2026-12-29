package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group.Kind

/** Stands for every app there is. */
const val EVERYTHING = "*"

fun whole(time: Long) = minutesUp(time).coerceAtLeast(1)

fun every(length: Long) = when {
    length == 60L -> "hour"
    length % 60 == 0L -> "${length / 60} hours"
    else -> "$length min"
}

/** Each kind of limit in words, or null. */
fun Config.limitWords(group: String): List<String?> = listOf(
    visit(group)?.let { "${whole(it.allow)} min on, ${whole((it.back as Back.Break).away)} off" },
    window(group)?.let { "${whole(it.allow)} min every ${every(whole((it.back as Back.Window).length))}" },
    day(group)?.let { "${whole(it.allow)} min a day" },
)

/** 5 min on, 5 off, 45 a day */
fun Config.describe(group: String): String {
    val parts = limitWords(group).dropLast(1).filterNotNull()
    val day = day(group)?.let { whole(it.allow) }
    return when {
        day != null -> (parts + if (parts.isEmpty()) "$day min a day" else "$day a day").joinToString()
        parts.isNotEmpty() -> parts.joinToString()
        find(group)?.kind == Kind.Open -> "Never closed"
        group in focusCloses -> "Closed while you focus"
        gate.on && group in gate.closes -> "Closed until your morning focus"
        night?.on == true && group in night!!.closes -> "Closed from ${clockOf(night!!.from)}"
        else -> groups.filter { group in it.groups }.map { it.name }.let { if (it.isEmpty()) "No limits" else "Part of ${it.together()}" }
    }
}

/** Whether [group] will be something else once [later] starts. */
fun Config.differs(later: Config, group: String): Boolean {
    fun Config.about() = listOf(find(group)?.kind, apps(group), limits.filter { it.closes == group }.toSet(), group in focusCloses, gate.on && group in gate.closes, night?.takeIf { it.on && group in it.closes }?.from)
    return about() != later.about()
}

/** What to show for a group: its apps, or one sign for all of them. */
fun Config.shown(group: String): List<String> = if (find(group)?.kind == Kind.Everything) listOf(EVERYTHING) else apps(group).sorted()
