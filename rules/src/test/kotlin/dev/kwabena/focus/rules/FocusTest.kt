package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTest {
    private fun session(vararg runs: Session.Run) = Session("a", null, runs.toList())

    @Test fun `closed from the start of the day`() {
        assertEquals(Reason.Gate(10.min()), social(at(9, 0), History()).closed)
    }

    @Test fun `ten minutes opens the gate`() {
        val history = History(sessions = listOf(focus(at(9, 0), 10)))
        assertEquals(Reason.Gate(1.min()), social(at(9, 9), history).closed)
        assertNull(social(at(9, 10), history).closed)
    }

    @Test fun `several starts add up`() {
        val history = History(sessions = listOf(focus(at(9, 0), 4), focus(at(11, 0), 6)))
        assertEquals(Reason.Gate(6.min()), social(at(10, 0), history).closed)
        assertNull(social(at(11, 6), history).closed)
    }

    @Test fun `paused time does not count`() {
        val paused = session(Session.Run(at(9, 0), at(9, 4)))
        assertEquals(Reason.Gate(6.min()), social(at(9, 30), History(sessions = listOf(paused))).closed)
        val back = session(Session.Run(at(9, 0), at(9, 4)), Session.Run(at(9, 30)))
        assertEquals(6.min(), back.done(at(9, 32)))
    }

    @Test fun `focus from two counts for days that start early`() {
        assertNull(social(at(4, 0), History(sessions = listOf(focus(at(2, 30), 10)))).closed)
        assertEquals(Reason.Gate(10.min()), social(at(4, 0), History(sessions = listOf(focus(at(1, 30), 10)))).closed)
    }

    @Test fun `running focus closes it until you stop`() {
        val running = History(sessions = listOf(gateDone, session(Session.Run(at(10, 0)))))
        assertEquals(Reason.Focus, social(at(10, 30), running).closed)
        val paused = History(sessions = listOf(gateDone, session(Session.Run(at(10, 0), at(10, 5)))))
        assertNull(social(at(10, 30), paused).closed)
    }

    @Test fun `the reason that lasts longest wins`() {
        val focusing = session(Session.Run(at(10, 6)))
        val visit = use(LOOPS, at(10, 0), 5)
        val day = (0 until 9).map { use(LOOPS, at(5, 0) + (it * 10).min(), 5) }
        assertEquals(Reason.Focus, social(at(10, 7), History(listOf(visit), listOf(gateDone, focusing))).closed)
        assertEquals(Reason.Gate(9.min()), social(at(10, 7), History(listOf(visit), listOf(focusing))).closed)
        assertTrue(social(at(10, 7), History(day, listOf(focusing))).closed is Reason.Day)
    }

    @Test fun `stopping leaves a break that has not ended`() {
        val history = History(listOf(use(LOOPS, at(10, 0), 5)), listOf(gateDone, focus(at(10, 6), 1)))
        assertEquals(Reason.Break(at(10, 10)), social(at(10, 7), history).closed)
    }
}
