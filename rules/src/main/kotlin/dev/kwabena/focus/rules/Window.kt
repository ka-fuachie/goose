package dev.kwabena.focus.rules

/** Where a limit with a window stands. [left] is how long it can stay open from now on. */
data class Window(val left: Long, val closedUntil: Long?)

/**
 * A window starts with the first use and lasts [length], however much is used in it. The next use after it starts another.
 * Passes count like any other use.
 */
fun window(use: List<Span>, allow: Long, length: Long, now: Long): Window {
    var end = Long.MIN_VALUE
    var used = 0L
    for (span in use.merged().within(Long.MIN_VALUE, now)) {
        var from = span.start
        while (from < span.end) {
            if (from >= end) {
                end = from + length
                used = 0
            }
            val to = minOf(span.end, end)
            used += to - from
            from = to
        }
    }
    if (now >= end) return Window(allow, null)
    val left = allow - used
    if (left <= 0) return Window(0, end)
    // The next window can begin before this one runs out.
    return Window(if (now + left < end) left else end - now + allow, null)
}
