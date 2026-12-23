package dev.kwabena.focus.rules

const val SECOND = 1_000L
const val MINUTE = 60 * SECOND
const val HOUR = 60 * MINUTE

/** A stretch of time in epoch milliseconds. [end] is not part of it. */
data class Span(val start: Long, val end: Long) {
    val length get() = end - start
}

/** Sorted, with overlaps joined, so two apps side by side count once. */
fun List<Span>.merged(): List<Span> {
    val out = mutableListOf<Span>()
    for (span in filter { it.length > 0 }.sortedBy { it.start }) {
        val last = out.lastOrNull()
        if (last != null && span.start <= last.end) {
            out[out.lastIndex] = Span(last.start, maxOf(last.end, span.end))
        } else {
            out += span
        }
    }
    return out
}

fun List<Span>.within(from: Long, to: Long): List<Span> =
    map { Span(maxOf(it.start, from), minOf(it.end, to)) }.filter { it.length > 0 }

fun List<Span>.without(cuts: List<Span>): List<Span> =
    cuts.fold(this) { spans, cut ->
        spans.flatMap { listOf(Span(it.start, minOf(it.end, cut.start)), Span(maxOf(it.start, cut.end), it.end)) }
            .filter { it.length > 0 }
    }

fun List<Span>.total(): Long = sumOf { it.length }
