package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind

/** What somebody can say about an app that is only in a group because that has everything. */
enum class Answer { Count, Leave, Essential }

/** Every app that somebody said something about: it was picked somewhere, or it was answered for. */
fun Config.known(): Set<String> = groups.flatMapTo(sorted.toMutableSet()) { it.apps }

/** Groups with everything in them that close at some point. Without one there is nothing to sort. */
fun Config.catchers(): List<Group> = groups.filter { it.kind == Kind.Everything && closes(it.id) }

/** The apps among [apps] that would close although nobody thought of them. Never a website. */
fun Config.unsorted(apps: Collection<String>): Set<String> =
    if (catchers().isEmpty()) emptySet() else known().let { known -> apps.filterTo(mutableSetOf()) { it !in known && !it.startsWith("site:") } }

fun Config.unsorted(app: String): Boolean = unsorted(listOf(app)).isNotEmpty()

/** What was asked for, with [answer] given for all of [apps]. */
fun Config.answer(apps: Set<String>, answer: Answer): Config = when (answer) {
    Answer.Count -> copy(sorted = sorted + apps)
    Answer.Leave -> copy(groups = groups.map { if (it.kind == Kind.Everything) it.copy(apps = it.apps + apps) else it })
    Answer.Essential -> change(Config.ESSENTIALS) { it.copy(apps = it.apps + apps) }
}

/** Takes the answer for [apps] back. They had none before, so nothing else can have them. */
fun Config.unanswer(apps: Set<String>): Config =
    copy(groups = groups.map { if (it.kind == Kind.Picked) it else it.copy(apps = it.apps - apps) }, sorted = sorted - apps)
