package dev.kwabena.focus.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Every row has a random id and the device it came from, so two devices can later join their histories. */
class Db(context: Context, name: String?) : SQLiteOpenHelper(context, name, null, 6) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) = SCHEMA.forEach(db::execSQL)

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from < 2) db.execSQL(STOP)
        if (from < 3) db.execSQL(EDIT)
        if (from < 4) SHARED.forEach(db::execSQL)
        if (from < 5) db.execSQL(SHUT)
        if (from < 6) db.execSQL(REST)
    }

    private companion object {
        /** Each time something was closed. */
        const val STOP = "CREATE TABLE stop (id TEXT PRIMARY KEY, device TEXT NOT NULL, app TEXT NOT NULL, start INTEGER NOT NULL)"

        /** Each time the settings were changed: what was asked for before and after, and what had just been closed. */
        const val EDIT = "CREATE TABLE edit (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, before TEXT NOT NULL, after TEXT NOT NULL, " +
            "waits INTEGER NOT NULL, closed TEXT, closed_at INTEGER)"

        /** Each time somebody closed a group for a while. The name of the column means something in SQL, so it always has quotes. */
        const val SHUT = "CREATE TABLE shut (id TEXT PRIMARY KEY, device TEXT NOT NULL, \"group\" TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL)"

        /** Each break after focus: when it is meant to end, or did, and how long it was meant to be. */
        const val REST = "CREATE TABLE rest (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL, length INTEGER)"

        val SHARED = listOf(
            // What other devices do not know yet. A row that changes again gets another number.
            "CREATE TABLE unsent (n INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, id TEXT NOT NULL, at INTEGER NOT NULL, UNIQUE (kind, id) ON CONFLICT REPLACE)",
            // Apps on each device, and the icon by its hash. The id starts with the device's.
            "CREATE TABLE app (id TEXT PRIMARY KEY, device TEXT NOT NULL, name TEXT NOT NULL, icon TEXT)",
        )

        val SCHEMA = listOf(
            "CREATE TABLE used (id TEXT PRIMARY KEY, device TEXT NOT NULL, app TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL)",
            "CREATE INDEX used_stop ON used (stop)",
            "CREATE TABLE session (id TEXT PRIMARY KEY, device TEXT NOT NULL, task TEXT, start INTEGER NOT NULL, stop INTEGER)",
            "CREATE TABLE run (id TEXT PRIMARY KEY, device TEXT NOT NULL, session TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER)",
            "CREATE TABLE pass (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, stop INTEGER NOT NULL)",
            "CREATE TABLE task (id TEXT PRIMARY KEY, device TEXT NOT NULL, title TEXT NOT NULL, next TEXT NOT NULL, " +
                "minutes INTEGER NOT NULL, goal TEXT, place INTEGER NOT NULL, done INTEGER)",
            "CREATE TABLE config (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, body TEXT NOT NULL)",
            "CREATE TABLE note (name TEXT PRIMARY KEY, value TEXT NOT NULL)",
            STOP,
            EDIT,
            SHUT,
            REST,
        ) + SHARED
    }
}

fun <T> SQLiteDatabase.all(sql: String, vararg args: Any, read: Cursor.() -> T): List<T> =
    rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.read()) }
    }

fun Cursor.longOrNull(column: Int): Long? = if (isNull(column)) null else getLong(column)
fun Cursor.stringOrNull(column: Int): String? = if (isNull(column)) null else getString(column)
