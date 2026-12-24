package dev.kwabena.focus.share

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.data.all
import dev.kwabena.focus.data.put
import dev.kwabena.focus.data.stringOrNull
import dev.kwabena.focus.data.whole
import dev.kwabena.focus.ui.InstalledApps
import dev.kwabena.focus.ui.SiteIcons
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shows the other devices which apps are on this phone, and gets the icons of theirs. */
class Shelf(private val context: Context, private val store: Store) {
    private val packages = context.packageManager

    /** Tells which apps are here, when that changed since the last time. */
    suspend fun offer(home: Home, wire: Wire) {
        val installed = InstalledApps(context)
        val apps = withContext(Dispatchers.IO) { (installed.all() + installed.fixed()).distinct().sorted() }
        val sign = withContext(Dispatchers.IO) { hash(apps.joinToString { "$it ${updated(it)}" }.toByteArray()) }
        val known = store.onDisk {
            if (all("SELECT value FROM note WHERE name = 'offered'") { getString(0) }.firstOrNull() == sign) null
            else all("SELECT id, name, icon FROM app WHERE device = ?", home.device) { getString(0) to (getString(1) to stringOrNull(2)) }.toMap()
        } ?: return

        for (app in apps) {
            val id = "${home.device}:$app"
            val name = installed.name(app)
            val png = withContext(Dispatchers.IO) { icon(app) }
            val icon = png?.let(::hash)
            if (known[id] == name to icon) continue
            if (png != null) wire.putIcon(home, icon!!, png)
            store.onDisk {
                execSQL("INSERT OR REPLACE INTO app (id, device, name, icon) VALUES (?, ?, ?, ?)", arrayOf(id, home.device, name, icon))
                changed("app", id, store.time())
            }
        }
        store.onDisk {
            whole {
                for (id in known.keys - apps.map { "${home.device}:$it" }.toSet()) {
                    delete("app", "id = ?", arrayOf(id))
                    changed("app", id, store.time())
                }
                put("offered", sign)
            }
        }
    }

    /** Apps whose icons are all here. */
    private var fetched = emptyList<Elsewhere>()

    /** Gets the icons that are not here yet. */
    suspend fun fetch(home: Home, wire: Wire) {
        val apps = store.data.value.elsewhere
        if (apps == fetched) return
        for (hash in apps.mapNotNull { it.icon }.distinct()) {
            val file = file(context, hash) ?: continue
            if (file.exists()) continue
            val png = wire.icon(home, hash)
            // It is named after what is in it, so it cannot be anything else.
            if (hash(png) != hash) continue
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                val part = File(file.path + ".part")
                part.writeBytes(png)
                part.renameTo(file)
            }
            SiteIcons.version.intValue++
        }
        fetched = apps
    }

    private fun updated(app: String): Long = try { packages.getPackageInfo(app, 0).lastUpdateTime } catch (_: Exception) { 0 }

    private fun icon(app: String): ByteArray? = try {
        ByteArrayOutputStream().also { packages.getApplicationIcon(app).toBitmap(SIZE, SIZE).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().takeIf { it.size <= LARGEST }
    } catch (problem: Exception) {
        // An icon is a picture from another app, and anything can be wrong with it.
        Log.i("Shelf", "no icon for $app", problem)
        null
    }

    companion object {
        private const val SIZE = 128
        private const val LARGEST = 64 * 1024
        private val HASH = Regex("[0-9a-f]{64}")

        /** Where the icon called [hash] is or would be. */
        fun file(context: Context, hash: String): File? = if (HASH.matches(hash)) File(context.filesDir, "apps/$hash.png") else null

        private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
