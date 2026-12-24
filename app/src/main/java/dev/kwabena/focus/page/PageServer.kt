package dev.kwabena.focus.page

import android.content.Context
import android.content.Intent
import android.util.Log
import dev.kwabena.focus.MainActivity
import dev.kwabena.focus.R
import dev.kwabena.focus.blocked
import dev.kwabena.focus.core
import dev.kwabena.focus.ui.Apps
import dev.kwabena.focus.watch.hostIn
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Serves the block page to browsers on this phone, and to nothing outside it.
 *
 * The address holds a random key, because any other app on the phone could ask too.
 */
class PageServer(private val context: Context, private val apps: Apps) {
    private val key = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var socket: ServerSocket? = null

    /** Where a browser finds the page about [app], which it had open at [host]. Null when the page cannot be served. */
    fun address(app: String, host: String): String? {
        val port = open() ?: return null
        return "http://127.0.0.1:$port/$key/${URLEncoder.encode(app, "UTF-8")}/$host"
    }

    @Synchronized
    private fun open(): Int? {
        socket?.takeIf { !it.isClosed }?.let { return it.localPort }
        val here = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        // The same port each time, so a tab left open still works tomorrow.
        val made = try {
            ServerSocket(PORT, 8, here)
        } catch (_: IOException) {
            try { ServerSocket(0, 8, here) } catch (_: IOException) { return null }
        }
        socket = made
        thread(name = "page", isDaemon = true) {
            while (true) {
                val client = try { made.accept() } catch (_: IOException) { break }
                // Browsers open connections ahead of time and leave them quiet, so one must not hold up the next.
                thread(name = "page answer", isDaemon = true) {
                    try {
                        client.use(::answer)
                    } catch (problem: Exception) {
                        Log.i("Page", "gave up on a request", problem)
                    }
                }
            }
        }
        return made.localPort
    }

    @Synchronized
    fun close() {
        socket?.close()
        socket = null
    }

    private fun answer(client: Socket) {
        client.soTimeout = 3_000
        val lines = client.getInputStream().bufferedReader()
        val (method, path) = lines.readLine()?.split(' ')?.takeIf { it.size == 3 } ?: return
        while (!lines.readLine().isNullOrEmpty()) Unit
        val reply = reply(method, path)
        client.getOutputStream().apply {
            write(("HTTP/1.1 ${reply.code}\r\nContent-Type: ${reply.type}\r\nContent-Length: ${reply.body.size}\r\n" +
                "Cache-Control: ${if (reply.keep) "max-age=604800" else "no-store"}\r\n" +
                "X-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").toByteArray())
            write(reply.body)
            flush()
        }
    }

    class Reply(val code: String, val type: String = "text/plain", val body: ByteArray = ByteArray(0), val keep: Boolean = false)

    internal fun reply(method: String, path: String): Reply {
        val parts = path.substringBefore('?').trim('/').split('/')
        FONTS[path]?.let { font -> return Reply("200 OK", "font/ttf", context.resources.openRawResource(font).use { it.readBytes() }, keep = true) }
        // A tab from before the app restarted. It has nothing to say any more, so it says nothing.
        if (parts.size !in 3..4 || parts[0] != key) return Reply("404 Not Found", "text/html; charset=utf-8", OLD.toByteArray())
        val app = URLDecoder.decode(parts[1], "UTF-8")
        val host = hostIn(parts[2]) ?: return Reply("404 Not Found")
        val core = context.core
        // What the app knows may only be touched from the main thread.
        return runBlocking(Dispatchers.Main.immediate) {
            when {
                method == "GET" && parts.size == 3 -> {
                    val page = blockPage(core.blocked(app, core.data, core.clock.now()), apps.name(app), host)
                    Reply("200 OK", "text/html; charset=utf-8", page.toByteArray())
                }
                method == "POST" && parts.getOrNull(3) == "start" -> {
                    if (core.data.history.session == null) {
                        core.store.startFocus(core.data.tasks.firstOrNull { it.doneAt == null }?.id, core.clock.now())
                    } else {
                        core.store.resumeFocus(core.clock.now())
                    }
                    context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    Reply("204 No Content")
                }
                method == "POST" && parts.getOrNull(3) == "pass" -> {
                    core.usePass()
                    Reply("204 No Content")
                }
                else -> Reply("404 Not Found")
            }
        }
    }

    private companion object {
        const val PORT = 46673
        const val OLD = "<!doctype html><meta name=color-scheme content=dark><title>Closed</title><body style=\"background:#11100e\">"
        val FONTS = mapOf(
            "/fonts/geist_regular" to R.font.geist_regular, "/fonts/geist_medium" to R.font.geist_medium,
            "/fonts/newsreader" to R.font.newsreader,
        )
    }
}
