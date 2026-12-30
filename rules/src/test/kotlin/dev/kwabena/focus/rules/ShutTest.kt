package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShutTest {
    private val plain = config.copy(limits = emptyList(), focusCloses = emptySet(), gate = config.gate.copy(on = false))
    private val ten = at(10, 0)
    private val morning = at(4, 0, day = 23)
    private fun shut(until: Long, from: Long = ten, group: String = Config.SOCIAL) = History(shuts = listOf(Shut(group, from, until)))

    private fun closed(now: Long, history: History, config: Config = plain, app: String = LOOPS, before: List<Dated> = listOf(Dated(0, config))) =
        Rules(ZoneOffset.UTC.zone(), before).app(app, config, history, now)?.closed

    @Test fun `it closes at once and opens by itself`() {
        val history = shut(at(10, 30))
        // The clock of the device that closed it is two seconds ahead.
        assertEquals(Reason.Shut(at(10, 30)), closed(ten - 2 * SECOND, history))
        assertEquals(Reason.Shut(at(10, 30)), closed(ten, history))
        assertEquals(Reason.Shut(at(10, 30)), closed(at(10, 29, 59), history))
        assertNull(closed(at(10, 30), history))
        // Nothing else ever closes this group, and an app outside of it has nothing to do with it.
        assertNull(rules.app(LOOPS, plain, History(), ten))
        assertNull(rules.app(MAPS, plain, history, ten))
        assertEquals(at(10, 30), rules.app(LOOPS, plain, history, ten)!!.next)
        assertEquals(Reason.Shut(at(10, 30)), rules.group(Config.SOCIAL, plain, history, ten).closed)
    }

    @Test fun `closed again it is the latest end that counts`() {
        val both = History(shuts = listOf(Shut(Config.SOCIAL, ten, at(12, 0)), Shut(Config.SOCIAL, at(10, 10), at(10, 40))))
        assertEquals(Reason.Shut(at(12, 0)), closed(at(10, 20), both))
        assertEquals(Reason.Shut(at(12, 0)), closed(at(11, 0), both))
        assertNull(closed(at(12, 0), both))
    }

    @Test fun `it goes on over midnight and over four`() {
        assertEquals(Reason.Shut(morning), closed(at(3, 59, day = 23), shut(morning, at(23, 0))))
        assertNull(closed(morning, shut(morning, at(23, 0))))
        assertEquals(Reason.Shut(at(5, 0, day = 23)), closed(at(4, 30, day = 23), shut(at(5, 0, day = 23), at(3, 0, day = 23))))
    }

    @Test fun `a pass that is used after it opens it, and one from before does not`() {
        val history = shut(at(12, 0))
        val after = history.copy(passes = listOf(Pass(at(10, 20), at(10, 25))))
        assertNull(closed(at(10, 22), after))
        assertEquals(at(10, 25), rules.app(LOOPS, plain, after, at(10, 22))!!.passUntil)
        assertEquals(Reason.Shut(at(12, 0)), closed(at(10, 25), after))
        assertEquals(Reason.Shut(at(12, 0)), closed(at(10, 1), history.copy(passes = listOf(Pass(at(9, 58), at(10, 3))))))
    }

    @Test fun `what lasts longest is what it says`() {
        val limited = config.copy(gate = config.gate.copy(on = false))
        val used = shut(at(10, 30)).copy(uses = listOf(use(LOOPS, at(9, 55), 5)))
        // A break of five minutes is over before, and the total of the day is not.
        assertEquals(Reason.Shut(at(10, 30)), closed(at(10, 1), used, limited))
        val spent = used.copy(uses = listOf(use(CHIRP, at(8, 0), 45)))
        assertEquals(Reason.Day(morning), closed(at(10, 1), spent, limited))
        // The gate can open after ten minutes, and the evening goes on until the morning.
        assertEquals(Reason.Shut(at(10, 30)), closed(ten, shut(at(10, 30)), config))
        assertEquals(Reason.Gate(10.min()), closed(at(10, 25), shut(at(10, 30)), config))
        val evening = plain.copy(night = Night(true, setOf(Config.SOCIAL), 22 * HOUR))
        assertEquals(Reason.Night(morning), closed(at(22, 10), shut(at(23, 0), at(21, 55)), evening))
        assertEquals(Reason.Shut(morning), closed(at(22, 10), shut(morning, at(21, 55)), evening))
    }

    @Test fun `focus does not end it, and stopping focus does not either`() {
        val running = shut(at(11, 0)).copy(sessions = listOf(Session("s", null, listOf(Session.Run(at(10, 5))))))
        val closing = plain.copy(focusCloses = setOf(Config.SOCIAL))
        assertEquals(Reason.Shut(at(11, 0)), closed(at(10, 20), running, closing))
        assertEquals(Reason.Focus, closed(at(11, 0), running, closing))
        assertEquals(Reason.Shut(at(11, 0)), closed(at(10, 20), shut(at(11, 0)), closing))
    }

    @Test fun `Essentials stay open`() {
        val open = plain.copy(groups = plain.groups + Group(Config.ESSENTIALS, "Essentials", setOf(CHIRP), kind = Kind.Open))
        assertNull(closed(at(10, 5), shut(at(11, 0)), open, CHIRP))
        assertEquals(Reason.Shut(at(11, 0)), closed(at(10, 5), shut(at(11, 0)), open, LOOPS))
    }

    @Test fun `no change to the settings opens it early`() {
        val history = shut(at(12, 0))
        val essentials = plain.copy(groups = plain.groups + Group(Config.ESSENTIALS, "Essentials", emptySet(), kind = Kind.Open))
        val changes = mapOf(
            "deleted" to plain.without(Config.SOCIAL),
            "taken out" to plain.change(Config.SOCIAL) { it.copy(apps = setOf(CHIRP)) },
            "never closed" to plain.change(Config.SOCIAL) { it.copy(kind = Kind.Open) },
            "kept open" to essentials.change(Config.ESSENTIALS) { it.copy(apps = setOf(LOOPS)) },
        )
        for ((what, wanted) in changes) {
            // As if all of it had applied at once, like it does for a group that was made today.
            val list = listOf(Dated(0, plain.without(Config.SOCIAL)), Dated(at(9, 0), plain), Dated(at(10, 5), wanted))
            assertEquals(what, Reason.Shut(at(12, 0)), closed(at(10, 6), history, wanted, before = list))
            assertNull(what, closed(at(12, 0), history, wanted, before = list))
        }
        // What is put in the group closes with it.
        assertEquals(Reason.Shut(at(12, 0)), closed(at(10, 6), history, plain.change(Config.SOCIAL) { it.copy(apps = it.apps + MAPS) }, MAPS))
    }

    @Test fun `an app nobody sorted can still be left out, and no other`() {
        val all = plain.copy(groups = listOf(Group("all", "Everything", setOf(CHIRP), kind = Kind.Everything)), sorted = setOf(LOOPS), focusCloses = setOf("all"))
        val history = shut(at(12, 0), group = "all")
        assertTrue(closed(at(10, 5), history, all, MAPS) is Reason.Shut)
        val out = all.answer(setOf(MAPS, LOOPS), Answer.Leave)
        val list = listOf(Dated(0, all), Dated(at(10, 5), out))
        assertNull(closed(at(10, 6), history, out, MAPS, list))
        assertTrue(closed(at(10, 6), history, out, LOOPS, list) is Reason.Shut)
    }

    @Test fun `settings on their way to another device say what was closed`() {
        val days = Days(ZoneOffset.UTC, 4)
        val gone = plain.without(Config.SOCIAL)
        val list = listOf(Dated(0, gone), Dated(at(9, 0), plain), Dated(at(10, 5), gone), Dated(at(10, 8), gone.copy(focusLength = 25.min())))
        val shuts = shut(at(12, 0)).shuts
        assertEquals(listOf(0L, at(10, 8)), list.recent(at(10, 10), days).map { it.from })
        assertEquals(listOf(0L, at(9, 0), at(10, 8)), list.recent(at(10, 10), days, shuts).map { it.from })
    }

    @Test fun `a group that was deleted elsewhere meanwhile stays closed`() {
        val days = Days(ZoneOffset.UTC, 4)
        val gone = plain.without(Config.SOCIAL)
        val shuts = shut(at(12, 0)).shuts
        val mine = listOf(Dated(0, gone), Dated(at(9, 0), plain))
        val theirs = listOf(Dated(0, gone), Dated(at(10, 5), gone.copy(focusLength = 25.min())))
        val both = theirs.keepShut(mine, shuts)
        assertEquals(Reason.Shut(at(12, 0)), closed(at(10, 10), shut(at(12, 0)), both.at(at(10, 10)), before = both))
        // Everything else is as they said, and once they have it nothing has to be sent again.
        assertEquals(theirs.at(at(10, 10)), both.at(at(10, 10)))
        assertEquals(gone, both.at(ten + 1))
        val sent = both.recent(at(10, 10), days, shuts)
        assertEquals(sent, sent.keepShut(theirs, shuts))
        assertEquals(sent, sent.keepShut(both, shuts).recent(at(10, 10), days, shuts))
    }
}
