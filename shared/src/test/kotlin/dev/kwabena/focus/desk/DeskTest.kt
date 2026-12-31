package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.Reason
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

private const val KEY = "a key that is only for tests, and long enough"

class DeskTest {
    private var time = at(10, 0)

    private val paper = Paper()
    private fun desk(paper: Disk = this.paper, vararg fixed: String = arrayOf("mac:finder")) = Desk(paper, Pretend(fixed.toSet()) { time })

    private fun Desk.pick(vararg apps: String) = change(wanted.change(Config.SOCIAL) { it.copy(apps = apps.toSet()) }.let { it.copy(gate = it.gate.copy(on = false)) })
    private fun Desk.use(app: String, minutes: Int) {
        val key = startUse(app, now())
        repeat(minutes) { time += MINUTE; extendUse(key, now()) }
        endUse(key, now())
    }

    @Test fun `an app from before the evening does not turn it off`() {
        val desk = desk()
        desk.join("https://goose.example", "here", "t")
        desk.pick(LOOPS)
        desk.change(desk.wanted.copy(night = Night(true, setOf(Config.SOCIAL), 9 * HOUR)))
        assertTrue(desk.status(LOOPS, time)!!.closed is Reason.Night)
        // It takes over all of the settings but that, changes something, and sends them.
        val body = Json.write(mapOf("list" to listOf(Dated(at(4, 0), desk.config), Dated(time, desk.wanted)).map { mapOf("from" to it.from, "config" to it.config.copy(night = null, focusLength = 25 * MINUTE).toBody()) }))
        desk.answer("""{"now":1,"seq":2,"more":false,"refused":[],"rows":[{"kind":"config","id":"config","at":1,"seq":2,"body":$body}]}""")
        assertEquals(25 * MINUTE, desk.wanted.focusLength)
        assertTrue(desk.status(LOOPS, time)!!.closed is Reason.Night)
        // And the others hear of it again.
        assertTrue("\"night\"" in desk.ask())
    }

    @Test fun `everything is there after a restart`() {
        val desk = desk()
        desk.pick(LOOPS)
        desk.addTask("LeetCode")
        desk.addTask("Kitchen")
        desk.doFirst(desk.tasks[1].id)
        desk.use(LOOPS, 3)
        desk.startFocus(desk.tasks[0].id)
        time += 4 * MINUTE
        desk.pauseFocus()
        time += MINUTE
        desk.resumeFocus()
        val again = desk()
        assertEquals(desk.history(), again.history())
        assertEquals(desk.tasks, again.tasks)
        assertEquals(listOf("Kitchen", "LeetCode"), again.tasks.map { it.title })
        assertEquals(desk.wanted, again.wanted)
        assertEquals(1, again.edits.size)
        time += 2 * MINUTE
        assertEquals(6 * MINUTE, again.session!!.done(time))
        assertEquals(Reason.Focus, again.status(LOOPS, time)!!.closed)
        again.startRest()
        assertEquals(5 * MINUTE, desk().rest!!.left(time))
        time += 9 * MINUTE
        assertTrue(desk().rest!!.open)
        desk().endRest()
        assertNull(desk().rest)
    }

    @Test fun `limits work like on the phone`() {
        val desk = desk()
        desk.pick(LOOPS)
        desk.use(LOOPS, 5)
        assertEquals(Reason.Break(time + 5 * MINUTE), desk.status(LOOPS, time)!!.closed)
        assertTrue(desk.usePass())
        assertNull(desk.status(LOOPS, time)!!.closed)
        desk.startFocus(null)
        assertFalse(desk.usePass())
        assertEquals(Reason.Focus, desk.status(LOOPS, time)!!.closed)
        assertEquals(1, desk.passesLeft)
        // Finder can be put in a group and still never closes.
        desk.pick(LOOPS, "mac:finder")
        assertNull(desk.status("mac:finder", time))
    }

    @Test fun `looser changes wait until four`() {
        val desk = desk()
        desk.pick(LOOPS)
        time = at(9, 0, day = 23)
        desk.pick()
        assertEquals(setOf(LOOPS), desk.config.apps(Config.SOCIAL))
        assertTrue(desk.waiting)
        time = at(4, 0, day = 24)
        assertEquals(emptySet<String>(), desk.config.apps(Config.SOCIAL))
    }

    @Test fun `old use is on disk and no longer in the way`() {
        val desk = desk()
        desk.use(LOOPS, 5)
        time += 20L * 24 * 60 * MINUTE
        desk.addTask("Something")
        assertTrue(desk.history().uses.isEmpty())
        assertTrue(desk().history().uses.isEmpty())
        assertEquals(1, paper.kept.keys.count { it.startsWith("used") })
    }

    // With the real server. scripts/local.sh start, or SHARE_AT set to where it is.

    private val server = System.getenv("SHARE_AT").orEmpty()

    private fun post(path: String, body: String, token: String? = null, method: String = "POST"): String =
        (URL(server + path).openConnection() as HttpURLConnection).run {
            requestMethod = method
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (method == "POST") { doOutput = true; outputStream.use { it.write(body.toByteArray()) } }
            check(responseCode < 300) { "$path $responseCode ${errorStream?.readBytes()?.decodeToString()}" }
            inputStream.readBytes().decodeToString()
        }

    private fun Desk.join(kind: String) = Json.body(post("/join", Json.write(mapOf("name" to kind, "kind" to kind, "key" to KEY)))).let { join(server, it.text("device"), it.text("token")) }
    private fun Desk.sync() { while (home != null && answer(post("/sync", ask(), home!!.token))) Unit }

    @Test fun `it says when the server did not take something`() {
        val desk = desk(Paper())
        desk.join("https://goose.example", "here", "t")
        fun answer(refused: String) { desk.ask(); desk.answer("""{"now":1,"seq":1,"more":false,"rows":[],"refused":[$refused]}""") }
        // Somebody else was quicker, which sorts itself out.
        answer("""{"kind":"config","id":"config","why":"changed"}""")
        assertNull(desk.stuck)
        answer("""{"kind":"config","id":"config","why":"bad"}""")
        assertTrue(desk.stuck!!, "limits" in desk.stuck!!)
        answer("""{"kind":"used","id":"1","why":"clock"}""")
        assertTrue(desk.stuck!!, "clock" in desk.stuck!!)
        answer("")
        assertNull(desk.stuck)
        // Too large to send, so only the rest goes.
        desk.change(desk.wanted.copy(groups = desk.wanted.groups + Group("big", "Big", (0 until 3_000).map { "with.a.long.name.".repeat(26) + it }.toSet())))
        assertFalse("\"kind\":\"config\"" in desk.ask())
        answer("")
        assertNotNull(desk.stuck)
        desk.change(desk.wanted.without("big"))
        assertTrue("\"kind\":\"config\"" in desk.ask())
        answer("")
        assertNull(desk.stuck)
    }

    @Test fun `two of them share everything`() {
        assumeTrue(server.isNotEmpty())
        // The server knows the real time, and so do these.
        time = System.currentTimeMillis() - 60 * MINUTE
        val (a, b) = desk(Paper()) to desk(Paper(), "phone")
        a.pick(LOOPS)
        a.use(LOOPS, 2)
        a.join("mac"); a.sync()
        b.join("phone"); b.sync(); a.sync()
        assertEquals(setOf(LOOPS), b.config.apps(Config.SOCIAL))
        // Each keeps its own open, and both know.
        assertEquals(setOf("mac:finder", "phone"), a.config.apps(Config.ESSENTIALS))
        assertEquals(a.wanted, b.wanted)

        b.use(LOOPS, 3); b.sync(); a.sync()
        assertTrue(a.status(LOOPS, time)!!.closed is Reason.Break)
        assertEquals(a.history(), b.history())

        a.addTask("LeetCode"); a.startFocus(a.tasks[0].id); a.sync(); b.sync()
        assertEquals("LeetCode", b.tasks.single().title)
        time += 10 * MINUTE
        b.stopFocus(); b.finishTask(b.tasks[0].id, true); b.sync(); a.sync()
        assertNull(a.session)
        assertEquals(a.history().sessions, b.history().sessions)
        assertEquals(time, a.tasks.single().doneAt)

        // The same break on both, that either of them ends.
        time += MINUTE
        a.startFocus(null); time += MINUTE; a.sync(); b.sync()
        b.startRest(); b.sync(); a.sync()
        assertNull(a.session)
        assertEquals(b.rest, a.rest)
        assertEquals(5 * MINUTE, a.rest!!.left(time))
        time += 6 * MINUTE
        assertEquals(0L, a.rest!!.left(time))
        a.endRest(); a.sync(); b.sync()
        assertNull(b.rest)
        assertEquals(a.history(), b.history())
        b.startRest(); b.sync(); a.sync(); time += MINUTE
        a.startFocus(null); a.sync(); b.sync()
        assertNull(b.rest)
        assertTrue(b.session!!.running)
        a.stopFocus(); a.sync(); b.sync()
        assertNull(b.rest)

        // Both change the settings before either hears of it.
        a.change(a.wanted.change(Config.SOCIAL) { it.copy(apps = it.apps + "mac:chess") })
        b.change(b.wanted.copy(groups = b.wanted.groups + Group("new", "New", setOf("tube"))))
        a.sync(); b.sync(); a.sync()
        assertEquals(a.wanted, b.wanted)
        assertEquals(setOf(LOOPS, "mac:chess"), a.wanted.apps(Config.SOCIAL))
        assertEquals("New", a.wanted.find("new")!!.name)

        a.offer(mapOf("mac:chess" to About("Chess", "0".repeat(64)))); a.sync(); b.sync()
        assertEquals(listOf("mac:chess" to "Chess"), b.elsewhere().map { it.app to it.name })
        a.devices(post("/devices", "", a.home!!.token, "GET"))
        assertEquals(1, a.home!!.others.size)
        a.remove(a.home!!.others[0].id)
        for (device in a.due()) { post("/devices/$device", "", a.home!!.token, "DELETE"); a.removed(device) }
        assertTrue(a.home!!.others.isEmpty())

        // What happened offline is sent after a restart.
        val c = desk()
        c.join("mac"); c.sync()
        c.addTask("Written offline")
        val again = desk()
        assertEquals(c.home, again.home)
        again.sync(); a.sync()
        assertTrue(a.tasks.any { it.title == "Written offline" })
        assertTrue(paper.kept.keys.none { it.startsWith("unsent") })
    }

    @Test fun `many changes on one device reach the other`() {
        assumeTrue(server.isNotEmpty())
        time = System.currentTimeMillis() - 60 * MINUTE
        val (a, b) = desk(Paper()) to desk(Paper(), "phone")
        a.pick(LOOPS)
        a.join("mac"); a.sync(); b.join("phone"); b.sync(); a.sync()
        val apps = (1..30).map { "com.example.some.company.app$it" }
        for (n in 1..60) {
            time += 20_000
            b.change(b.wanted.change(Config.SOCIAL) { it.copy(name = "Social $n", apps = if (n % 2 == 0) apps.take(20).toSet() else apps.toSet()) })
        }
        b.sync(); a.sync(); b.sync()
        assertEquals("Social 60", a.wanted.find(Config.SOCIAL)!!.name)
        assertEquals(b.wanted, a.wanted)
        assertEquals(b.config, a.config)
    }

    @Test fun `whatever is changed offline, both end up the same`() {
        assumeTrue(server.isNotEmpty())
        time = System.currentTimeMillis() - 60 * MINUTE
        val both = listOf(desk(Paper()), desk(Paper(), "phone"))
        both[0].pick(LOOPS)
        both[0].join("mac"); both[0].sync(); both[1].join("phone"); both[1].sync(); both[0].sync()
        val random = kotlin.random.Random(4)
        val apps = (1..12).map { "app$it" }
        repeat(150) { round ->
            repeat(random.nextInt(4)) {
                val one = both.random(random)
                time += random.nextLong(1, 8_000)
                val groups = one.wanted.groups
                val group = groups.random(random)
                val some = apps.shuffled(random).take(random.nextInt(5)).toSet()
                one.change(when (random.nextInt(6)) {
                    0 -> one.wanted.change(group.id) { it.copy(name = "name $round") }
                    1 -> one.wanted.change(group.id) { it.copy(apps = some) }
                    2 -> if (groups.size > 5) one.wanted.without(group.id) else one.wanted.copy(groups = groups + Group("g$round", "New", some, kind = Group.Kind.entries.random(random)))
                    3 -> one.wanted.change(group.id) { it.copy(kind = Group.Kind.entries.random(random)) }
                    4 -> one.wanted.change(group.id) { it.copy(groups = one.wanted.canHold(group.id).map { other -> other.id }.shuffled(random).take(1).toSet()) }
                    else -> one.wanted.limited(group, null, 15 * MINUTE to 60 * MINUTE, random.nextLong(5, 60) * MINUTE)
                })
            }
            // Not Social, because the server is the same for the next test, and nothing opens a group early.
            if (random.nextInt(6) == 0) both.random(random).run { shut(listOf(wanted.groups.filter { it.id != Config.SOCIAL }.random(random).id), time + random.nextLong(1, 40) * MINUTE) }
            for (one in both.shuffled(random)) if (random.nextBoolean()) one.sync()
            if (round % 5 == 4) {
                repeat(2) { both.forEach { it.sync() } }
                assertEquals("round $round", both[0].wanted, both[1].wanted)
                assertEquals("round $round", both[0].config, both[1].config)
                assertEquals("round $round", both[0].history().shuts.toSet(), both[1].history().shuts.toSet())
                for (app in apps) assertEquals("round $round", both[0].status(app, time), both[1].status(app, time))
            }
        }
    }
}
