package dev.kwabena.focus

import dev.kwabena.focus.data.configFromJson
import dev.kwabena.focus.data.toJson
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoreTest {
    private val time = FakeTime()

    /** What a new process would read from disk. */
    private fun reopened() = testCore(time, config = null, name = "test.db").data

    @Test fun `settings survive being saved`() {
        val config = testConfig()
        assertEquals(config, configFromJson(config.toJson()))
    }

    @Test fun `everything is there after a restart`() {
        val core = testCore(time, name = "test.db")
        val task = core.store.addTask("LeetCode", 10, "Problem 167")
        core.store.addTask("Kitchen")
        core.store.startFocus(task.id, core.clock.now())
        time.pass(4 * MINUTE)
        core.store.pauseFocus(core.clock.now())
        time.pass(MINUTE)
        core.store.resumeFocus(core.clock.now())
        val use = core.store.startUse(LOOPS, core.clock.now())
        time.pass(2 * MINUTE)
        core.store.extendUse(use, core.clock.now())
        core.store.usePass(5 * MINUTE, core.clock.now())
        core.store.watched(core.clock.now())
        core.change(core.config.copy(focusLength = 15 * MINUTE))

        assertEquals(core.data, reopened())
        assertEquals(6 * MINUTE, reopened().history.session!!.done(core.clock.now()))
    }

    @Test fun `a use that was cut off keeps what was saved`() {
        val core = testCore(time, name = "test.db")
        val use = core.store.startUse(LOOPS, core.clock.now())
        time.pass(5_000)
        core.store.extendUse(use, core.clock.now())
        time.pass(60_000)
        assertEquals(5_000L, reopened().history.uses.single().span.length)
    }

    @Test fun `starting focus ends a pass`() {
        val core = testCore(time)
        assertTrue(core.usePass())
        time.pass(MINUTE)
        core.store.startFocus(null, core.clock.now())
        assertEquals(Reason.Focus, core.status(LOOPS)!!.closed)
        assertEquals(MINUTE, core.data.history.passes.single().let { it.end - it.start })
    }

    @Test fun `there are two passes a week and none during focus`() {
        val core = testCore(time)
        core.store.startFocus(null, core.clock.now())
        assertEquals(false, core.usePass())
        core.store.stopFocus(core.clock.now())
        assertEquals(listOf(true, true, false), List(3) { core.usePass() })
    }

    @Test fun `looser settings wait until four`() {
        val core = testCore(time)
        core.change(core.config.copy(limits = core.config.limits.map { if (it.id == Config.DAY) it.copy(allow = 60 * MINUTE) else it }))
        fun day(now: Long) = core.data.configs.at(now).limits.first { it.id == Config.DAY }.allow
        assertEquals(45 * MINUTE, day(at(3, 59, day = 23)))
        assertEquals(60 * MINUTE, day(at(4, 0, day = 23)))
    }

    @Test fun `tasks keep their order`() {
        val core = testCore(time)
        val (a, b, c) = listOf("a", "b", "c").map { core.store.addTask(it) }
        core.store.doFirst(c.id)
        assertEquals(listOf(c.id, a.id, b.id), core.data.tasks.map { it.id })
        core.store.changeTask(a.id) { it.copy(next = "Start small") }
        assertEquals("Start small", core.data.tasks[1].next)
        core.store.removeTask(b.id)
        assertEquals(2, core.data.tasks.size)
        assertNull(core.data.watchedAt)
    }
}
