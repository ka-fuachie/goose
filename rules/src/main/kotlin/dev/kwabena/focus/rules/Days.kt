package dev.kwabena.focus.rules

/** Where it is what time. Each system has its own way to know. */
fun interface Zone {
    /** How far local time is ahead of UTC at [time], in milliseconds. */
    fun ahead(time: Long): Long
}

const val DAY = 24 * HOUR

/** Days that start at [startHour], so a late night belongs to the day before. A day is counted from 1 January 1970. */
class Days(private val zone: Zone, private val startHour: Int) {
    fun dayOf(time: Long): Long = (time + zone.ahead(time) - startHour * HOUR).floorDiv(DAY)

    fun startOf(day: Long): Long = timeOf(day, startHour * HOUR)

    /** When it is [clock] after midnight on [day], which can be more than a day later. */
    fun timeOf(day: Long, clock: Long): Long {
        val local = day * DAY + clock
        val before = zone.ahead(local - DAY)
        val after = zone.ahead(local + DAY)
        return when {
            // Also when the clock goes back and shows this time twice: the first one counts.
            zone.ahead(local - before) == before -> local - before
            zone.ahead(local - after) == after -> local - after
            // The clock skips this time, so it starts as much later.
            else -> local - before
        }
    }

    fun start(now: Long): Long = startOf(dayOf(now))
    fun next(now: Long): Long = startOf(dayOf(now) + 1)

    /** The start of Monday. */
    fun weekStart(now: Long): Long = dayOf(now).let { startOf(it - (it + 3).mod(7)) }
}
