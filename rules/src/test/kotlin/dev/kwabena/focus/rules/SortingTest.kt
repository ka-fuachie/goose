package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SortingTest {
    private val now = at(10, 0)
    private val later = at(4, 0, day = 23)
    private val essentials = Group(Config.ESSENTIALS, "Essentials", setOf("phone"), kind = Kind.Open)
    private val none = config.copy(groups = config.groups + essentials)
    private val all = none.limited(Group("all", "Counting", setOf(MAPS), kind = Kind.Everything), null, 15.min() to HOUR, null)

    private fun start(config: Config) = listOf(Dated(at(4, 0), config))
    private fun List<Dated>.edit(wanted: Config, answered: Set<String> = emptySet(), undone: Set<String> = emptySet(), time: Long = now) =
        change(wanted, time, later, Slack(at(at(4, 0)), answered = answered, undone = undone))
    private fun List<Dated>.say(answer: Answer, vararg apps: String, time: Long = now) = edit(wanted().answer(apps.toSet(), answer), apps.toSet(), time = time)

    @Test fun `only what nobody thought of is unsorted`() {
        assertEquals(setOf("docs"), all.unsorted(listOf("docs", LOOPS, MAPS, "phone", "site:docs.com")))
        assertFalse(none.unsorted("docs"))
        // A group with everything in it that never closes does not need sorting.
        assertFalse(all.copy(limits = config.limits).unsorted("docs"))
        assertTrue(all.copy(limits = config.limits, focusCloses = setOf("all")).unsorted("docs"))
        // In a group without a limit of its own somebody still thought of it.
        assertFalse(all.copy(groups = all.groups + Group("work", "Work", setOf("docs"))).unsorted("docs"))
    }

    @Test fun `letting it count changes nothing but the question`() {
        val said = start(all).say(Answer.Count, "docs")
        assertFalse(said.at(now).unsorted("docs"))
        assertTrue(said.at(now).covers("all", "docs"))
        assertEquals(1, said.count { it.from >= now })
    }

    @Test fun `leaving it out and never closing it apply at once`() {
        val out = start(all).say(Answer.Leave, "docs", "mac:docs")
        assertNull(rules.app("docs", out.at(now), History(), now))
        assertNull(rules.app("mac:docs", out.at(now), History(), now))
        assertEquals(1, out.count { it.from >= now })
        val open = start(all).say(Answer.Essential, "docs")
        assertEquals("Essentials", open.at(now).opener("docs")!!.name)
        assertEquals(1, open.count { it.from >= now })
    }

    @Test fun `it is left out of every group with everything in it`() {
        val two = all.limited(Group("more", "More", emptySet(), kind = Kind.Everything), null, null, 60.min())
        val out = start(two).say(Answer.Leave, "docs").at(now)
        assertEquals(emptySet<String>(), out.groupsWith("docs"))
    }

    @Test fun `changing the answer later waits`() {
        val said = start(all).say(Answer.Count, "docs")
        for (answer in listOf(Answer.Leave, Answer.Essential)) {
            val again = said.say(answer, "docs", time = now + 1)
            assertNotNull(rules.app("docs", again.at(now + 1), History(), now + 1))
            assertNull(rules.app("docs", again.at(later), History(), later))
        }
        // The other way it is stricter.
        val back = start(all).say(Answer.Leave, "docs").edit(all, time = now + 1)
        assertNotNull(rules.app("docs", back.at(now + 1), History(), now + 1))
    }

    @Test fun `an answer opens nothing that was sorted before`() {
        assertNotNull(rules.app(LOOPS, start(all).say(Answer.Essential, LOOPS).at(now), History(), now))
        // Also not when it comes with an app that was not.
        val both = start(all).say(Answer.Leave, "docs", MAPS).say(Answer.Essential, LOOPS, "mail", time = now + 1).at(now + 1)
        assertNull(rules.app("mail", both, History(), now))
        assertNotNull(rules.app(LOOPS, both, History(), now))
        // Without an answer, leaving out waits as it always did.
        assertTrue(start(all).edit(all.answer(setOf("docs"), Answer.Leave)).at(now).covers("all", "docs"))
    }

    @Test fun `taking an answer back makes it unsorted again`() {
        for (answer in Answer.entries) {
            val said = start(all).say(answer, "docs", "mail")
            val undone = said.edit(said.wanted().unanswer(setOf("docs", "mail")), undone = setOf("docs", "mail"), time = now + 1)
            assertEquals(all, undone.at(now + 1))
            assertEquals(1, undone.count { it.from >= now + 1 })
        }
        // Without saying that it is taken back, it stays answered for today.
        val said = start(all).say(Answer.Count, "docs")
        assertFalse(said.edit(all, time = now + 1).at(now + 1).unsorted("docs"))
    }

    @Test fun `answers on two devices are put together`() {
        val here = all.answer(setOf("docs"), Answer.Count)
        val there = all.answer(setOf("mail"), Answer.Leave).answer(setOf("code"), Answer.Count)
        val both = rebase(all, here, there)
        assertEquals(setOf("docs", "code"), both.sorted)
        assertEquals(setOf(MAPS, "mail"), both.apps("all"))
    }

    @Test fun `it works while something else waits for tomorrow`() {
        val more = all.limited(all.find("all")!!, null, 60.min() to HOUR, null)
        val said = start(all).edit(more).say(Answer.Leave, "docs", time = now + 1)
        assertNull(rules.app("docs", said.at(now + 1), History(), now + 1))
        assertEquals(15.min(), said.at(now + 1).window("all")!!.allow)
        assertEquals(60.min(), said.at(later).window("all")!!.allow)
        assertNull(rules.app("docs", said.at(later), History(), later))
    }
}
