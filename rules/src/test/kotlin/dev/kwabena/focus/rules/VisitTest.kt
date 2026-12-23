package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisitTest {
    private fun after(vararg uses: Use, now: Long) = social(now, History(uses.toList(), listOf(gateDone)))

    @Test fun `a fresh visit has five minutes`() {
        val status = after(now = at(10, 0))
        assertNull(status.closed)
        assertEquals(5.min(), status.left)
    }

    @Test fun `another app in the group shares the visit`() {
        val uses = arrayOf(use(LOOPS, at(10, 0), 3), use(CHIRP, at(10, 3), 1))
        assertEquals(1.min(), after(*uses, now = at(10, 4)).left)
    }

    @Test fun `five minutes closes it for five minutes`() {
        val uses = arrayOf(use(LOOPS, at(10, 0), 3), use(CHIRP, at(10, 3), 2))
        assertEquals(Reason.Break(at(10, 10)), after(*uses, now = at(10, 5)).closed)
        assertEquals(Reason.Break(at(10, 10)), after(*uses, now = at(10, 9, 59)).closed)
        assertNull(after(*uses, now = at(10, 10)).closed)
        assertEquals(5.min(), after(*uses, now = at(10, 10)).left)
    }

    @Test fun `leaving early keeps the time used`() {
        assertEquals(2.min(), after(use(LOOPS, at(10, 0), 3), now = at(10, 7, 59)).left)
    }

    @Test fun `five minutes away starts over`() {
        assertEquals(5.min(), after(use(LOOPS, at(10, 0), 3), now = at(10, 8)).left)
    }

    @Test fun `short trips away add up to one visit`() {
        val uses = arrayOf(use(LOOPS, at(10, 0), 2), use(LOOPS, at(10, 6), 2), use(LOOPS, at(10, 12), 1))
        assertEquals(Reason.Break(at(10, 18)), after(*uses, now = at(10, 13)).closed)
    }

    @Test fun `trying a closed app does not move its opening time`() {
        val peeks = (6..9).map { Use(LOOPS, Span(at(10, it), at(10, it, 2))) }
        val uses = arrayOf(use(LOOPS, at(10, 0), 5), *peeks.toTypedArray())
        assertEquals(Reason.Break(at(10, 10)), after(*uses, now = at(10, 9, 30)).closed)
        assertEquals(5.min(), after(*uses, now = at(10, 10)).left)
    }

    @Test fun `two apps side by side count once`() {
        val uses = arrayOf(use(LOOPS, at(10, 0), 3), use(CHIRP, at(10, 0), 3))
        assertEquals(2.min(), after(*uses, now = at(10, 3)).left)
    }

    @Test fun `apps outside the group do not count`() {
        assertEquals(5.min(), after(use(MAPS, at(10, 0), 30), now = at(10, 30)).left)
        assertNull(rules.app(MAPS, config, History(), at(10, 0)))
    }

    @Test fun `use while nothing was blocking still closes it`() {
        // 0 to 5 used, 5 to 10 ignored, 10 to 15 used, so closed until 20.
        assertEquals(Reason.Break(at(10, 20)), after(use(LOOPS, at(10, 0), 17), now = at(10, 17)).closed)
    }

    @Test fun `use from the future is ignored`() {
        assertEquals(5.min(), after(use(LOOPS, at(12, 0), 5), now = at(10, 0)).left)
    }

    @Test fun `a visit can cross the start of the day`() {
        val open = config.copy(gate = config.gate.copy(on = false))
        val history = History(listOf(use(LOOPS, at(3, 57), 5)))
        assertEquals(Reason.Break(at(4, 7)), social(at(4, 2), history, open).closed)
        assertEquals(43.min(), social(at(4, 2), history, open).dayLeft)
    }
}
