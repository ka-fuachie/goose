package dev.kwabena.focus.rules

/** [app] was on screen during [span]. */
data class Use(val app: String, val span: Span)

/** One run of the focus timer, from Start to Stop. Pauses are the gaps between [runs]. */
data class Session(val id: String, val task: String?, val runs: List<Run>, val end: Long? = null) {
    data class Run(val start: Long, val end: Long? = null)

    val start get() = runs.first().start
    val open get() = end == null
    val running get() = open && runs.last().end == null

    fun spans(now: Long): List<Span> = runs.map { Span(it.start, it.end ?: now) }.filter { it.length > 0 }
    fun done(now: Long): Long = spans(now).total()
}

/** Opens everything from [start] to [end], which is earlier than planned if focus started. */
data class Pass(val start: Long, val end: Long)

/** Somebody closed [group] until [end], because they decided to. It is history and not a setting, so nothing takes it back. */
data class Shut(val group: String, val start: Long, val end: Long)

/**
 * A break after focus, of [length] from [start] on. [end] is when it is meant to be over, or when somebody ended it, which is always
 * earlier than that. Focus is not running during it, so it opens and closes nothing by itself.
 */
data class Rest(val start: Long, val end: Long, val length: Long = end - start) {
    /** Nobody ended it, so it is there until somebody does, also when its time is over. */
    val open get() = end >= start + length
    fun left(now: Long): Long = maxOf(0, end - now)
    /** How it is once somebody ends it at [now]. */
    fun ended(now: Long) = if (open) copy(end = maxOf(start, minOf(now, end - 1))) else this
}

/** What happened. Time left is always worked out from this and never stored. */
data class History(
    val uses: List<Use> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val passes: List<Pass> = emptyList(),
    val shuts: List<Shut> = emptyList(),
    val rests: List<Rest> = emptyList(),
) {
    val session get() = sessions.lastOrNull { it.open }

    /** What somebody closed and is not over yet. Also when it starts in a moment, because the clock of another device can be a little ahead. */
    fun shut(now: Long): List<Shut> = shuts.filter { now < it.end }
}
