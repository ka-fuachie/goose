package dev.kwabena.focus.desk

import dev.kwabena.focus.ui.CLOSE_FOR
import dev.kwabena.focus.ui.Closable
import dev.kwabena.focus.ui.closeUntil
import dev.kwabena.focus.ui.closeWarning
import dev.kwabena.focus.ui.closeWords

/** Closes groups for a while, once somebody chose which and for how long. */
class Closing(private val desk: Desk, private val face: Face) {
    /** With only one there is nothing to choose. */
    private var picked = face.closables().map { it.id }.takeIf { it.size == 1 }.orEmpty().toSet()
    /** The number of one of [lengths]. */
    var length = 0

    val groups: List<Closable> get() = face.closables()
    val lengths: List<String> get() = CLOSE_FOR
    /** One can be gone by now. */
    private val chosen: List<Closable> get() = groups.filter { it.id in picked }
    val ready: Boolean get() = chosen.isNotEmpty()
    /** "Close Social for 30 min" */
    val words: String get() = closeWords(chosen.map { it.name }, length)
    val warning: String get() = closeWarning(desk.passesLeft)

    fun picks(group: String): Boolean = group in picked
    fun toggle(group: String) { picked = if (group in picked) picked - group else picked + group }

    fun close() = desk.shut(chosen.map { it.id }, closeUntil(length, desk.now(), desk.rules.days(desk.config)))
}
