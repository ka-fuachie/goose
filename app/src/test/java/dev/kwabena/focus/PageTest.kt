package dev.kwabena.focus

import dev.kwabena.focus.page.PageServer
import dev.kwabena.focus.rules.MINUTE
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Asks the way a browser would. */
@RunWith(RobolectricTestRunner::class)
class PageTest {
    private val core get() = context.core
    private val server = PageServer(context, FakeApps)
    private val path get() = URI(server.address("Loops", "loops.com")!!).rawPath

    private fun page() = server.reply("GET", path).body.decodeToString()

    private fun close() {
        core.store.reset(testConfig().let { it.limited(it.groups[0].copy(apps = setOf("Loops")), 5 * MINUTE to 5 * MINUTE, null, 45 * MINUTE) })
        val now = core.clock.now()
        core.store.endUse(core.store.startUse("Loops", now - 5 * MINUTE), now)
    }

    @Test fun `says what is closed and what to do instead`() {
        close()
        core.store.addTask("One <easy> problem")
        assertTrue(page().contains("Loops is closed"))
        assertTrue(page().contains("One &lt;easy&gt; problem"))
        assertTrue(page().contains("Use a pass, 2 left"))
    }

    @Test fun `start and pass do what they say`() {
        close()
        assertEquals("204 No Content", server.reply("POST", "$path/pass").code)
        assertTrue(page().contains("Go to loops.com"))
        assertEquals("204 No Content", server.reply("POST", "$path/start").code)
        assertTrue(core.data.history.session!!.running)
        assertTrue(page().contains("until you stop"))
    }

    @Test fun `start carries on with a paused timer`() {
        close()
        core.store.startFocus(null, core.clock.now())
        val session = core.data.history.session!!.id
        assertTrue(page().contains("Back to the timer"))
        core.store.pauseFocus(core.clock.now())
        assertTrue(page().contains("You paused"))
        server.reply("POST", "$path/start")
        assertEquals(session, core.data.history.session!!.id)
        assertTrue(core.data.history.session!!.running)
    }

    @Test fun `tells nothing to anyone without the key`() {
        close()
        core.store.addTask("Secret")
        val wrong = "/" + "0".repeat(32) + path.drop(33)
        assertEquals("404 Not Found", server.reply("GET", wrong).code)
        assertFalse(server.reply("GET", wrong).body.decodeToString().contains("Secret"))
        assertEquals("404 Not Found", server.reply("POST", "$wrong/pass").code)
        assertEquals("404 Not Found", server.reply("GET", "/").code)
        assertEquals("404 Not Found", server.reply("GET", "$path/start").code)
        assertTrue(core.data.history.passes.isEmpty())
    }
}
