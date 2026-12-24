package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Zone
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

private const val LOOPS = "loops"

/** Tuesday 22 December 2026 unless another day is given. */
private fun at(hour: Int, minute: Int, day: Int = 22) = LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

private const val KEY = "a key that is only for tests, and long enough"

class DeskTest {
    private var time = at(10, 0)

    private class Paper : Disk {
        val kept = LinkedHashMap<String, Pair<Long, String>>()
        override fun read(from: Long) = kept.filterValues { it.first == 0L || it.first >= from }.mapValues { it.value.second }
        override fun one(key: String) = kept[key]?.second
        override fun write(key: String, at: Long, value: String?) { if (value == null) kept -= key else kept[key] = at to value }
    }

    private val paper = Paper()
    private fun desk(paper: Disk = this.paper, vararg fixed: String = arrayOf("mac:finder")) = Desk(paper, object : Computer {
        override fun now() = time
        override val zone = Zone { 0 }
        override fun newId() = UUID.randomUUID().toString()
        override val fixed = fixed.toSet()
    })

    private fun Desk.pick(vararg apps: String) = change(wanted.change(Config.SOCIAL) { it.copy(apps = apps.toSet()) }.let { it.copy(gate = it.gate.copy(on = false)) })
    private fun Desk.use(app: String, minutes: Int) {
        val key = startUse(app, now())
        repeat(minutes) { time += MINUTE; extendUse(key, now()) }
        endUse(key, now())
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

        // Both change the settings before either hears of it.
        a.change(a.wanted.change(Config.SOCIAL) { it.copy(apps = it.apps + "mac:chess") })
        b.change(b.wanted.copy(groups = b.wanted.groups + Group("new", "New", setOf("tube"))))
        a.sync(); b.sync(); a.sync()
        assertEquals(a.wanted, b.wanted)
        assertEquals(setOf(LOOPS, "mac:chess"), a.wanted.apps(Config.SOCIAL))
        assertEquals("New", a.wanted.find("new")!!.name)

        a.offer(mapOf("mac:chess" to ("Chess" to "0".repeat(64)))); a.sync(); b.sync()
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
}
