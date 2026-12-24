package dev.kwabena.focus.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Every row has a random id and the device it came from, so two devices can later join their histories. */
class Db(context: Context, name: String?) : SQLiteOpenHelper(context, name, null, 3) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) = SCHEMA.forEach(db::execSQL)

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from < 2) db.execSQL(STOP)
        if (from < 3) db.execSQL(EDIT)
    }

    private companion object {
        /** Each time something was closed. */
        const val STOP = "CREATE TABLE stop (id TEXT PRIMARY KEY, device TEXT NOT NULL, app TEXT NOT NULL, start INTEGER NOT NULL)"

        /** Each time the settings were changed: what was asked for before and after, and what had just been closed. */
        const val EDIT = "CREATE TABLE edit (id TEXT PRIMARY KEY, device TEXT NOT NULL, start INTEGER NOT NULL, before TEXT NOT NULL, after TEXT NOT NULL, " +
            "waits INTEGER NOT NULL, closed TEXT, closed_at INTEGER)"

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
        )
    }
}

fun <T> SQLiteDatabase.all(sql: String, vararg args: Any, read: Cursor.() -> T): List<T> =
    rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.read()) }
    }

fun Cursor.longOrNull(column: Int): Long? = if (isNull(column)) null else getLong(column)
fun Cursor.stringOrNull(column: Int): String? = if (isNull(column)) null else getString(column)
