package dev.kwabena.focus.share

import dev.kwabena.focus.rules.Dated
import java.net.URLDecoder
import org.json.JSONArray
import org.json.JSONObject

/** Another phone or a Mac, or this phone. */
data class Device(val id: String, val name: String, val kind: String, val seen: Long)

/** The server this phone shares its limits through. */
data class Home(
    /** Like https://goose-share.example.workers.dev */
    val server: String,
    /** What the server calls this phone. */
    val device: String,
    val token: String,
    val joined: Long,
    /** All of them, this one too, as of the last time it was asked. */
    val devices: List<Device> = emptyList(),
    /** Devices that will be taken out, and when. */
    val leaving: Map<String, Long> = emptyMap(),
) {
    val host get() = server.substringAfter("://")
    val others get() = devices.filter { it.id != device }

    fun toJson(): String = JSONObject().put("server", server).put("device", device).put("token", token).put("joined", joined)
        .put("devices", JSONArray(devices.map { JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("seen", it.seen) }))
        .put("leaving", JSONObject(leaving)).toString()

    companion object {
        fun from(text: String): Home = JSONObject(text).run {
            val leaving = getJSONObject("leaving")
            Home(
                getString("server"), getString("device"), getString("token"), getLong("joined"), devicesFrom(getJSONArray("devices")),
                leaving.keys().asSequence().associateWith { leaving.getLong(it) },
            )
        }
    }
}

fun devicesFrom(list: JSONArray): List<Device> =
    (0 until list.length()).map { list.getJSONObject(it).run { Device(getString("id"), getString("name"), getString("kind"), getLong("seen")) } }

/** The settings as the server has them. [seq] says which version. */
data class Agreed(val seq: Long, val list: List<Dated>)

/** An app that is on another device. */
data class Elsewhere(val app: String, val device: String, val name: String, val icon: String?)

/** What a link to join says. [secret] is the server's key or a code from another device, and [how] says which. */
data class Invite(val server: String, val how: String, val secret: String) {
    val host get() = server.substringAfter("://")

    companion object {
        /** Reads https://server/join#key=..., or goose://join?server=...&key=..., or null when it is neither. */
        fun from(link: String, secure: Boolean = true): Invite? {
            val text = link.trim()
            val given = pairs(text.substringAfter(if (text.startsWith("goose://join?")) '?' else '#', ""))
            val server = when {
                text.startsWith("goose://join?") -> given["server"].orEmpty()
                "/join#" in text -> text.substringBefore("/join#")
                else -> return null
            }
            val how = listOf("key", "code").firstOrNull { !given[it].isNullOrEmpty() } ?: return null
            if (!SERVER.matches(server) || (secure && !server.startsWith("https://"))) return null
            return Invite(server, how, given.getValue(how))
        }

        private val SERVER = Regex("https?://[A-Za-z0-9.-]+(:[0-9]+)?")

        private fun pairs(text: String): Map<String, String> =
            text.split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    }
}
