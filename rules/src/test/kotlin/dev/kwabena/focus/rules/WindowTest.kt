package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowTest {
    private val video = Group("video", "Video", setOf("tube", "site:tube.com"))
    private val both = config.limited(video, visit = null, window = 15.min() to 60.min(), day = null)

    private fun video(now: Long, vararg uses: Use) = rules.group("video", both, History(uses.toList()), now)

    @Test fun `opens with all of it`() {
        assertEquals(15.min(), video(at(10, 0)).left)
    }

    @Test fun `closes until an hour after the first use`() {
        val status = video(at(10, 40), use("tube", at(10, 0), 10), use("tube", at(10, 30), 5))
        assertEquals(Reason.Window(at(11, 0)), status.closed)
        assertEquals("video", status.by)
        assertEquals(15.min(), video(at(11, 0), use("tube", at(10, 0), 10), use("tube", at(10, 30), 5)).left)
    }

    @Test fun `a pause does not give anything back`() {
        assertEquals(5.min(), video(at(10, 40), use("tube", at(10, 0), 10)).left)
    }

    @Test fun `the site counts with the app`() {
        assertEquals(3.min(), video(at(10, 20), use("tube", at(10, 0), 5), use("site:tube.com", at(10, 10), 7)).left)
    }

    @Test fun `the time left runs on into the next window`() {
        // Six minutes until a new window, with ten left in this one.
        assertEquals(21.min(), video(at(10, 54), use("tube", at(10, 0), 5)).left)
    }

    @Test fun `use across the end of a window is split between the two`() {
        assertEquals(10.min(), video(at(11, 5), use("tube", at(10, 0), 1), use("tube", at(10, 55), 10)).left)
    }

    @Test fun `the next window starts with the next use`() {
        val uses = arrayOf(use("tube", at(10, 0), 15), use("tube", at(11, 30), 15))
        assertEquals(Reason.Window(at(12, 30)), video(at(11, 45), *uses).closed)
    }

    @Test fun `groups do not touch each other`() {
        val history = History(listOf(use(LOOPS, at(10, 0), 5)), listOf(gateDone))
        assertEquals(15.min(), rules.group("video", both, history, at(10, 5)).left)
        assertEquals(Reason.Break(at(10, 10)), rules.app(LOOPS, both, history, at(10, 5))!!.closed)
    }

    @Test fun `an app in two groups is closed by either`() {
        val all = both.limited(Group("all", "Everything", setOf(LOOPS, "tube")), null, null, 20.min())
        val history = History(listOf(use("tube", at(9, 0), 14), use("tube", at(10, 0), 6)), listOf(gateDone))
        val loops = rules.app(LOOPS, all, history, at(10, 6))!!
        assertEquals(Reason.Day(at(4, 0, day = 23)), loops.closed)
        assertEquals("all", loops.by)
        assertNull(rules.group(Config.SOCIAL, all, history, at(10, 6)).closed)
    }

    @Test fun `only the chosen groups wait for the morning or for focus`() {
        val history = History(sessions = listOf(Session("a", null, listOf(Session.Run(at(9, 0))))))
        assertEquals(Reason.Gate(5.min()), rules.app(LOOPS, both, history, at(9, 5))!!.closed)
        assertNull(rules.app("tube", both, history, at(9, 5))!!.closed)
        val chosen = both.copy(focusCloses = both.focusCloses + "video")
        assertEquals(Reason.Focus, rules.app("tube", chosen, history, at(9, 5))!!.closed)
    }

    @Test fun `a new group starts now and removing one waits`() {
        val now = at(10, 0)
        val later = at(4, 0, day = 23)
        val added = listOf(Dated(0, config)).change(both, now, later)
        assertEquals(both, added.at(now))
        val removed = added.change(both.without("video"), now + 1, later)
        assertEquals(both, removed.at(now + 1))
        assertEquals(config, removed.at(later))
    }

    @Test fun `swapping one kind of limit for another keeps both until tomorrow`() {
        val now = at(10, 0)
        val swapped = config.limited(config.groups[0], null, 20.min() to 60.min(), 45.min())
        val today = listOf(Dated(0, config)).change(swapped, now, at(4, 0, day = 23)).at(now)
        assertEquals(5.min(), today.visit(Config.SOCIAL)!!.allow)
        assertEquals(20.min(), today.window(Config.SOCIAL)!!.allow)
    }

    @Test fun `adding a limit is only stricter`() {
        val now = at(10, 0)
        val more = config.limited(config.groups[0], 5.min() to 5.min(), 20.min() to 60.min(), 45.min())
        val changed = listOf(Dated(0, config)).change(more, now, at(4, 0, day = 23))
        assertEquals(more, changed.at(now))
        assertEquals(1, changed.count { it.from >= now })
    }

    @Test fun `setting the same limits again changes nothing`() {
        assertEquals(config, config.limited(config.groups[0], 5.min() to 5.min(), null, 45.min()))
        assertEquals(config, both.without("video"))
        assertEquals(both, both.without(Config.SOCIAL).with(Config.SOCIAL, both))
    }

    @Test fun `a longer window is stricter`() {
        val now = at(10, 0)
        val longer = config.limited(video, null, 15.min() to 90.min(), null)
        assertEquals(longer, listOf(Dated(0, both)).change(longer, now, at(4, 0, day = 23)).at(now))
    }
}
