package dev.kwabena.focus

import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.total
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.watch.Hands
import dev.kwabena.focus.watch.Seen
import dev.kwabena.focus.watch.Watcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatcherTest {
    private val time = FakeTime()
    private val core = testCore(time)
    private val phone = object : Hands {
        val did = mutableListOf<String>()
        var due = 0L
        override fun block(app: String) { did += "block $app" }
        override fun turnAway(browser: String, app: String) { did += "turn away $app in $browser" }
        override fun home() { did += "home" }
        override fun dismiss(app: String) { did += "dismiss $app" }
        override fun warn(app: String) { did += "warn $app" }
        override fun unwarn() { did += "unwarn" }
        override fun ask(app: String): Boolean { did += "ask $app"; return true }
        override fun wake(delay: Long) { due = time.elapsed + delay }
    }
    private val watcher = Watcher(core, phone)

    private fun see(vararg apps: String) = watcher.see(apps.map { Seen(it) })

    /** Lets time pass the way the service does, waking only when asked to. */
    private fun run(millis: Long) {
        val end = time.elapsed + millis
        while (phone.due <= end) {
            time.pass(phone.due - time.elapsed)
            watcher.tick()
        }
        time.pass(end - time.elapsed)
    }

    private fun used(app: String) = core.data.history.uses.filter { it.app == app }.map { it.span }.total()

    @Test fun `closes at five minutes across apps`() {
        see(LOOPS)
        run(3 * MINUTE)
        see(CHIRP)
        run(2 * MINUTE - SECOND)
        assertEquals(listOf("warn $CHIRP"), phone.did)
        run(SECOND)
        assertEquals(listOf("warn $CHIRP", "unwarn", "block $CHIRP"), phone.did)
        assertEquals(5 * MINUTE, used(LOOPS) + used(CHIRP))
    }

    @Test fun `two beside each other get one warning`() {
        see(LOOPS, CHIRP)
        run(5 * MINUTE - SECOND)
        assertEquals(listOf("warn $LOOPS"), phone.did)
        see(CHIRP)
        assertEquals(listOf("warn $LOOPS", "unwarn", "warn $CHIRP"), phone.did)
    }

    @Test fun `opening a closed app blocks it at once and records nothing`() {
        see(LOOPS)
        run(5 * MINUTE)
        see()
        val before = used(LOOPS)
        time.pass(MINUTE)
        see(LOOPS)
        assertEquals("block $LOOPS", phone.did.last())
        assertEquals(before, used(LOOPS))
        assertEquals(Reason.Break(at(10, 10)), core.status(LOOPS)!!.closed)
        assertEquals(listOf(at(10, 5), at(10, 6)), core.data.stops.map { it.time })
    }

    @Test fun `goes home when the app stays beside another one`() {
        see(LOOPS, MAPS)
        run(5 * MINUTE)
        phone.did.clear()
        // The block screen may only be slow to appear.
        run(2 * SECOND)
        assertEquals(emptyList<String>(), phone.did)
        run(1 * SECOND)
        assertEquals(listOf("home"), phone.did)
        assertTrue(used(MAPS) >= 5 * MINUTE)
    }

    @Test fun `looking again while an app is sent away does not go on for ever`() {
        lateinit var mac: Watcher
        var homes = 0
        // A Mac looks again right away, and the app is not gone yet.
        mac = Watcher(core, object : Hands by phone {
            override fun home() { if (++homes < 10) mac.see(listOf(Seen(LOOPS))) }
        })
        mac.see(listOf(Seen(LOOPS)))
        time.pass(5 * MINUTE)
        mac.tick()
        time.pass(3 * SECOND)
        mac.tick()
        assertEquals(1, homes)
        assertEquals(2, phone.did.count { it == "block $LOOPS" })
    }

    @Test fun `closes a floating video`() {
        watcher.see(listOf(Seen(LOOPS, floating = true), Seen(MAPS)))
        run(5 * MINUTE)
        assertEquals("dismiss $LOOPS", phone.did.last())
        assertEquals(5 * MINUTE, used(LOOPS))
    }

    @Test fun `a website shares the time of its app`() {
        val site = listOf(Seen(LOOPS, browser = "browser"))
        see(LOOPS)
        run(3 * MINUTE)
        watcher.see(site)
        run(2 * MINUTE)
        assertEquals("turn away $LOOPS in browser", phone.did.last())
        assertEquals(5 * MINUTE, used(LOOPS))
        // The browser shows its own page now, and then someone goes back to the first tab.
        see()
        time.pass(MINUTE)
        watcher.see(site)
        assertEquals(2, phone.did.count { it.startsWith("turn away") })
        // It would not open the page, so leave the browser.
        run(5 * SECOND)
        assertEquals("home", phone.did.last())
    }

    @Test fun `warns once and again on the next visit`() {
        see(LOOPS)
        run(4 * MINUTE + 30 * SECOND)
        see()
        run(6 * MINUTE)
        see(LOOPS)
        run(4 * MINUTE + 30 * SECOND)
        assertEquals(listOf("warn $LOOPS", "unwarn", "warn $LOOPS"), phone.did)
    }

    @Test fun `counts nothing while the screen is off`() {
        see(LOOPS)
        run(MINUTE)
        watcher.rest()
        time.pass(MINUTE)
        see(LOOPS)
        run(MINUTE)
        watcher.rest()
        assertEquals(2 * MINUTE, used(LOOPS))
    }

    @Test fun `starting focus closes what is open`() {
        see(LOOPS)
        run(MINUTE)
        core.store.startFocus(null, core.clock.now())
        watcher.tick()
        assertEquals(listOf("block $LOOPS"), phone.did)
    }

    @Test fun `apps outside the group are only recorded`() {
        assertNull(core.status(MAPS))
        see(MAPS)
        run(30 * MINUTE)
        assertTrue(phone.did.isEmpty())
        assertEquals(30 * MINUTE, used(MAPS))
    }

    /** Everything but Maps, five minutes every hour. */
    private fun counting() = core.store.reset(testConfig().limited(Group("all", "Counting", setOf(MAPS), kind = Group.Kind.Everything), null, 5 * MINUTE to HOUR, null))

    @Test fun `asks one time about an app nobody sorted`() {
        counting()
        see(MAPS)
        see(LOOPS)
        watcher.see(listOf(Seen("site:a.com", browser = "browser"), Seen("video", floating = true)))
        assertEquals(emptyList<String>(), phone.did)
        see("docs")
        see("docs")
        assertEquals(listOf("ask docs"), phone.did)
        // The app put another screen of its own over the question.
        run(SECOND)
        assertEquals(listOf("ask docs", "ask docs"), phone.did)
        phone.did.removeAt(0)
        // The question goes away without an answer, and the app is there again.
        see()
        run(MINUTE)
        core.letBe("docs")
        see("docs")
        run(MINUTE)
        assertEquals(listOf("ask docs"), phone.did)
        // Opened again later.
        see()
        run(MINUTE)
        see("docs")
        assertEquals(listOf("ask docs", "ask docs"), phone.did)
        core.answer(setOf("docs"), Answer.Count)
        see()
        run(MINUTE)
        see("docs")
        assertEquals(2, phone.did.count { it == "ask docs" })
        assertTrue(used("docs") >= MINUTE)
    }

    @Test fun `there is no warning together with the question`() {
        counting()
        core.store.addUses(listOf(Use("mail", Span(core.clock.now() - 4 * MINUTE - 30 * SECOND, core.clock.now()))))
        see("docs")
        assertEquals(listOf("ask docs"), phone.did)
        see()
        core.answer(setOf("docs"), Answer.Count)
        see("docs")
        assertEquals(listOf("ask docs", "warn docs"), phone.did)
    }

    @Test fun `the notice goes when an answer leaves the app out`() {
        counting()
        see("docs")
        core.letBe("docs")
        run(5 * MINUTE - 10 * SECOND)
        assertEquals("warn docs", phone.did.last())
        core.answer(setOf("docs"), Answer.Leave)
        watcher.tick()
        assertEquals("unwarn", phone.did.last())
        run(MINUTE)
        assertEquals("unwarn", phone.did.last())
    }

    @Test fun `an answer opens an app that is closed`() {
        counting()
        see("docs")
        core.letBe("docs")
        run(5 * MINUTE)
        assertEquals("block docs", phone.did.last())
        see()
        core.answer(setOf("docs"), Answer.Leave)
        phone.did.clear()
        see("docs")
        run(MINUTE)
        assertEquals(emptyList<String>(), phone.did)
        assertNull(core.status("docs"))
        // Saying something else about it later is not an answer any more.
        see("mail")
        core.answer(setOf("mail"), Answer.Count)
        core.answer(setOf("mail"), Answer.Leave)
        assertTrue(core.config.covers("all", "mail"))
        assertTrue(core.data.configs.wanted().covers("all", "mail"))
    }

    @Test fun `an answer can be undone, and only the last one`() {
        counting()
        val before = core.config
        core.answer(setOf("docs", "mail"), Answer.Count)
        core.answer(setOf("code", LOOPS), Answer.Leave)
        assertTrue(core.unsorted(listOf("docs", "mail", "code")).isEmpty())
        assertTrue(core.config.covers(Config.SOCIAL, LOOPS))
        core.undo()
        assertEquals(setOf("code"), core.unsorted(listOf("docs", "mail", "code")))
        core.undo()
        assertEquals(before.copy(sorted = setOf("docs", "mail")), core.config)
        assertEquals(core.config, core.data.configs.wanted())
    }
}
