package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightTest {
    private val half = 22 * HOUR + 30 * MINUTE
    private val plain = config.copy(limits = emptyList(), focusCloses = emptySet(), gate = config.gate.copy(on = false))
    private val evening = plain.copy(night = Night(true, setOf(Config.SOCIAL), half))
    private val morning = at(4, 0, day = 23)

    private fun closed(now: Long, config: Config = evening, history: History = History(), app: String = LOOPS) = rules.app(app, config, history, now)?.closed

    @Test fun `it closes at its time and stays closed over midnight until the day starts`() {
        assertNull(closed(at(22, 29, 59)))
        assertEquals(Reason.Night(morning), closed(at(22, 30)))
        assertEquals(Reason.Night(morning), closed(at(23, 59)))
        assertEquals(Reason.Night(morning), closed(at(0, 0, day = 23)))
        assertEquals(Reason.Night(morning), closed(at(3, 59, 59, day = 23)))
        assertNull(closed(morning))
        // The night before is over in the morning too.
        assertNull(closed(at(9, 0)))
        assertNull(rules.app(MAPS, evening, History(), at(23, 0)))
    }

    @Test fun `it can start after midnight`() {
        val late = evening.copy(night = evening.night!!.copy(from = 24 * HOUR + 45 * MINUTE))
        assertNull(closed(at(23, 0), late))
        assertNull(closed(at(0, 44, day = 23), late))
        assertEquals(Reason.Night(morning), closed(at(0, 45, day = 23), late))
        assertEquals(Reason.Night(at(4, 0)), closed(at(1, 0), late))
    }

    @Test fun `off and never set are the same`() {
        assertNull(closed(at(23, 0), evening.copy(night = evening.night!!.copy(on = false))))
        assertNull(closed(at(23, 0), plain))
        assertFalse(plain.evening.on)
        assertEquals(half, plain.evening.from)
    }

    @Test fun `it says how long there still is, for the notice a minute before`() {
        val status = rules.app(LOOPS, evening, History(), at(22, 0))!!
        assertEquals(30.min(), status.left)
        assertEquals(at(22, 30), status.next)
        assertNull(status.closed)
        // Beside a limit it is whatever comes first.
        val both = config.copy(gate = config.gate.copy(on = false), night = evening.night)
        assertEquals(5.min(), social(at(22, 0), History(), both).left)
        assertEquals(2.min(), social(at(22, 28), History(), both).left)
        // Closed for a break over the start of it, it is looked at again then.
        val used = History(listOf(use(LOOPS, at(22, 22), 5)))
        assertEquals(Reason.Break(at(22, 32)), social(at(22, 28), used, both).closed)
        assertEquals(at(22, 30), social(at(22, 28), used, both).next)
        assertEquals(Reason.Night(morning), social(at(22, 30), used, both).closed)
    }

    @Test fun `the gate takes over in the morning when it is on`() {
        val gated = evening.copy(gate = config.gate)
        val done = History(sessions = listOf(gateDone))
        assertEquals(Reason.Night(morning), closed(at(3, 59, 59, day = 23), gated, done))
        assertEquals(Reason.Gate(10.min()), closed(morning, gated, done))
        // Also in the evening of a day without any focus.
        assertEquals(Reason.Gate(10.min()), closed(at(22, 0), gated))
        assertEquals(Reason.Night(morning), closed(at(22, 30), gated))
    }

    @Test fun `focus opens nothing and does not end it`() {
        val session = Session("s", null, listOf(Session.Run(at(23, 0))))
        val focused = evening.copy(focusCloses = setOf(Config.SOCIAL))
        assertEquals(Reason.Night(morning), closed(at(23, 30), focused, History(sessions = listOf(session))))
        assertEquals(Reason.Night(morning), closed(at(23, 30), focused, History(sessions = listOf(focus(at(23, 0), 20)))))
    }

    @Test fun `a pass opens it for as long as it lasts`() {
        val passed = History(passes = listOf(Pass(at(23, 0), at(23, 5))))
        assertNull(closed(at(23, 4), history = passed))
        assertEquals(Reason.Night(morning), closed(at(23, 5), history = passed))
    }

    @Test fun `essentials stay open, and everything closes with a group that has it`() {
        val all = plain.copy(groups = plain.groups + Group("all", "All", emptySet(), kind = Kind.Everything) + Group(Config.ESSENTIALS, "Essentials", setOf("phone"), kind = Kind.Open), night = Night(true, setOf("all"), half))
        assertEquals(Reason.Night(morning), closed(at(23, 0), all, app = MAPS))
        assertNull(closed(at(23, 0), all, app = "phone"))
        assertTrue(all.unsorted(MAPS))
    }

    @Test fun `it goes by the time where the phone is`() {
        val now = at(23, 0)
        assertEquals(Reason.Night(morning), closed(now))
        val west = Rules(ZoneOffset.ofHours(-5))
        assertNull(west.app(LOOPS, evening, History(), now)!!.closed)
        assertEquals(4 * HOUR + 30 * MINUTE, west.app(LOOPS, evening, History(), now)!!.left)
        assertEquals(Reason.Night(at(4, 0, day = 23) + 5 * HOUR), west.app(LOOPS, evening, History(), at(3, 30, day = 23))!!.closed)
        val east = Rules(ZoneOffset.ofHours(5))
        // 04:00 there, so its day has started.
        assertNull(east.app(LOOPS, evening, History(), at(23, 0))!!.closed)
    }

    private val wide = evening.copy(groups = evening.groups + Group("video", "Video", setOf(MAPS)))
    private fun edit(from: Config, to: Config, now: Long = at(21, 0)) = listOf(Dated(at(4, 0), from)).change(to, now, morning, Slack(from))

    @Test fun `earlier, on and one group more count at once`() {
        val earlier = wide.copy(night = wide.night!!.copy(from = 20 * HOUR + 45 * MINUTE))
        val more = wide.copy(night = wide.night.copy(closes = setOf(Config.SOCIAL, "video")))
        for ((from, to) in listOf(wide to earlier, wide to more, wide.copy(night = null) to wide, wide.copy(night = wide.night.copy(on = false)) to wide)) {
            val after = edit(from, to)
            assertEquals(to, after.at(at(21, 0)))
            assertEquals(1, after.count { it.from >= at(21, 0) })
        }
        // It closes on the spot when its time has been.
        assertEquals(Reason.Night(morning), closed(at(21, 0), edit(wide, earlier).at(at(21, 0))))
    }

    @Test fun `later, off and one group fewer wait for the morning`() {
        val both = wide.copy(night = wide.night!!.copy(closes = setOf(Config.SOCIAL, "video")))
        val later = both.copy(night = both.night!!.copy(from = 23 * HOUR))
        val off = both.copy(night = both.night.copy(on = false))
        val fewer = both.copy(night = both.night.copy(closes = setOf("video")))
        for (to in listOf(later, off, fewer)) {
            val after = edit(both, to, now = at(23, 0))
            assertEquals(both, after.at(at(23, 30)))
            assertEquals(both, after.at(at(3, 59, day = 23)))
            assertEquals(to, after.at(morning))
        }
        // Some of each.
        val mixed = edit(both, both.copy(night = Night(true, setOf(Config.SOCIAL), 21 * HOUR)))
        assertEquals(Night(true, setOf(Config.SOCIAL, "video"), 21 * HOUR), mixed.at(at(21, 0)).night)
    }

    @Test fun `a group that goes takes its evening with it`() {
        assertEquals(emptySet<String>(), evening.without(Config.SOCIAL).night!!.closes)
        assertEquals(evening.night, evening.without(Config.SOCIAL).with(Config.SOCIAL, evening).night)
    }

    @Test fun `changes on two devices are put together`() {
        val here = wide.copy(night = wide.night!!.copy(from = 21 * HOUR))
        val there = wide.copy(night = wide.night.copy(closes = setOf(Config.SOCIAL, "video")))
        assertEquals(Night(true, setOf(Config.SOCIAL, "video"), 21 * HOUR), rebase(wide, here, there).night)
        assertEquals(wide.night, rebase(wide.copy(night = null), wide, wide.copy(night = null, focusLength = MINUTE)).night)
    }

    @Test fun `an app from before it cannot turn it off`() {
        val off = evening.copy(night = evening.night!!.copy(on = false))
        val mine = listOf(Dated(at(4, 0), evening), Dated(morning, off))
        val old = plain.copy(focusLength = 25.min())
        val kept = listOf(Dated(at(4, 0), old), Dated(at(20, 0), old), Dated(morning, old)).keepNight(mine)
        assertEquals(listOf(true, true, false), kept.map { it.config.night!!.on })
        assertEquals(25.min(), kept.wanted().focusLength)
        // One that knows it says so itself.
        assertEquals(listOf(Dated(at(20, 0), off)), listOf(Dated(at(20, 0), off)).keepNight(mine))
        assertNull(listOf(Dated(at(20, 0), old)).keepNight(listOf(Dated(at(4, 0), plain))).wanted().night)
    }
}
