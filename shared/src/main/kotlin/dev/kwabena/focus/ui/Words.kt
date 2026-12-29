package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.DAY
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Zone

private val WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun two(number: Long) = number.toString().padStart(2, '0')

/** 10:41 */
fun clockTime(time: Long, zone: Zone): String = (time + zone.ahead(time)).mod(DAY).let { two(it / HOUR) + ":" + two(it % HOUR / MINUTE) }

/** The same for time since midnight, which can be the one before. */
fun clockOf(sinceMidnight: Long): String = clockTime(sinceMidnight, Zone { 0 })

/** Tuesday 22 December */
fun fullDate(time: Long, zone: Zone): String {
    val day = (time + zone.ahead(time)).floorDiv(DAY)
    val (month, date) = monthAndDate(day)
    return "${weekday(day)} $date ${MONTHS[month - 1]}"
}

/** 10:41, or the day when that was not today or last night. */
fun since(time: Long, now: Long, zone: Zone): String = if (now - time < 20 * HOUR) clockTime(time, zone) else fullDate(time, zone)

/** The name of a day that is counted from 1 January 1970. */
fun weekday(day: Long): String = WEEK[(day + 3).mod(7)]

/** From Howard Hinnant's days_from_civil, turned round: https://howardhinnant.github.io/date_algorithms.html */
private fun monthAndDate(day: Long): Pair<Int, Int> {
    val since = (day + 719_468).mod(146_097L)
    val year = (since - since / 1_460 + since / 36_524 - since / 146_096) / 365
    val inYear = since - (365 * year + year / 4 - year / 100)
    val month = (5 * inYear + 2) / 153
    return (if (month < 10) month + 3 else month - 9).toInt() to (inYear - (153 * month + 2) / 5 + 1).toInt()
}

/** Whole minutes, rounded up, so time left never says 0 while there is some. */
fun minutesUp(time: Long): Long = (time + MINUTE - 1) / MINUTE

/** 03:48 */
fun countdown(time: Long): String {
    val seconds = maxOf(0, time + SECOND - 1) / SECOND
    return two(seconds / 60) + ":" + two(seconds % 60)
}

/** 23:08, for time that has gone by. */
fun countUp(time: Long): String = countdown((time / SECOND) * SECOND)

/** Social, Video and News */
fun List<String>.together(): String = if (size < 2) joinToString() else dropLast(1).joinToString() + " and " + last()

fun minutes(count: Long): String = if (count == 1L) "1 minute" else "$count minutes"
