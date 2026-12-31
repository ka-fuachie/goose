package dev.kwabena.focus.share

import android.database.sqlite.SQLiteDatabase
import dev.kwabena.focus.data.all
import org.json.JSONObject

/** What is the same on every device: a row of a table, under the same name and columns. The server's README says how they meet. */
private val COLUMNS = mapOf(
    "used" to listOf("app", "start", "stop"),
    "session" to listOf("task", "start", "stop"),
    "run" to listOf("session", "start", "stop"),
    "pass" to listOf("start", "stop"),
    "rest" to listOf("start", "stop", "length"),
    "shut" to listOf("group", "start", "stop"),
    "stop" to listOf("app", "start"),
    "edit" to listOf("start", "before", "after", "waits", "closed", "closed_at"),
    "task" to listOf("title", "next", "minutes", "goal", "place", "done"),
    "app" to listOf("name", "icon"),
)

/** With quotes, because one is called group. */
private fun List<String>.quoted() = joinToString { "\"$it\"" }

const val CONFIG = "config"

/** A row on its way out. [body] is null when it was removed here. */
data class Unsent(val n: Long, val kind: String, val id: String, val at: Long, val body: JSONObject?)

/** A row that came in. */
data class Came(val kind: String, val id: String, val at: Long, val device: String, val body: JSONObject?, val seq: Long)

data class Answer(val now: Long, val seq: Long, val rows: List<Came>, val more: Boolean, val refused: List<Refused>) {
    data class Refused(val kind: String, val id: String, val why: String)
}

/** Notes that [id] changed, for the other devices. */
fun SQLiteDatabase.changed(kind: String, id: String, at: Long) =
    execSQL("INSERT INTO unsent (kind, id, at) VALUES (?, ?, ?)", arrayOf<Any>(kind, id, at))

/** Everything from before there was another device. [now] is good enough for when: nothing else has a version of it. */
fun SQLiteDatabase.allChanged(now: Long) {
    for (kind in COLUMNS.keys - "app") execSQL("INSERT INTO unsent (kind, id, at) SELECT ?, id, ? FROM $kind ORDER BY rowid", arrayOf<Any>(kind, now))
}

fun SQLiteDatabase.unsent(most: Int): List<Unsent> =
    all("SELECT n, kind, id, at FROM unsent ORDER BY n LIMIT $most") { Unsent(getLong(0), getString(1), getString(2), getLong(3), null) }
        .map { it.copy(body = body(it.kind, it.id)) }

private fun SQLiteDatabase.body(kind: String, id: String): JSONObject? {
    val columns = COLUMNS.getValue(kind)
    return all("SELECT ${columns.quoted()} FROM $kind WHERE id = ?", id) {
        JSONObject().apply {
            columns.forEachIndexed { index, name ->
                put(name, if (isNull(index)) JSONObject.NULL else if (getType(index) == android.database.Cursor.FIELD_TYPE_INTEGER) getLong(index) else getString(index))
            }
        }
    }.firstOrNull()
}

/** Forgets what was sent, unless it changed again since. Whatever the clock kept from being taken is sent again later. */
fun SQLiteDatabase.sent(rows: List<Unsent>, refused: List<Answer.Refused>) {
    val again = refused.filter { it.why == "clock" }.map { it.kind to it.id }.toSet()
    for (row in rows) if ((row.kind to row.id) !in again) execSQL("DELETE FROM unsent WHERE n = ?", arrayOf<Any>(row.n))
}

/**
 * Takes over what came in. A row that changed here in the meantime meets it the way it would on the server, and is still
 * to be sent. Returns whether anything is different now.
 */
fun SQLiteDatabase.take(rows: List<Came>): Boolean {
    var different = false
    for (row in rows) {
        val columns = COLUMNS[row.kind] ?: continue
        val waiting = all("SELECT at FROM unsent WHERE kind = ? AND id = ?", row.kind, row.id) { getLong(0) }.firstOrNull()
        val here = body(row.kind, row.id)
        val body = if (waiting == null) row.body else meet(row, here, waiting)
        if (body == null && here == null || body != null && here != null && columns.all { body.value(it)?.toString() == here.value(it)?.toString() }) continue
        different = true
        if (body == null) {
            delete(row.kind, "id = ?", arrayOf(row.id))
        } else if (here == null) {
            val names = listOf("id", "device") + columns
            execSQL("INSERT INTO ${row.kind} (${names.quoted()}) VALUES (${names.joinToString { "?" }})", (listOf(row.id, row.device) + columns.map { body.value(it) }).toTypedArray())
        } else {
            execSQL("UPDATE ${row.kind} SET ${columns.joinToString { "\"$it\" = ?" }} WHERE id = ?", (columns.map { body.value(it) } + row.id).toTypedArray())
        }
    }
    return different
}

private fun meet(row: Came, here: JSONObject?, waiting: Long): JSONObject? {
    val body = row.body
    return when (row.kind) {
        "used" -> if (here == null || body == null) body ?: here else JSONObject(body.toString())
            .put("start", minOf(body.getLong("start"), here.getLong("start"))).put("stop", maxOf(body.getLong("stop"), here.getLong("stop")))
        "session", "run", "pass", "rest" -> if (here == null || body == null) body ?: here else JSONObject(body.toString())
            .put("stop", listOf(body, here).filter { !it.isNull("stop") }.minOfOrNull { it.getLong("stop") } ?: JSONObject.NULL)
        "task" -> if (waiting >= row.at) here else body
        else -> here ?: body
    }
}

private fun JSONObject.value(name: String): Any? = opt(name).takeIf { it != JSONObject.NULL }
