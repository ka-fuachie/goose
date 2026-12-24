package dev.kwabena.focus.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.max

/** Icons of websites. Each comes from the site itself, is asked for once, and is then kept on the phone. */
object SiteIcons {
    /** Goes up when another icon has arrived. */
    val version = mutableIntStateOf(0)
    private val tried = mutableSetOf<String>()
    private val background by lazy { Executors.newSingleThreadExecutor() }
    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun icon(context: Context, host: String): Bitmap? = file(context, host).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Gets the icons of [hosts] that are not here yet. Tries again when the app next starts. */
    fun get(context: Context, hosts: Collection<String>) {
        for (host in hosts) {
            if (!tried.add(host) || file(context, host).exists()) continue
            background.execute {
                val icon = find(host) ?: return@execute
                file(context, host).apply { parentFile?.mkdirs() }.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
                main.post { version.intValue++ }
            }
        }
    }

    private fun file(context: Context, host: String) = File(context.filesDir, "sites/$host.png")

    private fun find(host: String): Bitmap? {
        var best: Bitmap? = null
        for (address in listOf("https://$host/", "https://www.$host/")) {
            val (page, at) = read(address, 600_000) ?: continue
            for (link in iconsIn(page.decodeToString(), at).take(3) + URL(URL(at), "/favicon.ico").toString()) {
                val bytes = read(link, 1_000_000)?.first ?: continue
                val icon = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                if (icon.width > (best?.width ?: 0)) best = icon
                if (icon.width >= 96) break
            }
            if (best != null) break
        }
        val found = best ?: return null
        val shrink = SIZE.toFloat() / max(found.width, found.height)
        return if (shrink >= 1) found else Bitmap.createScaledBitmap(found, max(1, (found.width * shrink).toInt()), max(1, (found.height * shrink).toInt()), true)
    }

    /** What is at [address], up to [most] bytes, and where that turned out to be. */
    private fun read(address: String, most: Int): Pair<ByteArray, String>? = try {
        (URL(address).openConnection() as HttpURLConnection).run {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile) Goose")
            try {
                if (responseCode != 200) null
                else inputStream.use { input ->
                    val all = java.io.ByteArrayOutputStream()
                    val part = ByteArray(16_384)
                    while (all.size() < most) {
                        val count = input.read(part)
                        if (count < 0) break
                        all.write(part, 0, count)
                    }
                    all.toByteArray() to url.toString()
                }
            } finally {
                disconnect()
            }
        }
    } catch (problem: IOException) {
        Log.i("SiteIcons", "no icon at $address", problem)
        null
    }

    private const val SIZE = 192
}
