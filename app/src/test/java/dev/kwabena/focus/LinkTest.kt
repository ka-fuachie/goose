package dev.kwabena.focus

import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.share.Invite
import dev.kwabena.focus.share.Link
import dev.kwabena.focus.share.Wire
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val KEY = "a key that is only for tests, and long enough"

/** Two phones and the real server. Set SHARE_SERVER to the server folder, after npm ci there. */
@RunWith(RobolectricTestRunner::class)
class LinkTest {
    private val time = FakeTime()
    private val thread = Executors.newSingleThreadExecutor()
    private val main = thread.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + main)
    private lateinit var kept: File
    private lateinit var address: String
    private var port = 0

    @Before fun start() {
        val folder = System.getenv("SHARE_SERVER").orEmpty()
        assumeTrue("no server to test with", folder.isNotEmpty())
        port = ServerSocket(0).use { it.localPort }
        address = "http://127.0.0.1:$port"
        kept = File.createTempFile("server", "").apply { delete(); mkdirs() }
        serve(folder)
    }

    private fun serve(folder: String = System.getenv("SHARE_SERVER").orEmpty(), more: String = "") {
        // In a group of its own, because it starts others.
        val command = "echo \$\$ > '$kept/pid'; exec node node_modules/wrangler/bin/wrangler.js dev --ip 127.0.0.1 --port $port --inspector-port 0 --persist-to '$kept' --var 'KEY:$KEY' $more"
        ProcessBuilder("setsid", "bash", "-c", command).directory(File(folder)).redirectErrorStream(true).redirectOutput(File(kept, "log")).start()
        val up = (1..120).any { _ ->
            Thread.sleep(500)
            runCatching { (URL(address).openConnection() as HttpURLConnection).responseCode == 200 }.getOrDefault(false)
        }
        assertTrue(File(kept, "log").readText(), up)
    }

    @After fun stop() {
        scope.cancel()
        if (::kept.isInitialized) kill()
        thread.shutdown()
    }

    private fun kill() {
        ProcessBuilder("kill", "-9", "--", "-" + File(kept, "pid").readText().trim()).start().waitFor()
    }

    private inner class Phone(val core: Core) {
        val link = Link(core, Wire(), null, scope).also { it.start() }
        val data get() = core.data
        val store get() = core.store
        suspend fun join(how: String = "key", secret: String = KEY) = apply { assertNull(link.join(Invite(address, how, secret), "Phone")) }
    }

    private fun phone(config: Config? = testConfig(), name: String? = null): Phone {
        val clock = Clock(time, null) {}
        val store = Store(context, clock.now(), name, { it.run() }, { it.run() })
        if (config != null) store.reset(config)
        return Phone(Core(store, clock))
    }

    /** Runs where the app's main thread would be. */
    private fun test(work: suspend () -> Unit) = runBlocking { withContext(main) { work() } }

    private suspend fun soon(what: String, check: () -> Boolean) {
        repeat(200) {
            if (check()) return
            delay(50)
        }
        throw AssertionError("not in time: $what")
    }

    private suspend fun together(): Pair<Phone, Phone> {
        val (a, b) = phone().join() to phone().join()
        soon("both are up to date") { a.link.status.value == Link.Status.Live && b.link.status.value == Link.Status.Live && a.core.unshared() == null && b.core.unshared() == null }
        return a to b
    }

    @Test fun `it says when the server does not take the settings`() = test {
        val (a, b) = together()
        assertNull(a.link.stuck.value)
        // More than it takes, which nobody picks by hand.
        val social = a.core.config.find(Config.SOCIAL)!!
        a.core.change(a.core.config.copy(groups = a.core.config.groups + Group("big", "Big", (0 until 3_000).map { "an.app." + "with.a.long.name.".repeat(26) + it }.toSet())))
        soon("a says so") { a.link.stuck.value != null }
        // The rest goes on.
        assertEquals(Link.Status.Live, a.link.status.value)
        a.store.addTask("LeetCode", 10, "")
        soon("b has the task") { b.data.tasks.any { it.title == "LeetCode" } }
        assertNull(b.link.stuck.value)
        a.core.change(a.core.data.configs.wanted().without("big"))
        soon("and stops") { a.link.stuck.value == null && a.core.unshared() == null }
        assertEquals(social, b.core.config.find(Config.SOCIAL))
    }

    @Test fun `time on one closes the other, also from before it joined`() = test {
        val a = phone()
        a.store.addUses(listOf(Use(LOOPS, Span(time.wall - 4 * MINUTE, time.wall - MINUTE))))
        a.join()
        val b = phone().join()
        soon("the earlier use") { b.data.history.uses.size == 1 }
        assertNull(b.core.status(CHIRP)!!.closed)

        val key = a.store.startUse(CHIRP, a.core.clock.now())
        time.pass(2 * MINUTE)
        a.store.endUse(key, a.core.clock.now())
        soon("the later one") { b.core.status(LOOPS)!!.closed is Reason.Break }
        assertEquals(a.core.status(LOOPS)!!.closed, b.core.status(LOOPS)!!.closed)
    }

    @Test fun `a version that is too old says so, keeps its limits and catches up later`() = test {
        val (a, b) = together()
        kill()
        serve(more = "--var OLDEST:99")
        a.store.addUses(listOf(Use(LOOPS, Span(time.wall - 6 * MINUTE, time.wall - MINUTE))))
        soon("both know") { a.data.home?.old != null && b.data.home?.old != null }
        assertEquals(time.wall, a.data.home?.old)
        assertTrue(a.core.status(LOOPS)!!.closed is Reason.Break)
        assertNull(b.core.status(LOOPS)!!.closed)
        assertEquals("This Goose is too old for your server. Update it first.", phone().link.join(Invite(address, "key", KEY), "Third"))
        kill()
        serve()
        // An update starts the app again, and so does something new here.
        a.store.addTask("One"); b.store.addTask("Two")
        soon("all is well again") { a.data.home?.old == null && b.data.home?.old == null && b.core.status(LOOPS)!!.closed is Reason.Break }
    }

    @Test fun `use goes on being counted while something else comes in`() = test {
        val (a, b) = together()
        val key = a.store.startUse(LOOPS, a.core.clock.now())
        for (round in 1..5) {
            time.pass(20_000)
            a.store.extendUse(key, a.core.clock.now())
            b.store.addTask("Task $round")
            soon("task $round") { a.data.tasks.size == round }
        }
        a.store.endUse(key, a.core.clock.now())
        assertEquals(listOf(100_000L), a.data.history.uses.map { it.span.length })
        soon("the whole use") { b.data.history.uses.map { it.span.length } == listOf(100_000L) }
    }

    @Test fun `focus closes both, and can be stopped on the other`() = test {
        val (a, b) = together()
        val task = a.store.addTask("LeetCode")
        a.store.startFocus(task.id, a.core.clock.now())
        soon("focus") { b.core.status(LOOPS)!!.closed == Reason.Focus }
        assertEquals(task.id, b.data.history.session!!.task)
        time.pass(10 * MINUTE)
        b.store.stopFocus(b.core.clock.now())
        soon("the end of it") { a.data.history.session == null }
        assertEquals(10 * MINUTE, a.data.history.sessions.single().done(a.core.clock.now()))
        assertEquals(a.data.history.sessions, b.data.history.sessions)
    }

    @Test fun `a break is the same on both, and either of them ends it`() = test {
        val (a, b) = together()
        fun Phone.rest() = core.rules.rest(core.config, data.history, core.clock.now())
        a.store.startFocus(null, a.core.clock.now())
        time.pass(10 * MINUTE)
        a.core.startRest()
        soon("the break") { b.rest() != null && b.data.history.session == null }
        assertEquals(a.rest(), b.rest())
        assertNull(b.core.status(LOOPS)!!.closed)
        time.pass(6 * MINUTE)
        assertEquals(0L, b.rest()!!.left(b.core.clock.now()))
        b.store.endRest(b.core.clock.now())
        soon("the end of it") { a.rest() == null }
        a.core.startRest()
        soon("the next one") { b.rest() != null }
        time.pass(MINUTE)
        b.store.startFocus(null, b.core.clock.now())
        soon("focus again") { a.data.history.session?.running == true && a.rest() == null }
        assertEquals(Reason.Focus, a.core.status(LOOPS)!!.closed)
        soon("the same history") { a.data.history.rests == b.data.history.rests }
    }

    @Test fun `passes are shared`() = test {
        val (a, b) = together()
        assertTrue(a.core.usePass())
        soon("the pass") { b.core.status(LOOPS)!!.passUntil != null }
        assertEquals(1, b.core.rules.passesLeft(b.core.config, b.data.history, b.core.clock.now()))
    }

    @Test fun `closing a group closes it on the other, and nothing there opens it`() = test {
        val (a, b) = together()
        a.core.closeNow(listOf(Config.SOCIAL), 1)
        soon("that it is closed") { b.core.status(LOOPS)?.closed is Reason.Shut }
        assertEquals(a.data.history.shuts, b.data.history.shuts)
        b.core.change(b.core.config.without(Config.SOCIAL))
        soon("the change") { a.data.configs.wanted().find(Config.SOCIAL) == null }
        for (one in listOf(a, b)) assertTrue(one.core.status(LOOPS)?.closed is Reason.Shut)
    }

    @Test fun `a change to the settings arrives, and what is looser waits on both`() = test {
        val (a, b) = together()
        a.core.change(a.core.config.change(Config.SOCIAL) { it.copy(apps = setOf(LOOPS, MAPS)) })
        soon("the change") { b.data.configs.wanted().apps(Config.SOCIAL) == setOf(LOOPS, MAPS) }
        // Taking Chirp out is looser.
        assertEquals(setOf(LOOPS, CHIRP, MAPS), b.core.config.apps(Config.SOCIAL))
        assertEquals(setOf(LOOPS, MAPS), b.data.configs.at(at(4, 0, day = 23)).apps(Config.SOCIAL))
        soon("what was changed") { b.data.edits.size == 1 }
    }

    @Test fun `settings changed on both while apart are put together`() = test {
        val (a, b) = together()
        a.link.awake(false)
        b.link.awake(false)
        delay(1_500)
        a.core.change(a.core.config.change(Config.SOCIAL) { it.copy(apps = it.apps + MAPS) })
        b.core.change(b.core.config.copy(groups = b.core.config.groups + Group("new", "New", setOf("tube"))))
        a.link.awake(true)
        soon("the first one") { a.core.unshared() == null }
        b.link.awake(true)
        soon("both changes on both") { listOf(a, b).all { MAPS in it.core.config.apps(Config.SOCIAL) && it.core.config.find("new") != null && it.core.unshared() == null } }
        assertEquals(a.data.configs.wanted(), b.data.configs.wanted())
    }

    @Test fun `a new phone takes over the settings, and one with its own adds them`() = test {
        val a = phone(testConfig().change(Config.SOCIAL) { it.copy(apps = setOf(LOOPS)) }).join()
        soon("the first") { a.core.unshared() == null }
        val fresh = phone(config = null).join()
        soon("the same settings") { fresh.core.unshared() == null && fresh.core.config.apps(Config.SOCIAL) == setOf(LOOPS) }
        val own = phone(testConfig().change(Config.SOCIAL) { it.copy(apps = setOf(CHIRP)) }).join()
        soon("both apps everywhere") { listOf(a, fresh, own).all { it.core.config.apps(Config.SOCIAL) == setOf(LOOPS, CHIRP) } }
    }

    @Test fun `tasks can be removed, and what was done offline is sent after a restart`() = test {
        val (a, b) = together()
        val gone = a.store.addTask("Gone")
        soon("the task") { b.data.tasks.size == 1 }
        time.pass(1_000)
        b.store.removeTask(gone.id)
        soon("without it") { a.data.tasks.isEmpty() }

        val c = phone(name = "restart.db").join()
        soon("the third") { c.link.status.value == Link.Status.Live }
        c.link.awake(false)
        delay(1_500)
        c.store.addTask("Written offline")
        val again = phone(config = null, name = "restart.db")
        assertEquals(c.data.home?.token, again.data.home?.token)
        soon("the task from offline") { a.data.tasks.map { it.title } == listOf("Written offline") }
    }

    @Test fun `a code lets another one in, and one that joined today can leave at once`() = test {
        val a = phone().join()
        soon("the first") { a.link.status.value == Link.Status.Live }
        val (code, _) = a.link.code()!!
        val b = phone().join("code", code)
        assertNotNull(b.link.join(Invite(address, "code", code), "Again"))
        a.store.addUses(listOf(Use(LOOPS, Span(time.wall - 4 * MINUTE, time.wall - MINUTE))))
        soon("the use") { b.data.history.uses.size == 1 }
        a.link.lookAgain()
        assertEquals(1, a.data.home!!.others.size)

        a.link.remove(a.data.home!!.others.single().id)
        soon("it is out") { b.data.home == null }
        // It keeps what it knew, so leaving gives nothing back.
        assertEquals(1, b.data.history.uses.size)
        soon("the list is shorter") { a.data.home!!.others.isEmpty() }
    }

    @Test fun `leaving later waits until four`() = test {
        val a = phone().join()
        soon("the first") { a.link.status.value == Link.Status.Live }
        a.store.changeHome { it.copy(joined = it.joined - 48 * 60 * MINUTE) }
        a.link.remove(a.data.home!!.device)
        delay(500)
        assertEquals(at(4, 0, day = 23), a.data.home!!.leaving.values.single())
        time.pass(at(4, 1, day = 23) - time.wall)
        a.store.addTask("Something to send")
        soon("it is out") { a.data.home == null }
    }

    @Test fun `it catches up when the server comes back`() = test {
        val a = phone().join()
        soon("the first") { a.link.status.value == Link.Status.Live }
        kill()
        a.store.addTask("While it was gone")
        soon("it notices") { a.link.status.value == Link.Status.Offline }
        assertEquals("${address.substringAfter("://")} did not answer.", phone().link.join(Invite(address, "key", KEY), "Phone"))
    }

    @Test fun `an answer about an app counts on the other phone at once`() = test {
        val counting = testConfig().limited(Group("all", "Counting", emptySet(), kind = Group.Kind.Everything), null, 15 * MINUTE to 60 * MINUTE, null)
        val a = phone(counting).join()
        val b = phone().join()
        val apps = listOf("docs", "mail", "code")
        soon("both have the group") { a.core.unsorted(apps).size == 3 && b.core.unsorted(apps).size == 3 }
        a.core.answer(setOf("docs"), Answer.Count)
        a.core.answer(setOf("mail"), Answer.Leave)
        soon("the answers are there") { b.core.unsorted(apps) == setOf("code") }
        assertNotNull(b.core.status("docs"))
        assertNull(b.core.status("mail"))
        // Both say something at the same time.
        a.core.answer(setOf("code"), Answer.Leave)
        b.core.answer(setOf("chat"), Answer.Leave)
        soon("both answers are on both") { listOf(a, b).all { it.core.status("code") == null && it.core.status("chat") == null } }
    }
}
