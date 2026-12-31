package dev.kwabena.focus

import android.database.sqlite.SQLiteDatabase
import dev.kwabena.focus.data.configFromJson
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.desk.Json
import dev.kwabena.focus.desk.configFrom
import dev.kwabena.focus.desk.toBody
import dev.kwabena.focus.data.toJson
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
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
        core.store.stopped(LOOPS, core.clock.now())
        core.closeNow(listOf(Config.SOCIAL), 1)
        core.change(core.config.copy(focusLength = 15 * MINUTE))

        assertEquals(core.data, reopened())
        assertEquals(6 * MINUTE, reopened().history.session!!.done(core.clock.now()))
    }

    @Test fun `a break is there after a restart, until it is ended`() {
        val core = testCore(time, name = "test.db")
        fun rest() = core.rules.rest(core.config, core.data.history, core.clock.now())
        core.change(core.config.rests(7 * MINUTE))
        core.store.startFocus(null, core.clock.now())
        time.pass(25 * MINUTE)
        core.startRest()
        assertNull(core.data.history.session)
        assertEquals(7 * MINUTE, rest()!!.left(core.clock.now()))
        assertNull(core.status(LOOPS)!!.closed)
        assertEquals(core.data, reopened())
        // Its time is over, and it waits.
        time.pass(9 * MINUTE)
        assertEquals(0L, rest()!!.left(core.clock.now()))
        core.store.endRest(core.clock.now())
        assertNull(rest())
        assertEquals(core.data, reopened())
        // Starting focus ends one in the middle.
        core.startRest()
        time.pass(2 * MINUTE)
        core.store.startFocus(null, core.clock.now())
        assertEquals(2 * MINUTE, core.data.history.rests.last().run { end - start })
        assertEquals(core.data, reopened())
    }

    @Test fun `the Mac reads and writes the same settings`() {
        val social = testConfig().groups[0]
        val config = testConfig(gate = true).limited(social, 5 * MINUTE to 5 * MINUTE, 15 * MINUTE to 60 * MINUTE, 45 * MINUTE).let {
            it.copy(groups = it.groups + Group("rest", "\"The\" rest", setOf(MAPS), setOf(Config.SOCIAL), Group.Kind.Everything), sorted = setOf(LOOPS, "mac:chess"), night = Night(true, setOf(Config.SOCIAL, "rest"), 24 * HOUR + 15 * MINUTE), rest = 7 * MINUTE)
        }
        assertEquals(config, configFrom(Json.body(config.toJson())))
        assertEquals(config, configFromJson(Json.write(config.toBody())))
        assertEquals(testConfig(gate = true), configFrom(Json.body(FIRST_VERSION)))
    }

    @Test fun `every kind of group survives being saved`() {
        val config = testConfig().let {
            it.copy(groups = it.groups + Group("rest", "The rest", setOf(MAPS), setOf(Config.SOCIAL), Group.Kind.Everything) + Group("open", "Open", setOf("site:a.com"), kind = Group.Kind.Open))
        }
        assertEquals(config, configFromJson(config.toJson()))
    }

    @Test fun `what must stay open is added to every version of the settings`() {
        val core = testCore(time, name = "test.db")
        core.change(core.config.day(60))
        core.store.keepOpen(setOf("phone"), setOf("phone", "messages"))
        assertEquals(setOf("phone", "messages"), core.config.apps(Config.ESSENTIALS))
        assertEquals(setOf("phone", "messages"), core.data.configs.wanted().apps(Config.ESSENTIALS))
        // Messages can be taken out and stays out, the phone comes back.
        core.change(core.data.configs.wanted().change(Config.ESSENTIALS) { it.copy(apps = emptySet()) })
        core.store.keepOpen(setOf("phone"), setOf("phone", "messages"))
        assertEquals(setOf("phone"), core.config.apps(Config.ESSENTIALS))
        assertEquals(core.data, reopened())
    }

    @Test fun `an app that is new on the phone can be kept open at once, but not one that came back`() {
        val rest = testConfig().let { it.copy(groups = it.groups + Group("rest", "The rest", emptySet(), kind = Group.Kind.Everything), focusCloses = it.focusCloses + "rest") }
        val store = testCore(time, rest).store
        store.keepOpen(setOf("phone"), emptySet())
        store.addUses(listOf(Use("back", Span(at(9, 0, day = 20), at(9, 5, day = 20)))))
        val core = Core(store, Clock(time, null) {}) { app -> if (app == "old") at(9, 0, day = 1) else at(9, 0) }
        core.change(core.config.change(Config.ESSENTIALS) { it.copy(apps = it.apps + setOf("new", "old", "back", LOOPS)) })
        assertEquals(setOf("phone", "new"), core.config.apps(Config.ESSENTIALS))
    }

    private fun Config.day(minutes: Int) = limited(groups[0], 5 * MINUTE to 5 * MINUTE, null, minutes * MINUTE)

    @Test fun `every kind of limit survives being saved`() {
        val social = testConfig().groups[0]
        val config = testConfig().limited(social, 5 * MINUTE to 5 * MINUTE, 15 * MINUTE to 60 * MINUTE, 45 * MINUTE)
        assertEquals(config, configFromJson(config.toJson()))
    }

    @Test fun `the first version's file still opens, with nothing lost`() {
        val path = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE used (id TEXT PRIMARY KEY, device TEXT NOT NULL, app TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE session (id TEXT PRIMARY KEY, device TEXT NOT NULL, task TEXT, start INTEGER NOT NULL, stop INTEGER)")
            db.execSQL("CREATE TABLE run (id TEXT PRIMARY KEY, device TEXT NOT NULL, session TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER)")
            db.execSQL("CREATE TABLE pass (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE task (id TEXT PRIMARY KEY, device TEXT NOT NULL, title TEXT NOT NULL, next TEXT NOT NULL, minutes INTEGER NOT NULL, goal TEXT, place INTEGER NOT NULL, done INTEGER)")
            db.execSQL("CREATE TABLE config (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, body TEXT NOT NULL)")
            db.execSQL("CREATE TABLE note (name TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execSQL("INSERT INTO used VALUES ('u', 'd', '$LOOPS', ${at(9, 0)}, ${at(9, 5)})")
            db.execSQL("INSERT INTO task VALUES ('t', 'd', 'LeetCode', 'Problem 167', 10, NULL, 1, NULL)")
            db.execSQL("INSERT INTO config VALUES ('c', 'd', 0, ?)", arrayOf(FIRST_VERSION))
            db.version = 1
        }
        val core = testCore(time, config = null, name = "old.db")
        assertEquals(testConfig(gate = true), core.config)
        assertEquals(5 * MINUTE, core.data.history.uses.single().span.length)
        assertEquals("LeetCode", core.data.tasks.single().title)
        core.store.stopped(LOOPS, core.clock.now())
        assertEquals(1, testCore(time, config = null, name = "old.db").data.stops.size)
        core.closeNow(listOf(Config.SOCIAL), 0)
        assertEquals(core.data.history.shuts, testCore(time, config = null, name = "old.db").data.history.shuts)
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

    @Test fun `what was closed for a while stays closed, also without its group`() {
        // The group is from today, so it can be deleted at once.
        val core = testCore(time, testConfig().without(Config.SOCIAL), "test.db")
        core.change(testConfig())
        time.pass(MINUTE)
        core.closeNow(listOf(Config.SOCIAL), 0)
        val until = core.clock.now() + 30 * MINUTE
        time.pass(MINUTE)
        core.change(core.config.without(Config.SOCIAL))
        assertNull(core.config.find(Config.SOCIAL))
        for (one in listOf(core, testCore(time, config = null, name = "test.db"))) assertEquals(Reason.Shut(until), one.status(LOOPS)!!.closed)
        assertTrue(core.usePass())
        assertNull(core.status(LOOPS)!!.closed)
        time.pass(30 * MINUTE)
        assertNull(core.status(LOOPS))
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

/** Settings exactly as v0.1.0 wrote them. */
private const val FIRST_VERSION = """{"groups":[{"id":"social","name":"Social","apps":["app.chirp","app.loops"]}],""" +
    """"limits":[{"id":"social-visit","counts":"social","closes":"social","allow":300000,"away":300000},""" +
    """{"id":"social-day","counts":"social","closes":"social","allow":2700000}],""" +
    """"gate":{"on":true,"closes":"social","focus":600000,"early":7200000},"passes":{"perWeek":2,"length":300000},""" +
    """"focusCloses":["social"],"focusLength":600000,"dayStartHour":4}"""
