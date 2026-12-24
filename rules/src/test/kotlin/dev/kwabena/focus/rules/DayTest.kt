package dev.kwabena.focus.rules

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayTest {
    /** [count] full visits, ten minutes apart. */
    private fun visits(count: Int, from: Long = at(9, 0)) = (0 until count).map { use(LOOPS, from + (it * 10).min(), 5) }

    @Test fun `forty five minutes closes it until tomorrow`() {
        val status = social(at(10, 25), History(visits(9), listOf(gateDone)))
        assertEquals(Reason.Day(at(4, 0, day = 23)), status.closed)
        assertEquals(0L, status.dayLeft)
    }

    @Test fun `the last visit is shorter when less is left`() {
        val uses = visits(8) + use(LOOPS, at(10, 20), 2)
        assertEquals(3.min(), social(at(11, 0), History(uses, listOf(gateDone))).left)
    }

    @Test fun `tomorrow is closed until its gate is done`() {
        val history = History(visits(9), listOf(gateDone))
        assertEquals(Reason.Gate(10.min()), social(at(4, 0, day = 23), history).closed)
        val next = history.copy(sessions = history.sessions + focus(at(7, 0, day = 23), 10))
        assertEquals(5.min(), social(at(7, 10, day = 23), next).left)
        assertEquals(45.min(), social(at(7, 10, day = 23), next).dayLeft)
    }

    @Test fun `late night use belongs to the day before`() {
        val history = History(listOf(use(LOOPS, at(1, 0, day = 23), 5)), listOf(gateDone))
        assertEquals(40.min(), social(at(2, 0, day = 23), history).dayLeft)
    }

    @Test fun `days start at four in local time`() {
        val days = Days(ZoneId.of("Africa/Accra"), 4)
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), days.dayOf(at(3, 59)))
        assertEquals(LocalDate.of(2026, 12, 22).toEpochDay(), days.dayOf(at(4, 0)))
        assertEquals(at(4, 0, day = 21), days.weekStart(at(10, 0)))
        assertEquals(at(4, 0, day = 14), days.weekStart(at(3, 0, day = 21)))
    }

    @Test fun `without limits it stays open`() {
        val open = config.copy(limits = emptyList(), gate = config.gate.copy(on = false))
        val status = social(at(10, 0), History(visits(9)), open)
        assertNull(status.closed)
        assertNull(status.left)
    }
}
