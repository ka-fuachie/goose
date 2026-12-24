package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.SECOND
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val date = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

fun clockTime(time: Long, zone: ZoneId): String = clock.format(Instant.ofEpochMilli(time).atZone(zone))
fun fullDate(time: Long, zone: ZoneId): String = date.format(Instant.ofEpochMilli(time).atZone(zone))

/** Whole minutes, rounded up, so time left never says 0 while there is some. */
fun minutesUp(time: Long): Long = (time + MINUTE - 1) / MINUTE

/** 03:48 */
fun countdown(time: Long): String {
    val seconds = maxOf(0, time + SECOND - 1) / SECOND
    return "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
}

/** 23:08, for time that has gone by. */
fun countUp(time: Long): String = countdown((time / SECOND) * SECOND)

/** Social, Video and News */
fun List<String>.together(): String = if (size < 2) joinToString() else dropLast(1).joinToString() + " and " + last()

fun minutes(count: Long): String = if (count == 1L) "1 minute" else "$count minutes"
