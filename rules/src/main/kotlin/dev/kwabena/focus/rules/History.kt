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

/** What happened. Time left is always worked out from this and never stored. */
data class History(
    val uses: List<Use> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val passes: List<Pass> = emptyList(),
) {
    val session get() = sessions.lastOrNull { it.open }
}
