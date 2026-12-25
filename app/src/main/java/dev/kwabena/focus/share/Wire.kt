package dev.kwabena.focus.share

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The server does not know this phone any more. */
class Gone : IOException("taken out")

/** The server said no to a link or a code. */
class Refused : IOException("refused")

/** This version is too old for the server. */
class TooOld : IOException("too old")

/** What goes to the server and comes back, as its README describes. Everything throws an [IOException] when it does not get through. */
class Wire {
    private val http by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).pingInterval(45, TimeUnit.SECONDS).build() }

    /** Returns what this phone is called there, and its token. */
    suspend fun join(invite: Invite, name: String): Pair<String, String> =
        json(invite.server, "POST", "/join", null, JSONObject().put("name", name).put("kind", "phone").put(invite.how, invite.secret))
            .run { getString("device") to getString("token") }

    /** Sends what is new here and gets what is new elsewhere. [settings] go with the version they were made from. */
    suspend fun sync(home: Home, since: Long, unsent: List<Unsent>, settings: Pair<Long, JSONObject>?, now: Long): Answer {
        val rows = JSONArray(unsent.map { row(it.kind, it.id, it.at, it.body) })
        if (settings != null) rows.put(row(CONFIG, CONFIG, now, settings.second).put("was", settings.first))
        val answer = json(home.server, "POST", "/sync", home.token, JSONObject().put("since", since).put("rows", rows))
        return Answer(
            now = answer.getLong("now"), seq = answer.getLong("seq"), more = answer.getBoolean("more"),
            rows = answer.getJSONArray("rows").each { Came(getString("kind"), getString("id"), getLong("at"), getString("device"), optJSONObject("body"), getLong("seq")) },
            refused = answer.getJSONArray("refused").each { Answer.Refused(getString("kind"), getString("id"), getString("why")) },
        )
    }

    private fun row(kind: String, id: String, at: Long, body: JSONObject?) =
        JSONObject().put("kind", kind).put("id", id).put("at", at).put("body", body ?: JSONObject.NULL)

    /** A code that lets one more device in, and until when. */
    suspend fun code(home: Home): Pair<String, Long> = json(home.server, "POST", "/code", home.token, JSONObject()).run { getString("code") to getLong("until") }

    suspend fun devices(home: Home): List<Device> = devicesFrom(json(home.server, "GET", "/devices", home.token, null).getJSONArray("devices"))

    suspend fun remove(home: Home, device: String) = call(home.server, "DELETE", "/devices/$device", home.token, null) {}

    suspend fun putIcon(home: Home, hash: String, png: ByteArray) = call(home.server, "PUT", "/icons/$hash", home.token, png.toRequestBody("image/png".toMediaType())) {}

    suspend fun icon(home: Home, hash: String): ByteArray = call(home.server, "GET", "/icons/$hash", home.token, null) { it.body!!.bytes() }

    /** Says something whenever another device changed something. Ends with an [IOException] when the connection does. */
    fun listen(home: Home): Listening {
        val words = Channel<Unit>(Channel.CONFLATED)
        val socket = http.newWebSocket(request(home.server, "/live", home.token).build(), object : WebSocketListener() {
            // It is a word at first too, because something may have happened just before.
            override fun onOpen(webSocket: WebSocket, response: Response) = say()
            override fun onMessage(webSocket: WebSocket, text: String) = say()
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                words.close(if (code == 4001) Gone() else IOException("closed with $code"))
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                words.close(when (response?.code) { 401 -> Gone(); Server.TOO_OLD -> TooOld(); else -> t as? IOException ?: IOException(t) })
            }
            private fun say() { words.trySend(Unit) }
        })
        return Listening(words, socket)
    }

    class Listening(val words: Channel<Unit>, private val socket: WebSocket) : AutoCloseable {
        override fun close() {
            socket.close(1000, null)
            words.cancel()
        }
    }

    private suspend fun json(server: String, method: String, path: String, token: String?, body: JSONObject?): JSONObject =
        call(server, method, path, token, body?.toString()?.toRequestBody("application/json".toMediaType())) {
            try { JSONObject(it.body!!.string()) } catch (problem: JSONException) { throw IOException("not an answer from the server", problem) }
        }

    private suspend fun <T> call(server: String, method: String, path: String, token: String?, body: RequestBody?, read: (Response) -> T): T = withContext(Dispatchers.IO) {
        http.newCall(request(server, path, token).method(method, body).build()).execute().use {
            when {
                it.isSuccessful -> read(it)
                it.code == 401 -> throw Gone()
                it.code == 403 -> throw Refused()
                it.code == Server.TOO_OLD -> throw TooOld()
                else -> throw IOException("$method $path said ${it.code}")
            }
        }
    }

    private fun request(server: String, path: String, token: String?) =
        Request.Builder().url(server + path).header(Server.HEADER, "${Server.SPEAKS}").apply { if (token != null) header("Authorization", "Bearer $token") }
}

private fun <T> JSONArray.each(read: JSONObject.() -> T): List<T> = (0 until length()).map { getJSONObject(it).read() }
