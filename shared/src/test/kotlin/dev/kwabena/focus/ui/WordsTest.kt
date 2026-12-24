package dev.kwabena.focus.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
    @Test fun `times and dates are the ones Java says`() {
        val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
        val date = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
        for (id in listOf("UTC", "Africa/Accra", "Asia/Kolkata", "America/Los_Angeles", "Pacific/Auckland")) {
            val zone = ZoneId.of(id)
            for (time in 1_577_836_800_000 until 1_900_000_000_000 step 50_000_017) {
                val local = Instant.ofEpochMilli(time).atZone(zone)
                assertEquals(clock.format(local), clockTime(time, zone))
                assertEquals(date.format(local), fullDate(time, zone))
            }
        }
    }

    @Test fun `countdowns`() {
        assertEquals("03:48", countdown(227_001))
        assertEquals("104:08", countUp(6_248_999))
    }
}
