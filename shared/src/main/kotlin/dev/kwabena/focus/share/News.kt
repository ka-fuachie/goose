package dev.kwabena.focus.share

import dev.kwabena.focus.desk.Json
import dev.kwabena.focus.ui.together

/** A version that is newer than this one. [line] says in a few words what [news] is about. */
data class Newer(val version: String, val news: List<String>, val line: String)

/** What a release says about itself, in the goose.json that `scripts/release.sh newest` makes. */
object News {
    /** The newest release always has everything, also when it was only for one device. */
    const val PLACE = "https://github.com/ka-fuachie/goose/releases/latest/download"
    const val FILE = "$PLACE/goose.json"

    /** How long to wait before looking again. */
    const val OFTEN = 60 * 60_000L

    /** What there is for a [device], "phone" or "mac", that has the version [mine]. Null when that is the newest, or not a release. */
    fun newer(text: String, device: String, mine: String): Newer? {
        val now = numbers(mine.substringBefore('-')) ?: return null
        val versions = try { (Json.body(text)[device] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>() } catch (_: IllegalArgumentException) { return null }
        val later = versions.mapNotNull { version -> (version["version"] as? String)?.let { name -> numbers(name)?.let { Triple(it, name, version) } } }
            .filter { order.compare(it.first, now) > 0 }.sortedWith { a, b -> order.compare(b.first, a.first) }
        if (later.isEmpty()) return null
        val all = later.flatMap { (_, _, version) -> (version["news"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>() }.filter { it["text"] is String }
        // What is new before what is mended.
        val (fixes, additions) = all.partition { it["fix"] == true }
        return Newer(later.first().second, (additions + fixes).map { it["text"] as String }, line(additions.size, fixes.size))
    }

    private fun line(additions: Int, fixes: Int): String = listOfNotNull(
        additions.takeIf { it > 0 }?.let { "${count(it)} new thing${if (it == 1) "" else "s"}" },
        fixes.takeIf { it > 0 }?.let { "${count(it)} fix${if (it == 1) "" else "es"}" },
    ).together().ifEmpty { "small changes" }.replaceFirstChar { it.uppercase() }

    private fun count(number: Int) = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten").getOrNull(number - 1) ?: "$number"

    /** Null for what is not a release, like dev.300 or 0.0.0. */
    private fun numbers(version: String): List<Int>? =
        version.split('.').map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 && it.any { part -> part > 0 } }

    private val order = Comparator<List<Int>> { a, b -> a.zip(b).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: 0 }
}
