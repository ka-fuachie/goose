package dev.kwabena.focus.desk

import dev.kwabena.focus.page.blockPage
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Zone
import dev.kwabena.focus.ui.blocked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHESS = "mac:chess"
private const val MAIL = "mac:mail"

class ClosingTest {
    private var time = at(10, 0)
    private val paper = Paper()
    private val desk = Desk(paper, Pretend { time })
    private val face = Face(desk).apply { names = mapOf("mac:finder" to "Finder", CHESS to "Chess", MAIL to "Mail") }

    private fun social(vararg apps: String) = desk.change(desk.wanted.change(Config.SOCIAL) { it.copy(apps = apps.toSet()) }.let { it.copy(gate = it.gate.copy(on = false)) })
    private fun group(id: String, name: String, vararg apps: String, kind: Int = 0) = face.draft(null, id).run {
        name(name)
        become(kind)
        pick(apps.toSet(), emptySet())
        save()
    }

    @Test fun `it says what it is going to do`() {
        social(CHESS)
        // There is only one, so it is chosen from the start.
        val closing = Closing(desk, face)
        assertEquals("Close Social for 30 min", closing.words)
        closing.length = 3
        assertEquals("Close Social until morning", closing.words)
        assertEquals("You can't end this early. Passes still work.", closing.warning)
        repeat(2) { desk.usePass(); time += 6 * MINUTE }
        assertEquals("You can't end this early. No passes left this week.", closing.warning)

        group("mail", "Mail", MAIL)
        group("all", "Rest", CHESS, kind = 1)
        val several = Closing(desk, face)
        assertFalse(several.ready)
        assertEquals("Pick what to close", several.words)
        // Never Essentials, because nothing closes those.
        assertEquals(listOf("Social" to "1 app", "Mail" to "1 app", "Rest" to "Everything but 1 app"), several.groups.map { it.name to it.about })
        several.toggle("mail")
        several.toggle(Config.SOCIAL)
        several.length = 1
        assertEquals("Close Social and Mail for 1 hour", several.words)
        several.toggle("all")
        assertEquals("Close 3 groups for 1 hour", several.words)
    }

    @Test fun `it closes at once, says so everywhere, and opens by itself`() {
        social(CHESS)
        Closing(desk, face).close()
        assertEquals(Reason.Shut(at(10, 30)), desk.status(CHESS, time)!!.closed)
        val wall = face.wall(CHESS)
        assertEquals("Chess is closed" to "until 10:30", wall.quiet to wall.loud)
        assertEquals("You closed *Social* yourself.\nIt can't be ended early.", wall.why)
        assertEquals("30:00", wall.clock)
        assertEquals("Use a pass, 2 left", wall.pass)
        val standing = face.now().closed.single()
        assertEquals("opens at 10:30" to "30:00", standing.line to standing.countdown)
        assertEquals("You closed it until 10:30", face.closables().single().about)
        val page = blockPage(blocked(CHESS, desk.rules, desk.config, desk.history(), desk.tasks, Zone { 0 }, time), "Chess", "chess.com")
        assertTrue("data-ms=1800000" in page && "until 10:30" in page)
        time = at(10, 30)
        assertNull(desk.status(CHESS, time)!!.closed)
        assertEquals("is open", face.wall(CHESS).run { "$quiet $loud" }.substringAfter("Chess ").take(7))
    }

    @Test fun `until morning it does not count down`() {
        social(CHESS)
        Closing(desk, face).apply { length = 3 }.close()
        val wall = face.wall(CHESS)
        assertEquals("until morning", wall.loud)
        assertNull(wall.clock)
        assertEquals("closed until morning", face.now().closed.single().line)
        time = at(4, 0, day = 23)
        assertNull(desk.status(CHESS, time)!!.closed)
    }

    @Test fun `a group that nothing else closes is listed as closed`() {
        social()
        group("mail", "Mail", MAIL)
        desk.change(desk.wanted.limited(desk.wanted.find("mail")!!, null, null, null).unclosed("mail"))
        assertEquals(listOf("Mail"), face.now().quiet.map { it.name } - "Essentials")
        Closing(desk, face).close()
        assertEquals(listOf("Mail"), face.now().closed.map { it.name })
    }

    @Test fun `closing it for less than it is already changes nothing`() {
        social(CHESS)
        val closing = Closing(desk, face)
        closing.length = 2
        closing.close()
        time += 5 * MINUTE
        closing.length = 0
        closing.close()
        assertEquals(1, desk.history().shuts.size)
        closing.length = 3
        closing.close()
        assertEquals("until morning", face.wall(CHESS).loud)
    }

    @Test fun `it is still closed after a restart, and after its group was deleted`() {
        // Made today, so it can be deleted at once.
        group("mail", "Mail", MAIL)
        time += MINUTE
        Closing(desk, face).close()
        time += MINUTE
        desk.change(desk.wanted.without("mail"))
        assertNull(desk.config.find("mail"))
        for (one in listOf(desk, Desk(paper, Pretend { time }))) assertEquals(Reason.Shut(at(10, 31)), one.status(MAIL, time)!!.closed)
        // What the screen says about an app without any group left.
        assertEquals("Mail is closed" to "until 10:31", face.wall(MAIL).run { quiet to loud })
        assertEquals("You closed it yourself.\nIt can't be ended early.", face.wall(MAIL).why)
    }

    @Test fun `another device hears of it and closes it too`() {
        social(CHESS)
        desk.join("https://goose.example", "here", "t")
        val was = desk.decided
        desk.answer("""{"now":1,"seq":1,"refused":[],"more":false,"rows":[{"kind":"shut","id":"s","at":$time,"body":{"group":"social","start":$time,"stop":${time + 60 * MINUTE}}}]}""")
        assertEquals(Reason.Shut(at(11, 0)), desk.status(CHESS, time)!!.closed)
        // The Mac looks at once. Time on another device is nothing to look for, because that comes in all the time.
        assertTrue(desk.decided > was)
        val then = desk.decided
        desk.answer("""{"now":1,"seq":2,"refused":[],"more":false,"rows":[{"kind":"used","id":"u","at":$time,"body":{"app":"$MAIL","start":$time,"stop":$time}}]}""")
        assertEquals(then, desk.decided)
        Closing(desk, face).apply { length = 2 }.close()
        val sent = desk.ask()
        assertTrue(""""kind":"shut"""" in sent && """"body":{"group":"social","start":$time,"stop":${time + 120 * MINUTE}}""" in sent)
    }
}
