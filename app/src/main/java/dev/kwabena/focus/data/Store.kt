package dev.kwabena.focus.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Handler
import android.os.Looper
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.Pass
import dev.kwabena.focus.rules.Rest
import dev.kwabena.focus.rules.Session
import dev.kwabena.focus.rules.Shut
import dev.kwabena.focus.rules.Slack
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Stop
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.change
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.share.Agreed
import dev.kwabena.focus.share.Answer
import dev.kwabena.focus.share.CONFIG
import dev.kwabena.focus.share.Elsewhere
import dev.kwabena.focus.share.Home
import dev.kwabena.focus.share.Unsent
import dev.kwabena.focus.share.allChanged
import dev.kwabena.focus.share.changed
import dev.kwabena.focus.share.sent
import dev.kwabena.focus.share.take
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/** One change to the settings. [before] and [after] are what was asked for, whether or not it applied yet. */
data class Edit(
    val time: Long,
    val before: Config,
    val after: Config,
    /** Part of it was looser and starts the next day. */
    val waits: Boolean,
    /** What was closed shortly before, which may be why. */
    val stop: Stop?,
)

/** Everything the app knows, as far back as the rules look. */
data class Data(
    val configs: List<Dated>,
    val history: History = History(),
    val tasks: List<Task> = emptyList(),
    val stops: List<Stop> = emptyList(),
    /** The latest changes, oldest first. */
    val edits: List<Edit> = emptyList(),
    /** Last moment the service was known to be watching. Null if it never was. */
    val watchedAt: Long? = null,
    /** Set while limits are shared with other devices. */
    val home: Home? = null,
    /** Apps on those. */
    val elsewhere: List<Elsewhere> = emptyList(),
)

/**
 * The app and the service share one of these. Changes show in [data] at once and are written to disk in order behind it.
 * Call it from the main thread.
 */
class Store(
    context: Context,
    now: Long,
    name: String? = "focus.db",
    private val disk: Executor = Executors.newSingleThreadExecutor(),
    private val main: Executor = Handler(Looper.getMainLooper()).let { handler -> Executor { handler.post(it) } },
) {
    private val db: SQLiteDatabase = Db(context, name).writableDatabase
    private val device: String
    private val rowIds = mutableMapOf<Int, String>()
    private var nextUse = 0
    private val openUses = mutableMapOf<Int, Use>()
    private val state: MutableStateFlow<Data>

    /** The app's own clock. */
    var time: () -> Long = System::currentTimeMillis
    /** Called when there is something for other devices. Use that keeps growing can wait a little. */
    var onChange: (soon: Boolean) -> Unit = {}
    /** The settings as all devices last agreed on them. */
    var agreed: Agreed? = null
        private set
    /** Settings from another device that were not dealt with yet. */
    var arrived: Agreed? = null
        private set
    /** The last thing this phone heard of. */
    var since = 0L
        private set
    private val asked = AtomicInteger()
    private val written = AtomicInteger()

    init {
        val notes = db.all("SELECT name, value FROM note") { getString(0) to getString(1) }.toMap()
        device = notes["device"] ?: newId().also { note("device", it) }
        since = notes["since"]?.toLong() ?: 0
        agreed = notes["agreed"]?.let(::agreedFrom)
        arrived = notes["arrived"]?.let(::agreedFrom)
        state = MutableStateFlow(load(now, notes["watched"]?.toLong(), notes["home"]?.let(Home::from)))
    }

    val data: StateFlow<Data> = state.asStateFlow()

    private fun load(now: Long, watched: Long?, home: Home?): Data {
        val from = now - LOOK_BACK
        val runs = db.all("SELECT session, start, stop FROM run ORDER BY start") { getString(0) to Session.Run(getLong(1), longOrNull(2)) }
            .groupBy({ it.first }, { it.second })
        return Data(
            configs = db.all("SELECT start, body FROM config ORDER BY start") { Dated(getLong(0), configFromJson(getString(1))) }
                .ifEmpty { listOf(Dated(0, Config.first())) },
            history = History(
                uses = db.all("SELECT app, start, stop FROM used WHERE stop > ? ORDER BY start", from) { Use(getString(0), Span(getLong(1), getLong(2))) },
                sessions = db.all("SELECT id, task, start, stop FROM session WHERE stop IS NULL OR stop > ? ORDER BY start", from) {
                    Session(getString(0), stringOrNull(1), runs[getString(0)] ?: listOf(Session.Run(getLong(2), getLong(2))), longOrNull(3))
                },
                passes = db.all("SELECT start, stop FROM pass WHERE stop > ? ORDER BY start", from) { Pass(getLong(0), getLong(1)) },
                shuts = db.all("SELECT \"group\", start, stop FROM shut WHERE stop > ? ORDER BY start", from) { Shut(getString(0), getLong(1), getLong(2)) },
                rests = db.all("SELECT start, stop, ifnull(length, stop - start) FROM rest WHERE stop > ? ORDER BY start", from) { Rest(getLong(0), getLong(1), getLong(2)) },
            ),
            tasks = db.all("SELECT id, title, next, minutes, goal, place, done FROM task WHERE done IS NULL OR done > ? ORDER BY place", from) {
                Task(getString(0), getString(1), getString(2), getInt(3), stringOrNull(4), getInt(5), longOrNull(6))
            },
            stops = db.all("SELECT app, start FROM stop WHERE start > ? ORDER BY start", from) { Stop(getString(0), getLong(1)) },
            edits = db.all("SELECT start, before, after, waits, closed, closed_at FROM edit ORDER BY start DESC, rowid DESC LIMIT $EDITS") {
                Edit(
                    getLong(0), configFromJson(getString(1)), configFromJson(getString(2)), getInt(3) == 1,
                    longOrNull(5)?.let { Stop(getString(4), it) },
                )
            }.reversed(),
            watchedAt = watched,
            home = home,
            elsewhere = if (home == null) emptyList() else db.all("SELECT id, device, name, icon FROM app WHERE device != ? ORDER BY name COLLATE NOCASE", home.device) {
                Elsewhere(getString(0).substringAfter(':'), getString(1), getString(2), stringOrNull(3))
            },
        )
    }

    // Use

    /** Starts recording [app] and returns a key for [extendUse]. */
    fun startUse(app: String, now: Long): Int {
        val key = nextUse++
        val use = Use(app, Span(now, now))
        val id = newId()
        rowIds[key] = id
        openUses[key] = use
        history { copy(uses = uses.filter { it.span.end > now - LOOK_BACK } + use) }
        insert("used", "id" to id, "app" to app, "start" to now, "stop" to now)
        share("used", id, now)
        return key
    }

    /** Moves the end of a use. Called every few seconds, so a crash loses almost nothing. */
    fun extendUse(key: Int, now: Long) {
        val use = openUses[key] ?: return
        if (now <= use.span.end) return
        val longer = use.copy(span = Span(use.span.start, now))
        openUses[key] = longer
        history { copy(uses = uses.map { if (it == use) longer else it }) }
        val id = rowIds.getValue(key)
        write { update("used", ContentValues().apply { put("stop", now) }, "id = ?", arrayOf(id)) }
        share("used", id, now, soon = false)
    }

    fun endUse(key: Int, now: Long) {
        extendUse(key, now)
        if (sharing) onChange(true)
        openUses -= key
        rowIds -= key
    }

    /** Use that Android recorded while the service was off. */
    fun addUses(uses: List<Use>) {
        if (uses.isEmpty()) return
        history { copy(uses = (this.uses + uses).sortedBy { it.span.start }) }
        uses.forEach {
            val id = newId()
            insert("used", "id" to id, "app" to it.app, "start" to it.span.start, "stop" to it.span.end)
            share("used", id, it.span.end)
        }
    }

    /** When [app] was first used, as far back as there are records. */
    fun firstUse(app: String): Long? = db.all("SELECT min(start) FROM used WHERE app = ?", app) { longOrNull(0) }.firstOrNull()

    /** [app] was closed, or would not open. */
    fun stopped(app: String, now: Long) {
        state.update { data -> data.copy(stops = data.stops.filter { it.time > now - LOOK_BACK } + Stop(app, now)) }
        val id = newId()
        insert("stop", "id" to id, "app" to app, "start" to now)
        share("stop", id, now)
    }

    fun watched(now: Long) {
        state.update { it.copy(watchedAt = now) }
        note("watched", now.toString())
    }

    // Focus

    fun startFocus(task: String?, now: Long): String {
        stopFocus(now)
        endRest(now)
        history { copy(passes = passes.map { if (it.end > now) it.copy(end = maxOf(it.start, now)) else it }) }
        end("pass", "stop > $now", now)
        val session = Session(newId(), task, listOf(Session.Run(now)))
        history { copy(sessions = sessions + session) }
        insert("session", "id" to session.id, "task" to task, "start" to now, "stop" to null)
        share("session", session.id, now)
        startRun(session.id, now)
        return session.id
    }

    fun pauseFocus(now: Long) {
        val session = state.value.history.session?.takeIf { it.running } ?: return
        session { it.copy(runs = it.runs.dropLast(1) + it.runs.last().copy(end = now)) }
        endRun(session.id, now)
    }

    fun resumeFocus(now: Long) {
        val session = state.value.history.session?.takeIf { !it.running } ?: return
        session { it.copy(runs = it.runs + Session.Run(now)) }
        startRun(session.id, now)
    }

    fun stopFocus(now: Long) {
        pauseFocus(now)
        val session = state.value.history.session ?: return
        session { it.copy(end = now) }
        end("session", "id = '${session.id}'", now)
    }

    /** Ends focus, which counts in full, and starts a break of [length]. */
    fun startRest(length: Long, now: Long) {
        stopFocus(now)
        endRest(now)
        history { copy(rests = rests + Rest(now, now + length, length)) }
        val id = newId()
        insert("rest", "id" to id, "start" to now, "stop" to now + length, "length" to length)
        share("rest", id, now)
    }

    /** Ends the break, also one whose time is over and that is still there. */
    fun endRest(now: Long) {
        if (state.value.history.rests.none { it.open }) return
        history { copy(rests = rests.map { it.ended(now) }) }
        end("rest", "stop >= start + ifnull(length, stop - start)", now)
    }

    private fun session(change: (Session) -> Session) = history {
        val open = session
        copy(sessions = sessions.map { if (it === open) change(it) else it })
    }

    private fun startRun(session: String, now: Long) {
        val id = newId()
        insert("run", "id" to id, "session" to session, "start" to now, "stop" to null)
        share("run", id, now)
    }

    private fun endRun(session: String, now: Long) = end("run", "stop IS NULL AND session = '$session'", now)

    /** Ends what is still going in [table]. What had an end already always gets an earlier one, see Rest. */
    private fun end(table: String, which: String, now: Long) {
        val sharing = sharing
        write {
            for (id in all("SELECT id FROM $table WHERE $which") { getString(0) }) {
                execSQL("UPDATE $table SET stop = max(start, min(?, ifnull(stop - 1, ?))) WHERE id = ?", arrayOf<Any>(now, now, id))
                if (sharing) changed(table, id, now)
            }
        }
        if (sharing) onChange(true)
    }

    // Passes

    fun usePass(length: Long, now: Long) {
        history { copy(passes = passes + Pass(now, now + length)) }
        val id = newId()
        insert("pass", "id" to id, "start" to now, "stop" to now + length)
        share("pass", id, now)
    }

    /** Closes [groups] until then. There is no way back, on this device or another. One that is closed for longer already stays that way. */
    fun shut(groups: List<String>, until: Long, now: Long) {
        for (group in groups) {
            if (state.value.history.shut(now).any { it.group == group && it.end >= until }) continue
            history { copy(shuts = shuts + Shut(group, now, until)) }
            val id = newId()
            insert("shut", "id" to id, "group" to group, "start" to now, "stop" to until)
            share("shut", id, now)
        }
    }

    // Tasks

    fun addTask(title: String, minutes: Int = 10, next: String = ""): Task {
        val place = (state.value.tasks.maxOfOrNull { it.place } ?: 0) + 1
        val task = Task(newId(), title.trim(), next.trim(), minutes, place = place)
        state.update { it.copy(tasks = it.tasks + task) }
        save(task)
        return task
    }

    fun changeTask(id: String, change: (Task) -> Task) {
        val task = state.value.tasks.firstOrNull { it.id == id }?.let(change) ?: return
        state.update { data -> data.copy(tasks = data.tasks.map { if (it.id == id) task else it }.sortedBy { it.place }) }
        save(task)
    }

    fun doFirst(id: String) = changeTask(id) { it.copy(place = (state.value.tasks.minOfOrNull { t -> t.place } ?: 0) - 1) }

    fun removeTask(id: String) {
        state.update { data -> data.copy(tasks = data.tasks.filter { it.id != id }) }
        write { delete("task", "id = ?", arrayOf(id)) }
        share("task", id, time())
    }

    private fun save(task: Task) {
        insert(
            "task", "id" to task.id, "title" to task.title, "next" to task.next, "minutes" to task.minutes,
            "goal" to task.goal, "place" to task.place, "done" to task.doneAt,
        )
        share("task", task.id, time())
    }

    // Settings

    /** Stricter parts apply [now], looser ones [later], except for what [slack] lets through. */
    fun change(wanted: Config, now: Long, later: Long, slack: Slack = Slack()) {
        val before = state.value.configs.wanted()
        val configs = state.value.configs.change(wanted, now, later, slack)
        state.update { it.copy(configs = configs) }
        if (before != wanted) {
            val stop = state.value.stops.lastOrNull()?.takeIf { now - it.time < SHORTLY }
            val edit = Edit(now, before, wanted, configs.last().from >= later, stop)
            state.update { it.copy(edits = (it.edits + edit).takeLast(EDITS)) }
            val id = newId()
            insert(
                "edit", "id" to id, "start" to now, "before" to before.toJson(), "after" to wanted.toJson(),
                "waits" to if (edit.waits) 1 else 0, "closed" to stop?.app, "closed_at" to stop?.time,
            )
            share("edit", id, now)
        }
        write {
            whole {
                delete("config", "start >= ?", arrayOf(now.toString()))
                configs.filter { it.from >= now }.forEach { row(this, "config", "id" to newId(), "start" to it.from, "body" to it.config.toJson()) }
            }
        }
        if (sharing) onChange(true)
    }

    /** Makes sure Essentials is there, with [fixed] in it. [first] is what it starts with. */
    fun keepOpen(fixed: Set<String>, first: Set<String>) {
        fun Config.kept() = if (find(Config.ESSENTIALS) == null) {
            copy(groups = groups + Group(Config.ESSENTIALS, "Essentials", first + fixed, kind = Group.Kind.Open))
        } else change(Config.ESSENTIALS) { it.copy(apps = it.apps + fixed) }
        val configs = state.value.configs.map { it.copy(config = it.config.kept()) }
        if (configs == state.value.configs) return
        state.update { it.copy(configs = configs) }
        write { whole { settings(configs) } }
        if (sharing) onChange(true)
    }

    private fun SQLiteDatabase.settings(configs: List<Dated>) {
        delete("config", null, null)
        configs.forEach { row(this, "config", "id" to newId(), "start" to it.from, "body" to it.config.toJson()) }
    }

    /** Replaces the settings outright. Only for first run and tests. */
    fun reset(config: Config) {
        state.update { it.copy(configs = listOf(Dated(0, config))) }
        write {
            delete("config", null, null)
            row(this, "config", "id" to newId(), "start" to 0L, "body" to config.toJson())
        }
    }

    // Sharing

    private val sharing get() = state.value.home != null

    /** From now on the devices at [home] get to know everything, also what happened before. */
    fun join(home: Home, now: Long) {
        forget()
        note("home", home.toJson())
        write { allChanged(now) }
        state.update { it.copy(home = home) }
    }

    /** Stops sharing. What came from other devices stays, because that time was used. */
    fun leave() {
        forget()
        state.update { it.copy(home = null, elsewhere = emptyList()) }
    }

    private fun forget() {
        since = 0
        agreed = null
        arrived = null
        write {
            execSQL("DELETE FROM note WHERE name IN ('home', 'since', 'agreed', 'arrived', 'offered')")
            delete("unsent", null, null)
            delete("app", null, null)
        }
    }

    fun changeHome(change: (Home) -> Home) {
        val home = state.value.home?.let(change) ?: return
        if (home == state.value.home) return
        state.update { it.copy(home = home) }
        note("home", home.toJson())
    }

    /** Takes over the [answer] of the server to [unsent]. Settings are only put aside, in [arrived]. */
    suspend fun take(unsent: List<Unsent>, answer: Answer) {
        // Not when it left while this was on its way.
        val home = state.value.home ?: return
        val settings = answer.rows.lastOrNull { it.kind == CONFIG && it.body != null }?.let { Agreed(it.seq, datedFrom(it.body!!)) }
        var different = false
        onDisk {
            whole {
                sent(unsent, answer.refused)
                different = take(answer.rows)
                put("since", answer.seq.toString())
                if (settings != null) put("arrived", settings.toJson())
            }
        }
        if (state.value.home?.token != home.token) return
        since = answer.seq
        if (settings != null) arrived = settings
        if (different) reload()
    }

    /** The settings are now [configs], and all devices know them as [agreed]. */
    fun settle(configs: List<Dated>, agreed: Agreed) {
        this.agreed = agreed
        arrived = null
        state.update { it.copy(configs = configs) }
        write {
            whole {
                settings(configs)
                put("agreed", agreed.toJson())
                execSQL("DELETE FROM note WHERE name = 'arrived'")
            }
        }
    }

    /** Reads everything again. Anything written in the meantime is waited for, so nothing here goes back in time. */
    fun reload(): Unit = disk.execute {
        val at = written.get()
        val home = state.value.home
        val fresh = load(time(), null, home)
        main.execute {
            if (asked.get() != at || state.value.home != home) reload()
            else state.update { fresh.copy(configs = it.configs, watchedAt = it.watchedAt) }
        }
    }

    /** Does [work] after everything that was written before it, and waits for what it says. */
    suspend fun <T> onDisk(work: SQLiteDatabase.() -> T): T = suspendCoroutine { next ->
        disk.execute {
            val result = runCatching { db.work() }
            main.execute { result.fold(next::resume, next::resumeWithException) }
        }
    }

    private fun share(kind: String, id: String, now: Long, soon: Boolean = true) {
        if (!sharing) return
        write { changed(kind, id, now) }
        onChange(soon)
    }

    // Writing

    private fun history(change: History.() -> History) = state.update { it.copy(history = it.history.change()) }

    private fun note(name: String, value: String) = write { put(name, value) }

    private fun insert(table: String, vararg values: Pair<String, Any?>) = write { row(this, table, *values) }

    private fun row(db: SQLiteDatabase, table: String, vararg values: Pair<String, Any?>) {
        val all = values.toList() + ("device" to device)
        val names = all.joinToString { "\"${it.first}\"" }
        db.execSQL("INSERT OR REPLACE INTO $table ($names) VALUES (${all.joinToString { "?" }})", all.map { it.second }.toTypedArray())
    }

    private fun write(change: SQLiteDatabase.() -> Unit) {
        asked.incrementAndGet()
        disk.execute {
            db.change()
            written.incrementAndGet()
        }
    }

    private fun newId() = UUID.randomUUID().toString()

    private companion object {
        /** Passes are counted by the week, so a little more than that. */
        const val LOOK_BACK = 8 * 24 * HOUR
        const val EDITS = 200
        const val SHORTLY = HOUR / 2
    }
}

fun SQLiteDatabase.put(name: String, value: String) = execSQL("INSERT OR REPLACE INTO note (name, value) VALUES (?, ?)", arrayOf(name, value))

/** All of [change], or nothing of it. */
fun SQLiteDatabase.whole(change: SQLiteDatabase.() -> Unit) {
    beginTransaction()
    try {
        change()
        setTransactionSuccessful()
    } finally {
        endTransaction()
    }
}

private fun Agreed.toJson() = list.toBody().put("seq", seq).toString()
private fun agreedFrom(text: String) = JSONObject(text).let { Agreed(it.getLong("seq"), datedFrom(it)) }
