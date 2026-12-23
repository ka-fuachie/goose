package dev.kwabena.focus.rules

/** Where a limit with a break stands. */
data class Visit(val used: Long, val closedUntil: Long?)

/**
 * Walks through [use] in order. Use during a break is ignored, so trying a closed app never makes the break longer.
 * [passes] are left out of the count, and a break follows each one.
 */
fun visit(use: List<Span>, passes: List<Span>, allow: Long, away: Long, now: Long): Visit {
    var used = 0L
    var last = Long.MIN_VALUE
    var closedUntil = Long.MIN_VALUE

    fun close(at: Long) {
        closedUntil = maxOf(closedUntil, at + away)
        used = 0
        last = at
    }

    val ended = passes.filter { it.end <= now }.sortedBy { it.end }.toMutableList()
    for (span in use.merged().without(passes).within(Long.MIN_VALUE, now)) {
        while (ended.isNotEmpty() && ended.first().end <= span.start) close(ended.removeAt(0).end)

        var from = maxOf(span.start, closedUntil)
        while (from < span.end) {
            if (last != Long.MIN_VALUE && from - last >= away) used = 0
            val full = from + (allow - used)
            if (full > span.end) {
                used += span.end - from
                last = span.end
                break
            }
            close(full)
            from = closedUntil
        }
    }
    ended.forEach { close(it.end) }

    return when {
        closedUntil > now -> Visit(0, closedUntil)
        last != Long.MIN_VALUE && now - last >= away -> Visit(0, null)
        else -> Visit(used, null)
    }
}
