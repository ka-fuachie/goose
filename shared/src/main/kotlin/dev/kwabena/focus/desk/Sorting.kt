package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.ui.answered
import dev.kwabena.focus.ui.leftToSort

/** Goes through the apps nobody sorted yet, several at a time. */
class Sorting(private val desk: Desk, private val face: Face) {
    /** How long each app was used, as it was when this opened. So they stay where they are while somebody picks. */
    private val used = desk.history().uses.groupBy { face.alike(it.app) }.mapValues { (_, uses) -> uses.sumOf { it.span.length } }
    private var picked = emptySet<String>()
    /** Who the last answer was about. */
    private var last = emptySet<String>()

    /** "2 apps are left out", for as long as that can be undone. */
    var said: String? = null
        private set

    private fun picks(apps: List<String>) = apps.sortedByDescending { used[it] ?: 0 }.map { Pick(it, face.name(it), listOf(it), group = false, on = it in picked, always = false, both = false) }

    /** Those on this Mac, what was used most first. */
    val here: List<Pick> get() = picks(face.unsorted().first)
    /** What is only on other devices. */
    val there: List<Pick> get() = picks(face.unsorted().second)
    val thereTitle: String get() = onlyOn(there.map { it.key })

    val left: Int get() = here.size + there.size
    /** "20 apps left to sort" */
    val title: String get() = leftToSort(left).let { (first, second) -> "$first $second" }
    /** One can be gone by now, because it was answered for on another device. */
    private val chosen: List<String> get() = (here + there).filter { it.on }.map { it.key }
    /** Whether there is something to answer for. */
    val ready: Boolean get() = chosen.isNotEmpty()

    fun toggle(app: String) { picked = if (app in picked) picked - app else picked + app }

    /** Says the same about all that is picked, and about what it is on other devices. */
    fun answer(answer: Answer) {
        val apps = chosen
        if (apps.isEmpty()) return
        last = desk.answer(apps.flatMapTo(mutableSetOf(), face::same), answer)
        said = answered(apps.map(face::name), answer)
        picked = emptySet()
    }

    /** Takes back the last answer, and nothing else. */
    fun undo() {
        desk.undo(last)
        last = emptySet()
        said = null
    }
}
