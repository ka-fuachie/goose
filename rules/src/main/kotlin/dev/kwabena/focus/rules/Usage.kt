package dev.kwabena.focus.rules

import java.time.LocalDate

/** Something was closed when it was opened, or while it was in use. */
data class Stop(val app: String, val time: Long)

data class AppUse(
    val app: String,
    val time: Long,
    /** What it usually is by this time of day. Null until there are a few days to go by. */
    val usual: Long?,
)

/** One day in [Usage.PARTS] equal parts, each the time used in it. */
data class DayUse(val date: LocalDate, val parts: List<Long>)

/** What the last week adds up to. */
data class Usage(
    /** Today, with apps side by side counted once. */
    val total: Long,
    /** Today, most used first. */
    val apps: List<AppUse>,
    /** Seven days, today last. */
    val days: List<DayUse>,
    /** When the busiest two parts of today start. Null when there is too little to say. */
    val busiest: Long?,
    /** How often something was closed today. */
    val stops: Int,
) {
    companion object {
        /** Two hours each. */
        const val PARTS = 12
        const val PART = 24 * HOUR / PARTS
    }
}

/** Leaves out the apps that [counts] says no to. */
fun usage(history: History, stops: List<Stop>, days: Days, now: Long, counts: (String) -> Boolean = { true }): Usage {
    val counted = HashMap<String, Boolean>()
    fun counts(app: String) = counted.getOrPut(app) { counts.invoke(app) }
    val uses = history.uses.filter { counts(it.app) }
    val today = days.dateOf(now)
    val start = days.startOf(today)
    val spans = uses.map { it.span }.merged()

    val week = (6L downTo 0L).map { back ->
        val date = today.minusDays(back)
        val from = days.startOf(date)
        DayUse(date, List(Usage.PARTS) { part ->
            spans.within(from + part * Usage.PART, minOf(now, from + (part + 1) * Usage.PART)).total()
        })
    }

    // Days before the app was there say nothing about what is usual.
    val first = history.uses.minOfOrNull { it.span.start }
    val before = (1L..7L).map { days.startOf(today.minusDays(it)) }.filter { first != null && it >= first }
    val byApp = uses.groupBy({ it.app }, { it.span }).mapValues { it.value.merged() }
    val list = byApp.mapNotNull { (app, use) ->
        val time = use.within(start, now).total()
        if (time < MINUTE) return@mapNotNull null
        val usual = if (before.size < 3) null else before.sumOf { use.within(it, it + (now - start)).total() } / before.size
        AppUse(app, time, usual)
    }.sortedByDescending { it.time }

    val total = spans.within(start, now).total()
    val busiest = week.last().parts.windowed(2) { it.sum() }.withIndex().maxByOrNull { it.value }
    return Usage(
        total, list, week,
        busiest?.takeIf { total >= 10 * MINUTE && it.value * 2 > total }?.let { start + it.index * Usage.PART },
        stops.count { it.time in start..now && counts(it.app) },
    )
}
