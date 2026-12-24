package dev.kwabena.focus

import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.total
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
        override fun home() { did += "home" }
        override fun dismiss(app: String) { did += "dismiss $app" }
        override fun warn(app: String) { did += "warn $app" }
        override fun unwarn() { did += "unwarn" }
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
        run(1 * SECOND)
        assertEquals(listOf("home"), phone.did)
        assertTrue(used(MAPS) >= 5 * MINUTE)
    }

    @Test fun `closes a floating video`() {
        watcher.see(listOf(Seen(LOOPS, floating = true), Seen(MAPS)))
        run(5 * MINUTE)
        assertEquals("dismiss $LOOPS", phone.did.last())
        assertEquals(5 * MINUTE, used(LOOPS))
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
}
