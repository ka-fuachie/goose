package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Groups inside groups, everything, and what is never closed. */
class GroupsTest {
    private val now = at(10, 0)
    private val later = at(4, 0, day = 23)
    private val video = Group("video", "Video", setOf("tube"))
    private val essentials = Group(Config.ESSENTIALS, "Essentials", setOf("phone", MAPS), kind = Kind.Open)
    private val base = config.copy(groups = config.groups + video + essentials)
    private val both = base.limited(Group("both", "Distractions", emptySet(), setOf(Config.SOCIAL, "video")), null, null, 60.min())
    private val rest = base.limited(Group("rest", "The rest", setOf("work"), kind = Kind.Everything), null, null, 90.min())

    private fun List<Dated>.edit(wanted: Config, time: Long = now, slack: Slack = Slack()) = change(wanted, time, later, slack)
    private fun start(config: Config) = listOf(Dated(at(4, 0), config))
    private fun Config.pick(group: String, vararg apps: String) = change(group) { it.copy(apps = apps.toSet()) }

    @Test fun `a group without limits closes nothing`() {
        assertNull(rules.app("tube", base, History(), now))
        assertTrue(base.covers("video", "tube"))
    }

    @Test fun `a group counts what the groups inside it hold`() {
        val history = History(listOf(use("tube", at(8, 20), 35), use(LOOPS, at(9, 0), 25)), listOf(gateDone))
        assertEquals(Reason.Day(later), rules.app("tube", both, history, now)!!.closed)
        assertEquals("both", rules.app(LOOPS, both, history, now)!!.by)
        assertEquals(setOf(LOOPS, CHIRP, "tube"), both.apps("both"))
    }

    @Test fun `groups that hold each other do not go round for ever`() {
        val round = both.change("video") { it.copy(groups = setOf("both")) }
        assertEquals(setOf(LOOPS, CHIRP, "tube"), round.apps("video"))
        assertEquals(listOf("video"), both.canHold(Config.SOCIAL).map { it.id })
        assertEquals(listOf(Config.SOCIAL), both.canHold("video").map { it.id })
        assertEquals(listOf(Config.SOCIAL, "video"), both.canHold("both").map { it.id })
    }

    @Test fun `everything takes in apps nobody picked`() {
        val history = History(listOf(use("new app", at(8, 0), 90)))
        assertEquals(Reason.Day(later), rules.app("another", rest, history, now)!!.closed)
        assertNull(rules.app("work", rest, history, now))
        assertNull(rules.app(MAPS, rest, history, now))
    }

    @Test fun `what stays open does not use up time either`() {
        val history = History(listOf(use(MAPS, at(8, 0), 90), use("work", at(8, 0), 90)))
        assertEquals(90.min(), rules.group("rest", rest, history, now).dayLeft)
    }

    @Test fun `never closed wins over a group that has the app`() {
        val mixed = base.pick(Config.SOCIAL, LOOPS, MAPS)
        assertNull(rules.app(MAPS, mixed, History(), now))
        assertNotNull(rules.app(LOOPS, mixed, History(), now))
        assertEquals("Essentials", mixed.opener(MAPS)!!.name)
    }

    @Test fun `a site that is let out is not time in the browser`() {
        val web = rest.pick("rest", "site:docs.com")
        assertFalse(web.countsBrowser("browser", "site:docs.com"))
        assertTrue(web.countsBrowser("browser", LOOPS))
        assertFalse(web.pick(Config.ESSENTIALS, "site:bank.com").countsBrowser("browser", "site:bank.com"))
        val browsers = base.limited(Group("web", "Browsers", setOf("browser")), null, null, 30.min())
        assertTrue(browsers.countsBrowser("browser", LOOPS))
    }

    // Changing them

    @Test fun `keeping an app open waits and taking it back does not`() {
        val more = rest.pick(Config.ESSENTIALS, "phone", MAPS, LOOPS)
        val changed = start(rest).edit(more)
        assertEquals(rest, changed.at(now))
        assertEquals(more, changed.at(later))
        val less = rest.pick(Config.ESSENTIALS, "phone")
        assertEquals(less, start(rest).edit(less).at(now))
        assertEquals(1, start(rest).edit(less).count { it.from >= now })
    }

    @Test fun `leaving more out of everything waits`() {
        val more = rest.pick("rest", "work", "game")
        assertEquals(rest, start(rest).edit(more).at(now))
        val less = rest.pick("rest")
        assertEquals(less, start(rest).edit(less).at(now))
        val swap = rest.pick("rest", "game")
        assertEquals(emptySet<String>(), start(rest).edit(swap).at(now).apps("rest"))
        assertEquals(setOf("game"), start(rest).edit(swap).at(later).apps("rest"))
    }

    @Test fun `growing a group that is left out waits too`() {
        val nested = rest.change("rest") { it.copy(groups = setOf("video")) }
        val more = nested.pick("video", "tube", "game")
        val changed = start(nested).edit(more)
        assertTrue(changed.at(now).covers("rest", "game"))
        assertFalse(changed.at(now).covers("rest", "tube"))
        assertFalse(changed.at(later).covers("rest", "game"))
        assertEquals(more, changed.at(later))
    }

    @Test fun `between picked and everything`() {
        val all = both.change("both") { Group("both", "Distractions", setOf(LOOPS, "work"), kind = Kind.Everything) }
        val today = start(both).edit(all).at(now)
        assertTrue(today.covers("both", LOOPS))
        assertTrue(today.covers("both", "anything"))
        assertFalse(today.covers("both", "work"))
        val back = start(all).edit(both).at(now)
        assertTrue(back.covers("both", LOOPS))
        assertFalse(back.covers("both", "work"))
        assertTrue(back.covers("both", "anything"))
    }

    @Test fun `making a group never close waits`() {
        val open = both.change("video") { it.copy(kind = Kind.Open) }
        assertNotNull(rules.app("tube", start(both).edit(open).at(now), History(), now))
        assertNull(rules.app("tube", start(both).edit(open).at(later), History(), now))
        val closed = rest.change(Config.ESSENTIALS) { it.copy(kind = Kind.Picked) }
        assertNotNull(rules.app(MAPS, start(rest).edit(closed).at(now), History(), now))
    }

    @Test fun `a new group that keeps things open starts tomorrow`() {
        val new = base.copy(groups = base.groups + Group("free", "Free", setOf(LOOPS), kind = Kind.Open))
        val changed = start(base).edit(new, slack = Slack(base))
        assertEquals(base, changed.at(now))
        assertEquals(new, changed.at(later))
    }

    @Test fun `a group made today can still be changed`() {
        val slack = Slack(base)
        val made = start(base).edit(rest, slack = slack)
        assertEquals(rest, made.at(now))
        val looser = base.limited(Group("rest", "The rest", setOf("work", LOOPS), kind = Kind.Everything), null, null, 120.min())
        val changed = made.edit(looser, now + 1, slack)
        assertEquals(looser, changed.at(now + 1))
        assertEquals(1, changed.count { it.from >= now + 1 })
        assertEquals(base, changed.edit(base, now + 2, slack).at(now + 2))
        // What was there this morning still waits.
        val sneaky = looser.pick(Config.SOCIAL, CHIRP)
        assertTrue(changed.edit(sneaky, now + 2, slack).at(now + 2).covers(Config.SOCIAL, LOOPS))
        // And so does all of it the day after.
        val next = at(10, 0, day = 23)
        val tomorrow = changed.change(rest.pick("rest", "work", LOOPS, "game"), next, at(4, 0, day = 24), Slack(looser))
        assertTrue(tomorrow.at(next).covers("rest", "game"))
    }

    @Test fun `the first apps ever picked can be changed the same day`() {
        val empty = Config.first()
        val picked = start(empty).edit(config, slack = Slack(empty))
        val fewer = config.pick(Config.SOCIAL, LOOPS)
        assertEquals(fewer, picked.edit(fewer, now + 1, Slack(empty)).at(now + 1))
    }

    @Test fun `an app that only today's group closes can be kept open at once`() {
        val slack = Slack(base)
        val made = start(base).edit(rest, slack = slack)
        val open = rest.pick(Config.ESSENTIALS, "phone", MAPS, "chat", LOOPS)
        val today = made.edit(open, now + 1, slack).at(now + 1)
        assertNull(rules.app("chat", today, History(), now))
        assertNotNull(rules.app(LOOPS, today, History(), now))
    }

    @Test fun `an app that is new on the phone can be kept open at once`() {
        val slack = Slack(rest, fresh = setOf("new"))
        val open = rest.pick(Config.ESSENTIALS, "phone", MAPS, "new", "old")
        val today = start(rest).edit(open, slack = slack).at(now)
        assertEquals(setOf("phone", MAPS, "new"), today.apps(Config.ESSENTIALS))
        val out = rest.pick("rest", "work", "new")
        assertEquals(out, start(rest).edit(out, slack = slack).at(now))
    }

    @Test fun `deleting a group that holds others waits`() {
        val gone = both.without("both")
        assertEquals(both, start(both).edit(gone, slack = Slack(both)).at(now))
        assertEquals(gone, start(both).edit(gone, slack = Slack(both)).at(later))
        assertEquals(setOf("video"), both.without(Config.SOCIAL).find("both")!!.groups)
    }
}
