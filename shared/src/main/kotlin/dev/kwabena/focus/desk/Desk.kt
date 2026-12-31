package dev.kwabena.focus.desk

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.Pass
import dev.kwabena.focus.rules.Rest
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Session
import dev.kwabena.focus.rules.Shut
import dev.kwabena.focus.rules.Slack
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Status
import dev.kwabena.focus.rules.Stop
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.Zone
import dev.kwabena.focus.rules.answer
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.change
import dev.kwabena.focus.rules.keepNew
import dev.kwabena.focus.rules.keepShut
import dev.kwabena.focus.rules.known
import dev.kwabena.focus.rules.rebase
import dev.kwabena.focus.rules.recent
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.rules.unanswer
import dev.kwabena.focus.rules.unsorted
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.share.Server
import dev.kwabena.focus.share.Elsewhere
import dev.kwabena.focus.watch.Keeper
import dev.kwabena.focus.watch.LET_BE

/** Keeps text under a name. What it is told is on disk before the next thing it is told. */
interface Disk {
    /** Everything written with a [at][write] of 0, or of [from] and later. */
    fun read(from: Long): Map<String, String>
    fun one(key: String): String?
    /** Null takes it away. */
    fun write(key: String, at: Long, value: String?)
}

/** What the computer has to say for itself. */
interface Computer {
    fun now(): Long
    /** Not called zone, because everything in Objective-C already has one. */
    val local: Zone
    fun newId(): String
    /** Apps that are never closed here. */
    val fixed: Set<String>
}

/** Another device, or this one. */
data class Device(val id: String, val name: String, val kind: String, val seen: Long)

/** The server these limits are shared through. [Home.old] says since when it finds this version too old. */
data class Home(val server: String, val device: String, val token: String, val joined: Long, val devices: List<Device> = emptyList(), val leaving: Map<String, Long> = emptyMap(), val old: Long? = null) {
    val host get() = server.substringAfter("://")
    val others get() = devices.filter { it.id != device }
}

/** An app on this computer: what it is called, and the hash of its icon. */
data class About(val name: String, val icon: String?)

/** Lets one more device in, until then. */
data class Code(val code: String, val until: Long)

data class Agreed(val seq: Long, val list: List<Dated>)

/**
 * All that a Mac knows: the same rows the server passes around, and what follows from them. The phone does this in Store,
 * Core and Shared.kt. Used from one thread.
 */
class Desk(private val disk: Disk, private val computer: Computer) : Keeper {
    private class Row(val at: Long, val body: Body?)

    private val rows = KINDS.associateWith { LinkedHashMap<String, Row>() }
    /** What other devices do not know yet, by the order it happened in. */
    private val unsent = LinkedHashMap<String, Long>()
    private var count = 0L

    var home: Home? = null
        private set
    private var since = 0L
    private var agreed: Agreed? = null
    private var arrived: Agreed? = null
    private var configs = listOf(Dated(0, Config.first()))
    private var watchedAt: Long? = null

    /** Goes up with every change, so a screen knows when to look again. */
    var version = 0
        private set
    /** Goes up when something came in that can open or close an app, so the Mac can look at once and not only the next time. */
    var decided = 0
        private set
    /** Called when there is something for other devices. Use that keeps growing can wait a little. */
    var onNews: (soon: Boolean) -> Unit = {}

    val rules get() = Rules(computer.local, configs)
    override fun now() = computer.now()
    val zone get() = computer.local
    val config: Config get() = configs.at(now())
    val wanted: Config get() = configs.wanted()
    val waiting: Boolean get() = wanted != config

    init {
        for ((key, value) in disk.read(now() - LOOK_BACK)) {
            val (kind, id) = key.substringBefore(' ') to key.substringAfter(' ')
            val body = Json.body(value)
            when (kind) {
                "note" -> when (id) {
                    "home" -> home = homeFrom(body)
                    "since" -> since = body.time("seq")
                    "agreed" -> agreed = agreedFrom(body)
                    "arrived" -> arrived = agreedFrom(body)
                    "settings" -> configs = datedFrom(body)
                    "watched" -> watchedAt = body.time("at")
                }
                "unsent" -> unsent[id] = body.time("n")
                in rows -> rows.getValue(kind)[id] = Row(body.time("at"), body.inner("body"))
            }
        }
        // Copied first. On a Mac what a map gave out cannot be read any more once the map has changed, and Goose would stop here.
        val order = unsent.toList().sortedBy { it.second }
        unsent.clear()
        unsent += order
        count = unsent.values.maxOrNull() ?: 0
        keepOpen()
        settle()
    }

    // Rows

    private fun note(name: String, body: Body?) = disk.write("note $name", 0, body?.let(Json::write))

    private fun keep(kind: String, id: String, at: Long, body: Body?) {
        if (body == null) rows.getValue(kind).remove(id) else rows.getValue(kind)[id] = Row(at, body)
        // What is looked at for ever is written without a time.
        disk.write("$kind $id", if (kind == "task" || kind == "app") 0 else at, body?.let { Json.write(mapOf("at" to at, "body" to it)) })
        history = null
        version++
    }

    /** Keeps something that happened here, and notes that the others have to hear of it. */
    private fun put(kind: String, id: String, body: Body?, soon: Boolean = true) {
        val at = now()
        keep(kind, id, at, body)
        if (home == null) return
        mark("$kind $id", at)
        onNews(soon)
    }

    private fun mark(key: String, at: Long) {
        unsent -= key
        unsent[key] = ++count
        disk.write("unsent $key", 0, Json.write(mapOf("n" to count, "at" to at)))
    }

    private var history: History? = null

    /** What happened everywhere, as far back as the rules look. */
    fun history(): History = history ?: run {
        val from = now() - LOOK_BACK
        fun all(kind: String) = rows.getValue(kind).values.map { it.body!! }
        // Older ones stay on disk only.
        for (kind in listOf("used", "stop", "pass", "shut", "rest")) rows.getValue(kind).entries.removeAll { it.value.at < from }
        val runs = all("run").groupBy({ it.text("session") }, { Session.Run(it.time("start"), it.timeOrNull("stop")) })
        History(
            uses = all("used").map { Use(it.text("app"), Span(it.time("start"), it.time("stop"))) }.sortedBy { it.span.start },
            sessions = rows.getValue("session").map { (id, row) ->
                val start = row.body!!.time("start")
                Session(id, row.body["task"] as? String, runs[id]?.sortedBy { it.start } ?: listOf(Session.Run(start, start)), row.body.timeOrNull("stop"))
            }.filter { it.end == null || it.end!! > from }.sortedBy { it.start },
            passes = all("pass").map { Pass(it.time("start"), it.time("stop")) }.sortedBy { it.start },
            shuts = all("shut").map { Shut(it.text("group"), it.time("start"), it.time("stop")) }.sortedBy { it.start },
            rests = all("rest").map { rest(it) }.sortedBy { it.start },
        ).also { history = it }
    }

    private fun rest(body: Body) = (body.time("start") to body.time("stop")).let { (start, stop) -> Rest(start, stop, body.timeOrNull("length") ?: (stop - start)) }

    fun stops(): List<Stop> = rows.getValue("stop").values.map { Stop(it.body!!.text("app"), it.body.time("start")) }.sortedBy { it.time }

    val session: Session? get() = history().session

    // Watching

    override fun status(app: String, now: Long): Status? = rules.app(app, configs.at(now), history(), now)

    private val going = HashMap<Int, String>()
    private var next = 0

    override fun startUse(app: String, now: Long): Int {
        val key = next++
        going[key] = computer.newId()
        put("used", going.getValue(key), mapOf("app" to app, "start" to now, "stop" to now))
        return key
    }

    override fun extendUse(key: Int, now: Long) = extend(key, now, soon = false)

    private fun extend(key: Int, now: Long, soon: Boolean) {
        val id = going[key] ?: return
        val body = rows.getValue("used")[id]?.body ?: return
        put("used", id, body + ("stop" to maxOf(now, body.time("stop"))), soon)
    }

    override fun endUse(key: Int, now: Long) {
        extend(key, now, soon = true)
        going -= key
    }

    override fun stopped(app: String, now: Long) = put("stop", computer.newId(), mapOf("app" to app, "start" to now))

    override fun watched(now: Long) {
        watchedAt = now
        note("watched", mapOf("at" to now))
    }

    // Focus

    fun startFocus(task: String?) {
        stopFocus()
        endRest()
        val now = now()
        for ((id, row) in rows.getValue("pass").filter { it.value.body!!.time("stop") > now }) put("pass", id, row.body!! + ("stop" to maxOf(now, row.body.time("start"))))
        val id = computer.newId()
        put("session", id, mapOf("task" to task, "start" to now, "stop" to null))
        startRun(id, now)
    }

    private fun startRun(session: String, now: Long) = put("run", computer.newId(), mapOf("session" to session, "start" to now, "stop" to null))

    fun pauseFocus() {
        val session = session?.takeIf { it.running } ?: return
        for ((id, row) in rows.getValue("run").filter { it.value.body!!["session"] == session.id && it.value.body!!["stop"] == null }) {
            put("run", id, row.body!! + ("stop" to maxOf(now(), row.body.time("start"))))
        }
    }

    fun resumeFocus() = session?.takeIf { !it.running }?.let { startRun(it.id, now()) } ?: Unit

    fun stopFocus() {
        pauseFocus()
        val session = session ?: return
        put("session", session.id, rows.getValue("session").getValue(session.id).body!! + ("stop" to maxOf(now(), session.start)))
    }

    /** The break there is, also when its time is over. */
    val rest: Rest? get() = rules.rest(config, history(), now())

    /** Ends focus, which counts in full, and starts a break. */
    fun startRest() {
        stopFocus()
        endRest()
        val now = now()
        put("rest", computer.newId(), config.restLength.let { mapOf("start" to now, "stop" to now + it, "length" to it) })
    }

    fun endRest() {
        for ((id, row) in rows.getValue("rest").filter { rest(it.value.body!!).open }) put("rest", id, row.body!! + ("stop" to rest(row.body).ended(now()).end))
    }

    val passesLeft: Int get() = rules.passesLeft(config, history(), now())

    fun usePass(): Boolean {
        if (passesLeft == 0 || session?.running == true) return false
        now().let { put("pass", computer.newId(), mapOf("start" to it, "stop" to it + config.passes.length)) }
        return true
    }

    /** Closes [groups] until then. There is no way back, on this device or another. One that is closed for longer already stays that way. */
    fun shut(groups: List<String>, until: Long) {
        val now = now()
        for (group in groups) if (history().shut(now).none { it.group == group && it.end >= until }) put("shut", computer.newId(), mapOf("group" to group, "start" to now, "stop" to until))
    }

    // Tasks

    /** In order. What was done stays for the rest of the day. */
    val tasks: List<Task>
        get() {
            val today = rules.days(config).start(now())
            return rows.getValue("task").map { (id, row) ->
                val body = row.body!!
                Task(id, body.text("title"), body["next"] as? String ?: "", (body.timeOrNull("minutes") ?: 10).toInt(), body["goal"] as? String, (body.timeOrNull("place") ?: 0).toInt(), body.timeOrNull("done"))
            }.filter { it.doneAt == null || it.doneAt >= today }.sortedBy { it.place }
        }

    private fun save(task: Task) = put("task", task.id, mapOf(
        "title" to task.title, "next" to task.next, "minutes" to task.minutes.toLong(), "goal" to task.goal, "place" to task.place.toLong(), "done" to task.doneAt,
    ))

    fun addTask(title: String) {
        if (title.isNotBlank()) save(Task(computer.newId(), title.trim(), place = (tasks.maxOfOrNull { it.place } ?: 0) + 1))
    }

    private fun task(id: String, change: (Task) -> Task) = tasks.firstOrNull { it.id == id }?.let { save(change(it)) } ?: Unit
    fun nameTask(id: String, title: String, next: String) = task(id) { it.copy(title = title.trim().ifEmpty { it.title }, next = next.trim()) }
    fun finishTask(id: String, done: Boolean) = task(id) { it.copy(doneAt = if (done) now() else null) }
    fun doFirst(id: String) = task(id) { it.copy(place = (tasks.minOfOrNull { other -> other.place } ?: 0) - 1) }
    fun removeTask(id: String) = put("task", id, null)

    // Settings

    private fun slack(wanted: Config, now: Long) = Slack(configs.at(rules.days(config).start(now)))

    /** When the question about an app was closed without an answer. */
    private val letBe = HashMap<String, Long>()

    /** Whether nobody ever said anything about [app], and a group with everything in it has it. */
    fun unsorted(app: String): Boolean = unsorted(listOf(app)).isNotEmpty()
    fun unsorted(apps: Collection<String>): Set<String> = config.unsorted(wanted.unsorted(apps))

    override fun asks(app: String, now: Long): Boolean = unsorted(app) && now - (letBe[app] ?: Long.MIN_VALUE / 2) > LET_BE

    /** The question about [app] was closed. It is asked again the next time the app is opened. */
    fun letBe(app: String) { letBe[app] = now() }

    /** What somebody says about [apps]. It applies at once, but only to those that were never sorted, which it returns. */
    fun answer(apps: Set<String>, answer: Answer): Set<String> {
        val open = unsorted(apps)
        if (open.isNotEmpty()) change(wanted.answer(open, answer), Slack(answered = open))
        return open
    }

    /** Takes back what was just said about [apps]. */
    fun undo(apps: Set<String>) = change(wanted.unanswer(apps), Slack(undone = apps))

    /** What [change] would make of [wanted] today. */
    fun today(wanted: Config): Config = now().let { strictest(configs.at(it), wanted, slack(wanted, it)) }

    /** When [group] would open again, if [wanted] closes it on the spot because of what was used before. */
    fun closing(group: String, wanted: Config): Long? {
        fun closed(config: Config) = rules.group(group, config, history(), now()).closed
        return if (closed(config) == null) closed(today(wanted))?.until else null
    }

    /** Stricter parts apply now, looser ones the next day. */
    fun change(wanted: Config) = change(wanted, Slack())

    private fun change(wanted: Config, said: Slack) {
        val now = now()
        val before = this.wanted
        val later = rules.days(config).next(now)
        settings(configs.change(wanted, now, later, slack(wanted, now).copy(answered = said.answered, undone = said.undone)))
        if (before == wanted) return
        val stop = stops().lastOrNull()?.takeIf { now - it.time < HOUR / 2 }
        put("edit", computer.newId(), mapOf(
            "start" to now, "before" to Json.write(before.toBody()), "after" to Json.write(wanted.toBody()),
            "waits" to if (configs.last().from >= later) 1L else 0L, "closed" to stop?.app, "closed_at" to stop?.time,
        ))
    }

    private fun settings(list: List<Dated>) {
        if (list == configs) return
        configs = list
        note("settings", list.toBody())
        version++
        decided++
        if (home != null) onNews(true)
    }

    /** What is never closed on this computer goes in Essentials, in every version of the settings. */
    private fun keepOpen() = settings(configs.map { dated ->
        val config = dated.config
        dated.copy(config = if (config.find(Config.ESSENTIALS) == null) config.copy(groups = config.groups + Group(Config.ESSENTIALS, "Essentials", computer.fixed, kind = Group.Kind.Open))
        else config.change(Config.ESSENTIALS) { it.copy(apps = it.apps + computer.fixed) })
    })

    /** The settings, if the others do not have them, and the version they were made from. */
    private fun unshared(): Agreed? {
        val now = now()
        val mine = configs.recent(now)
        return if (home == null || arrived != null || agreed?.list?.recent(now) == mine) null else Agreed(agreed?.seq ?: 0, mine)
    }

    private fun List<Dated>.recent(now: Long) = recent(now, rules.days(config), history().shut(now))

    private fun settle() {
        val theirs = arrived ?: return
        val given = theirs.list.keepNew(configs).keepShut(configs, history().shut(now()))
        val now = now()
        val mine = configs.recent(now)
        val before = agreed
        val changed = when {
            theirs.list.recent(now) == mine -> false
            before != null -> before.list.recent(now) != mine
            else -> rows.getValue("edit").isNotEmpty()
        }
        // What was answered here a moment ago goes on being so.
        val answered = config.known()
        val both = if (changed) rebase(before?.list?.wanted() ?: Config.first(), mine.wanted(), given.wanted()) else given.wanted()
        val list = if (both == given.wanted()) given else given.change(both, now, rules.days(both).next(now), slack(both, now).copy(answered = answered))
        agreed = theirs
        arrived = null
        settings(list)
        note("agreed", theirs.toBody())
        note("arrived", null)
        keepOpen()
    }

    // Sharing

    fun join(server: String, device: String, token: String) {
        leave()
        home(Home(server, device, token, now()))
        for (kind in KINDS - "app") rows.getValue(kind).forEach { (id, row) -> mark("$kind $id", row.at) }
        onNews(true)
    }

    /** What to send to /join. [how] is "key" or "code". */
    fun joining(name: String, how: String, secret: String): String = Json.write(mapOf("name" to name, "kind" to "mac", how to secret))

    /** Takes over what /join said. Returns whether it made sense. */
    fun joined(server: String, answer: String): Boolean = try {
        Json.body(answer).let { join(server, it.text("device"), it.text("token")) }
        true
    } catch (_: IllegalArgumentException) {
        false
    }

    /** What /code said, or null when that made no sense. */
    fun code(answer: String): Code? = try { Json.body(answer).let { Code(it.text("code"), it.time("until")) } } catch (_: IllegalArgumentException) { null }

    /** Stops sharing. Time from other devices stays, because it was used. */
    fun leave() {
        home = null
        stuck = null
        since = 0
        agreed = null
        arrived = null
        for (name in listOf("home", "since", "agreed", "arrived")) note(name, null)
        unsent.keys.forEach { disk.write("unsent $it", 0, null) }
        unsent.clear()
        rows.getValue("app").keys.toList().forEach { keep("app", it, 0, null) }
        version++
    }

    private fun home(value: Home) {
        if (value == home) return
        home = value
        note("home", value.toBody())
        version++
    }

    @Throws(IllegalArgumentException::class)
    fun devices(answer: String) = home?.let { home ->
        val devices = Json.body(answer).bodies("devices").map(::deviceFrom)
        home(home.copy(devices = devices, leaving = home.leaving.filterKeys { id -> devices.any { it.id == id } }))
    } ?: Unit

    /** Taking a device out waits for the next day, unless this one joined today. */
    fun remove(device: String) = home?.let { home ->
        val now = now()
        val days = rules.days(config)
        home(home.copy(leaving = home.leaving + (device to if (home.joined >= days.start(now)) now else days.next(now))))
        onNews(true)
    } ?: Unit

    /** The server only talks to a newer version from now on, or does talk to this one again. */
    fun tooOld(yes: Boolean) = home?.let { home(it.copy(old = if (yes) it.old ?: now() else null)) } ?: Unit

    fun keepDevice(device: String) = home?.let { home(it.copy(leaving = it.leaving - device)) } ?: Unit

    /** Devices to take out now, this one last. */
    fun due(): List<String> = home?.let { home -> home.leaving.filterValues { it <= now() }.keys.sortedBy { it == home.device } }.orEmpty()

    fun removed(device: String) = home?.let { home ->
        if (device == home.device) leave() else home(home.copy(leaving = home.leaving - device, devices = home.devices.filter { it.id != device }))
    } ?: Unit

    private var asked = emptyMap<String, Long>()
    /** The settings are too large to send. */
    private var large = false

    /** What to send to /sync. */
    fun ask(): String {
        asked = unsent.entries.take(PAGE).associate { it.key to it.value }
        val list = asked.keys.map { key ->
            val (kind, id) = key.substringBefore(' ') to key.substringAfter(' ')
            // It can be from longer ago than is kept here.
            val row = rows.getValue(kind)[id] ?: disk.one(key)?.let(Json::body)?.let { Row(it.time("at"), it.inner("body")) }
            mapOf("kind" to kind, "id" to id, "at" to (row?.at ?: Json.body(disk.one("unsent $key")!!).time("at")), "body" to row?.body)
        }
        val settings = unshared()?.takeIf { Json.write(it.list.toBody()).length < Server.LARGEST_SETTINGS }
        large = settings == null && unshared() != null
        return Json.write(mapOf("since" to since, "rows" to list + listOfNotNull(settings?.let {
            mapOf("kind" to "config", "id" to "config", "at" to now(), "was" to it.seq, "body" to it.list.toBody())
        })))
    }

    /** The server's clock, from the last [answer]. */
    var serverTime = 0L
        private set

    /** Why this Mac is not in step with the others although the server answers, or null. */
    var stuck: String? = null
        private set

    /** Takes over what the server said to [ask]. Returns whether to ask again right away. */
    @Throws(IllegalArgumentException::class)
    fun answer(text: String): Boolean {
        val home = home ?: return false
        val answer = Json.body(text)
        serverTime = answer.time("now")
        val refused = answer.bodies("refused").associate { "${it.text("kind")} ${it.text("id")}" to it.text("why") }
        for ((key, n) in asked) if (unsent[key] == n && refused[key] != "clock") {
            unsent -= key
            disk.write("unsent $key", 0, null)
        }
        for (row in answer.bodies("rows")) take(row, home)
        since = answer.time("seq")
        note("since", mapOf("seq" to since))
        settle()
        val settings = refused["config config"].let { it != null && it != "changed" } || large
        val was = stuck
        stuck = Server.stuck(settings, "clock" in refused.values, "Mac")
        if (stuck != was) version++
        return answer["more"] == true || (asked.size == PAGE && "clock" !in refused.values) || (unshared() != null && !settings)
    }

    private fun take(row: Body, home: Home) {
        val (kind, id, at) = Triple(row.text("kind"), row.text("id"), row.time("at"))
        @Suppress("UNCHECKED_CAST") val body = row["body"] as Body?
        if (kind == "config" && body != null) {
            arrived = Agreed(row.time("seq"), datedFrom(body)).also { note("arrived", it.toBody()) }
            return
        }
        if (kind !in rows || kind == "app" && id.startsWith(home.device)) return
        val here = rows.getValue(kind)[id]
        val waits = "$kind $id" in unsent
        val kept = if (!waits || here?.body == null || body == null) body else when (kind) {
            "used" -> body + mapOf("start" to minOf(body.time("start"), here.body.time("start")), "stop" to maxOf(body.time("stop"), here.body.time("stop")))
            "session", "run", "pass", "rest" -> body + ("stop" to listOfNotNull(body.timeOrNull("stop"), here.body.timeOrNull("stop")).minOrNull())
            "task" -> if (here.at >= at) here.body else body
            else -> here.body
        }
        if (waits && kind == "task" && here == null) return
        if (kept == here?.body) return
        keep(kind, id, at, kept)
        if (kind in DECIDING) decided++
    }

    // Apps

    /** Apps that are on this Mac, by name and the hash of their icon. Tells the others what changed. */
    fun offer(apps: Map<String, About>) {
        val home = home ?: return
        val mine = apps.entries.associate { (app, about) -> "${home.device}:$app" to mapOf("name" to about.name, "icon" to about.icon) }
        val known = rows.getValue("app").filterKeys { it.startsWith(home.device) }
        for ((id, body) in mine) if (known[id]?.body != body) put("app", id, body)
        for (id in known.keys - mine.keys) put("app", id, null)
    }

    /** Hashes of icons the server has from this Mac. */
    val offered: Set<String> get() = home?.let { home -> rows.getValue("app").filterKeys { it.startsWith(home.device) }.values.mapNotNull { it.body!!["icon"] as? String }.toSet() }.orEmpty()

    /** Apps on other devices. */
    fun elsewhere(): List<Elsewhere> = rows.getValue("app").filterKeys { !it.startsWith(home?.device ?: "-") }
        .map { (id, row) -> Elsewhere(id.substringAfter(':'), id.substringBefore(':'), row.body!!.text("name"), row.body["icon"] as? String) }

    val edits: List<Body> get() = rows.getValue("edit").values.map { it.body!! }.sortedBy { it.time("start") }

    companion object {
        private val KINDS = listOf("used", "session", "run", "pass", "rest", "shut", "stop", "edit", "task", "app")
        private val DECIDING = setOf("session", "run", "pass", "shut")
        private const val LOOK_BACK = 8 * 24 * HOUR
        private const val PAGE = 400

        private fun deviceFrom(body: Body) = Device(body.text("id"), body.text("name"), body.text("kind"), body.time("seen"))
        private fun homeFrom(body: Body) = Home(
            body.text("server"), body.text("device"), body.text("token"), body.time("joined"), body.bodies("devices").map(::deviceFrom),
            body.inner("leaving").mapValues { it.value as Long }, body.timeOrNull("old"),
        )
        private fun Home.toBody(): Body = mapOf(
            "server" to server, "device" to device, "token" to token, "joined" to joined,
            "devices" to devices.map { mapOf("id" to it.id, "name" to it.name, "kind" to it.kind, "seen" to it.seen) }, "leaving" to leaving, "old" to old,
        )
        private fun Agreed.toBody(): Body = list.toBody() + ("seq" to seq)
        private fun agreedFrom(body: Body) = Agreed(body.time("seq"), datedFrom(body))
    }
}
