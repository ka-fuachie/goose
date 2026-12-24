package dev.kwabena.focus.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.Pass
import dev.kwabena.focus.rules.Session
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Stop
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.change
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Everything the app knows, as far back as the rules look. */
data class Data(
    val configs: List<Dated>,
    val history: History = History(),
    val tasks: List<Task> = emptyList(),
    val stops: List<Stop> = emptyList(),
    /** Last moment the service was known to be watching. Null if it never was. */
    val watchedAt: Long? = null,
)

/**
 * The app and the service share one of these. Changes show in [data] at once and are written to disk in order behind it.
 * Call it from the main thread.
 */
class Store(context: Context, now: Long, name: String? = "focus.db", private val disk: Executor = Executors.newSingleThreadExecutor()) {
    private val db: SQLiteDatabase = Db(context, name).writableDatabase
    private val device: String
    private val rowIds = mutableMapOf<Int, String>()
    private var nextUse = 0
    private val openUses = mutableMapOf<Int, Use>()
    private val state: MutableStateFlow<Data>

    init {
        val notes = db.all("SELECT name, value FROM note") { getString(0) to getString(1) }.toMap()
        device = notes["device"] ?: newId().also { note("device", it) }
        state = MutableStateFlow(load(now, notes["watched"]?.toLong()))
    }

    val data: StateFlow<Data> = state.asStateFlow()

    private fun load(now: Long, watched: Long?): Data {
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
            ),
            tasks = db.all("SELECT id, title, next, minutes, goal, place, done FROM task WHERE done IS NULL OR done > ? ORDER BY place", from) {
                Task(getString(0), getString(1), getString(2), getInt(3), stringOrNull(4), getInt(5), longOrNull(6))
            },
            stops = db.all("SELECT app, start FROM stop WHERE start > ? ORDER BY start", from) { Stop(getString(0), getLong(1)) },
            watchedAt = watched,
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
        return key
    }

    /** Moves the end of a use. Called every few seconds, so a crash loses almost nothing. */
    fun extendUse(key: Int, now: Long) {
        val use = openUses[key] ?: return
        if (now <= use.span.end) return
        val longer = use.copy(span = Span(use.span.start, now))
        openUses[key] = longer
        history { copy(uses = uses.map { if (it === use) longer else it }) }
        val id = rowIds.getValue(key)
        write { update("used", ContentValues().apply { put("stop", now) }, "id = ?", arrayOf(id)) }
    }

    fun endUse(key: Int, now: Long) {
        extendUse(key, now)
        openUses -= key
        rowIds -= key
    }

    /** Use that Android recorded while the service was off. */
    fun addUses(uses: List<Use>) {
        if (uses.isEmpty()) return
        history { copy(uses = (this.uses + uses).sortedBy { it.span.start }) }
        uses.forEach { insert("used", "id" to newId(), "app" to it.app, "start" to it.span.start, "stop" to it.span.end) }
    }

    /** [app] was closed, or would not open. */
    fun stopped(app: String, now: Long) {
        state.update { data -> data.copy(stops = data.stops.filter { it.time > now - LOOK_BACK } + Stop(app, now)) }
        insert("stop", "id" to newId(), "app" to app, "start" to now)
    }

    fun watched(now: Long) {
        state.update { it.copy(watchedAt = now) }
        note("watched", now.toString())
    }

    // Focus

    fun startFocus(task: String?, now: Long): String {
        stopFocus(now)
        history { copy(passes = passes.map { if (it.end > now) it.copy(end = maxOf(it.start, now)) else it }) }
        write { execSQL("UPDATE pass SET stop = max(start, ?) WHERE stop > ?", arrayOf(now, now)) }
        val session = Session(newId(), task, listOf(Session.Run(now)))
        history { copy(sessions = sessions + session) }
        insert("session", "id" to session.id, "task" to task, "start" to now, "stop" to null)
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
        write { execSQL("UPDATE session SET stop = ? WHERE id = ?", arrayOf<Any>(now, session.id)) }
    }

    private fun session(change: (Session) -> Session) = history {
        val open = session
        copy(sessions = sessions.map { if (it === open) change(it) else it })
    }

    private fun startRun(session: String, now: Long) =
        insert("run", "id" to newId(), "session" to session, "start" to now, "stop" to null)

    private fun endRun(session: String, now: Long) =
        write { execSQL("UPDATE run SET stop = ? WHERE session = ? AND stop IS NULL", arrayOf<Any>(now, session)) }

    // Passes

    fun usePass(length: Long, now: Long) {
        history { copy(passes = passes + Pass(now, now + length)) }
        insert("pass", "id" to newId(), "start" to now, "stop" to now + length)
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
    }

    private fun save(task: Task) = insert(
        "task", "id" to task.id, "title" to task.title, "next" to task.next, "minutes" to task.minutes,
        "goal" to task.goal, "place" to task.place, "done" to task.doneAt,
    )

    // Settings

    /** Stricter parts apply [now], looser ones [later]. */
    fun change(wanted: Config, now: Long, later: Long) {
        val configs = state.value.configs.change(wanted, now, later)
        state.update { it.copy(configs = configs) }
        write {
            beginTransaction()
            try {
                delete("config", "start >= ?", arrayOf(now.toString()))
                configs.filter { it.from >= now }.forEach { row(this, "config", "id" to newId(), "start" to it.from, "body" to it.config.toJson()) }
                setTransactionSuccessful()
            } finally {
                endTransaction()
            }
        }
    }

    /** Replaces the settings outright. Only for first run and tests. */
    fun reset(config: Config) {
        state.update { it.copy(configs = listOf(Dated(0, config))) }
        write {
            delete("config", null, null)
            row(this, "config", "id" to newId(), "start" to 0L, "body" to config.toJson())
        }
    }

    // Writing

    private fun history(change: History.() -> History) = state.update { it.copy(history = it.history.change()) }

    private fun note(name: String, value: String) =
        write { execSQL("INSERT OR REPLACE INTO note (name, value) VALUES (?, ?)", arrayOf(name, value)) }

    private fun insert(table: String, vararg values: Pair<String, Any?>) = write { row(this, table, *values) }

    private fun row(db: SQLiteDatabase, table: String, vararg values: Pair<String, Any?>) {
        val all = values.toList() + ("device" to device)
        val names = all.joinToString { it.first }
        db.execSQL("INSERT OR REPLACE INTO $table ($names) VALUES (${all.joinToString { "?" }})", all.map { it.second }.toTypedArray())
    }

    private fun write(change: SQLiteDatabase.() -> Unit) = disk.execute { db.change() }

    private fun newId() = UUID.randomUUID().toString()

    private companion object {
        /** Passes are counted by the week, so a little more than that. */
        const val LOOK_BACK = 8 * 24 * HOUR
    }
}
