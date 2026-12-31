package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A break after focus. */
class RestTest {
    private val rest = Rest(at(10, 25), at(10, 30))
    private val done = focus(at(10, 0), 25)
    private fun history(vararg rests: Rest, sessions: List<Session> = listOf(gateDone, done)) = History(sessions = sessions, rests = rests.toList())
    private fun there(now: Long, history: History = history(rest)) = rules.rest(config, history, now)

    @Test fun `it stays when its time is over, until somebody ends it`() {
        assertEquals(3.min(), there(at(10, 27))!!.left(at(10, 27)))
        assertEquals(0L, there(at(12, 0))!!.left(at(12, 0)))
        // During it, and after it.
        for (now in listOf(at(10, 28), at(12, 0))) {
            val ended = rest.ended(now)
            assertFalse(ended.open)
            assertTrue(ended.end < rest.end)
            assertNull(there(now, history(ended)))
            assertEquals(ended, ended.ended(now + 1.min()))
        }
        assertEquals(at(10, 28), rest.ended(at(10, 28)).end)
    }

    @Test fun `focus ends it, on a device that does not know breaks too`() {
        val again = Session("again", null, listOf(Session.Run(at(10, 27))))
        assertNull(there(at(10, 28), history(rest, sessions = listOf(done, again))))
        assertNull(there(at(10, 29), history(rest, sessions = listOf(done, again.copy(end = at(10, 28))))))
    }

    @Test fun `the last one counts`() {
        val later = Rest(at(11, 0), at(11, 5))
        assertEquals(later, there(at(11, 1), history(rest, later)))
        assertNull(there(at(11, 2), history(rest, later.ended(at(11, 1)))))
    }

    @Test fun `the next day starts without it, but it is not cut off`() {
        assertEquals(rest, there(at(3, 59, day = 23)))
        assertNull(there(at(4, 0, day = 23)))
        val late = Rest(at(3, 58, day = 23), at(4, 3, day = 23))
        assertEquals(late, there(at(4, 2, day = 23), history(late)))
        assertNull(there(at(4, 3, day = 23), history(late)))
    }

    @Test fun `it opens what focus closed, and nothing else`() {
        assertNull(social(at(10, 26), history(rest)).closed)
        val used = history(rest).copy(uses = listOf(use(LOOPS, at(10, 26), 5)))
        assertEquals(Reason.Break(at(10, 36)), social(at(10, 32), used).closed)
        assertTrue(social(at(10, 26), history(rest, sessions = listOf(focus(at(10, 20), 5)))).closed is Reason.Gate)
        assertEquals(social(at(10, 26), history()), social(at(10, 26), history(rest)))
    }

    @Test fun `the lengths of focus and a break change at once`() {
        val wanted = config.copy(focusLength = 25.min()).rests(10.min())
        val list = listOf(Dated(0, config)).change(wanted, at(10, 0), at(4, 0, day = 23))
        assertEquals(wanted, list.at(at(10, 0)))
        assertEquals(wanted, list.last().config)
        assertTrue(wanted.closesLike(config))
        assertFalse(wanted.copy(focusCloses = emptySet()).closesLike(config))
        // Five minutes is what it is without saying so.
        assertEquals(config, config.rests(5.min()))
        assertEquals(5.min(), wanted.rests(5.min()).restLength)
    }

    @Test fun `an app from before it does not change its length back`() {
        val ten = config.rests(10.min())
        val old = config.copy(focusLength = 25.min())
        val kept = listOf(Dated(at(9, 0), old)).keepNew(listOf(Dated(at(4, 0), ten)))
        assertEquals(old.copy(rest = 10.min()), kept.single().config)
        assertEquals(10.min(), rebase(ten, ten, old).restLength)
        assertEquals(15.min(), rebase(ten, ten.rests(15.min()), ten).restLength)
        assertEquals(15.min(), rebase(ten, ten, ten.rests(15.min())).restLength)
    }
}
