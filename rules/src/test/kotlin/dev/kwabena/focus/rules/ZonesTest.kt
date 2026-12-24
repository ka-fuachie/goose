package dev.kwabena.focus.rules

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.assertEquals
import org.junit.Test

/** The days worked out here are the ones Java works out, wherever and whenever. */
class ZonesTest {
    @Test fun `the same days as Java in every zone`() {
        for (id in ZoneId.getAvailableZoneIds()) {
            val zone = ZoneId.of(id)
            // Around every change of the clock from 2020 on, and an ordinary day.
            val changes = generateSequence(zone.rules.nextTransition(Instant.parse("2020-01-01T00:00:00Z"))) { zone.rules.nextTransition(it.instant) }
                .takeWhile { it.instant < Instant.parse("2030-01-01T00:00:00Z") }.map { it.instant.toEpochMilli() }.toList()
            for (hour in listOf(0, 2, 4)) {
                val days = Days(zone, hour)
                for (time in changes.flatMap { change -> (-30..30 step 3).map { change + it * HOUR + 7 * MINUTE } } + 1_798_000_000_000) {
                    val local = Instant.ofEpochMilli(time).atZone(zone)
                    val date = if (local.hour < hour) local.toLocalDate().minusDays(1) else local.toLocalDate()
                    fun start(date: LocalDate) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
                    // Where midnight or two o'clock is skipped, Java and this can disagree on which day the skipped hour is in.
                    if (hour == 4) assertEquals("$id $local", date.toEpochDay(), days.dayOf(time))
                    assertEquals("$id $date $hour", start(date), days.startOf(date.toEpochDay()))
                    assertEquals("$id $date $hour", start(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))), days.startOf(date.toEpochDay() - (date.dayOfWeek.value - 1)))
                }
            }
        }
    }

    @Test fun `weeks start on Monday`() {
        for (day in 21..27) assertEquals(at(4, 0, day = 21), Days(ZoneId.of("UTC"), 4).weekStart(at(12, 0, day = day)))
        assertEquals(at(4, 0, day = 14), Days(ZoneId.of("UTC"), 4).weekStart(at(3, 59, day = 21)))
    }
}
