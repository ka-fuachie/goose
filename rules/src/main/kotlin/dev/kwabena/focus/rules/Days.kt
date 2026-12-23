package dev.kwabena.focus.rules

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Days that start at [startHour], so a late night belongs to the day before. */
class Days(private val zone: ZoneId, private val startHour: Int) {
    fun dateOf(time: Long): LocalDate {
        val local = Instant.ofEpochMilli(time).atZone(zone)
        return if (local.hour < startHour) local.toLocalDate().minusDays(1) else local.toLocalDate()
    }

    fun startOf(date: LocalDate): Long = date.atTime(startHour, 0).atZone(zone).toInstant().toEpochMilli()

    fun start(now: Long): Long = startOf(dateOf(now))
    fun next(now: Long): Long = startOf(dateOf(now).plusDays(1))

    fun weekStart(now: Long): Long =
        startOf(dateOf(now).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
}
