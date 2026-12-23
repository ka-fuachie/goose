package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PassTest {
    private val pass = Pass(at(10, 6), at(10, 11))

    @Test fun `a pass opens it whatever the reason`() {
        val day = (0 until 9).map { use(LOOPS, at(5, 0) + (it * 10).min(), 5) }
        for (history in listOf(
            History(passes = listOf(pass)),
            History(listOf(use(LOOPS, at(10, 0), 5)), listOf(gateDone), listOf(pass)),
            History(day, listOf(gateDone), listOf(pass)),
        )) {
            assertNull(social(at(10, 7), history).closed)
            assertEquals(4.min(), social(at(10, 7), history).left)
        }
    }

    @Test fun `a break follows the pass`() {
        val history = History(listOf(use(LOOPS, at(10, 6), 5)), listOf(gateDone), listOf(pass))
        assertEquals(Reason.Break(at(10, 16)), social(at(10, 11), history).closed)
        assertEquals(5.min(), social(at(10, 16), history).left)
    }

    @Test fun `time on a pass counts towards the day`() {
        val history = History(listOf(use(LOOPS, at(10, 6), 5)), listOf(gateDone), listOf(pass))
        assertEquals(40.min(), social(at(10, 11), history).dayLeft)
    }

    @Test fun `the gate is still there after a pass`() {
        assertEquals(Reason.Gate(10.min()), social(at(10, 20), History(passes = listOf(pass))).closed)
    }

    @Test fun `two a week and back on monday`() {
        fun left(now: Long, vararg starts: Long) =
            rules.passesLeft(config, History(passes = starts.map { Pass(it, it + 5.min()) }), now)
        assertEquals(2, left(at(10, 0)))
        assertEquals(0, left(at(10, 0), at(5, 0, day = 21), at(9, 0)))
        assertEquals(1, left(at(10, 0), at(3, 0, day = 21), at(9, 0)))
        assertEquals(2, left(at(4, 0, day = 28), at(9, 0), at(9, 30)))
    }
}
