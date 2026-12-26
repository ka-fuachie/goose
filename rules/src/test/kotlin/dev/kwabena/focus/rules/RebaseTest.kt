package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings that were changed on two devices at once. */
class RebaseTest {
    private val video = Group("video", "Video", setOf("tube"))
    private val days = rules.days(config)
    private val base = config.copy(groups = config.groups + video).limited(video, null, 15.min() to 60.min(), null)
    private fun Config.pick(group: String, vararg apps: String) = change(group) { it.copy(apps = apps.toSet()) }

    @Test fun `only one of them changed something`() {
        val changed = base.pick("video", "tube", "stream").copy(focusLength = 25.min())
        assertEquals(changed, rebase(base, changed, base))
        assertEquals(changed, rebase(base, base, changed))
        assertEquals(base, rebase(base, base, base))
    }

    @Test fun `both changes are kept`() {
        val mine = base.pick(Config.SOCIAL, LOOPS, CHIRP, "pics").limited(base.find("video")!!, null, 10.min() to 60.min(), null)
        val theirs = base.pick(Config.SOCIAL, LOOPS, "mac:chess").copy(gate = base.gate.copy(focus = 20.min()))
        val both = rebase(base, mine, theirs)
        assertEquals(setOf(LOOPS, "pics", "mac:chess"), both.apps(Config.SOCIAL))
        assertEquals(10.min(), both.window("video")!!.allow)
        assertEquals(20.min(), both.gate.focus)
    }

    @Test fun `for the same thing this device counts`() {
        val mine = base.copy(focusLength = 15.min())
        val theirs = base.copy(focusLength = 25.min())
        assertEquals(15.min(), rebase(base, mine, theirs).focusLength)
    }

    @Test fun `a deleted group stays deleted, unless the other one changed it`() {
        val without = base.without("video")
        assertNull(rebase(base, without, base).find("video"))
        assertNull(rebase(base, base, without).find("video"))
        assertTrue(rebase(base, base, without).limits.none { it.closes == "video" })
        val changed = base.pick("video", "tube", "stream")
        assertEquals(setOf("tube", "stream"), rebase(base, changed, without).apps("video"))
    }

    @Test fun `new groups of both are there, and Essentials made twice is one`() {
        val essentials = Group(Config.ESSENTIALS, "Essentials", emptySet(), kind = Kind.Open)
        val mine = base.copy(groups = base.groups + essentials.copy(apps = setOf("phone")))
        val theirs = base.copy(groups = base.groups + essentials.copy(apps = setOf("mac:finder")) + Group("new", "New", setOf("a")))
        val both = rebase(base, mine, theirs)
        assertEquals(setOf("phone", "mac:finder"), both.apps(Config.ESSENTIALS))
        assertEquals(setOf("a"), both.apps("new"))
        assertEquals(4, both.groups.size)
    }

    @Test fun `another kind of group is taken whole`() {
        val mine = base.change("video") { it.copy(kind = Kind.Everything, apps = setOf("work")) }
        val both = rebase(base, mine, base.pick("video", "tube", "stream"))
        assertEquals(setOf("work"), both.find("video")!!.apps)
        assertEquals(Kind.Everything, both.find("video")!!.kind)
    }

    @Test fun `what is looser in both together still waits`() {
        val now = at(10, 0)
        val later = at(4, 0, day = 23)
        // The phone gives more time while the Mac adds an app.
        val mine = base.limited(base.find("video")!!, null, 30.min() to 60.min(), null)
        val theirs = listOf(Dated(at(9, 0), base)).change(base.pick("video", "tube", "mac:stream"), now, later)
        val both = theirs.change(rebase(base, mine, theirs.wanted()), now, later)
        assertEquals(15.min(), both.at(now).window("video")!!.allow)
        assertEquals(setOf("tube", "mac:stream"), both.at(now).apps("video"))
        assertEquals(30.min(), both.at(later).window("video")!!.allow)
        assertEquals(setOf("tube", "mac:stream"), both.at(later).apps("video"))
    }

    @Test fun `only recent settings are sent`() {
        val old = Dated(at(9, 0, day = 1), config)
        val before = Dated(at(9, 0, day = 15), base)
        val today = Dated(at(9, 0), config)
        assertEquals(listOf(before, today), listOf(today, old, before).recent(at(10, 0), days))
        assertEquals(listOf(today), listOf(old, before, today).recent(at(10, 0, day = 28), days))
        assertEquals(listOf(old), listOf(old).recent(at(10, 0), days))
    }

    @Test fun `many changes in a day do not make it longer`() {
        val now = at(20, 0)
        fun allow(minutes: Int) = base.limited(base.find("video")!!, null, minutes.min() to 60.min(), null)
        val changes = (0 until 100).fold(listOf(Dated(at(9, 0, day = 20), base))) { all, n -> all.change(allow(20 - n % 9), at(8, 0) + n * MINUTE, at(4, 0, day = 23)) }
        val sent = changes.recent(now, days)
        assertTrue("${sent.size}", sent.size <= 4)
        // The rules look at how the day began, at now and at what is to come, and see the same.
        for (time in listOf(days.start(now), now, days.next(now))) assertEquals(changes.at(time), sent.at(time))
        // It stays the same when nothing was changed, also on the next day.
        assertEquals(sent, sent.recent(now, days))
        val later = at(10, 0, day = 23)
        assertEquals(changes.recent(later, days), sent.recent(later, days))
    }
}
