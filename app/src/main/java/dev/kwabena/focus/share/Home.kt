package dev.kwabena.focus.share

import dev.kwabena.focus.rules.Dated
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
    /** Since when the server says that this version is too old. */
    val old: Long? = null,
) {
    val host get() = server.substringAfter("://")
    val others get() = devices.filter { it.id != device }

    fun toJson(): String = JSONObject().put("server", server).put("device", device).put("token", token).put("joined", joined)
        .put("devices", JSONArray(devices.map { JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("seen", it.seen) }))
        .put("leaving", JSONObject(leaving)).put("old", old).toString()

    companion object {
        fun from(text: String): Home = JSONObject(text).run {
            val leaving = getJSONObject("leaving")
            Home(
                getString("server"), getString("device"), getString("token"), getLong("joined"), devicesFrom(getJSONArray("devices")),
                leaving.keys().asSequence().associateWith { leaving.getLong(it) },
                if (has("old")) getLong("old") else null,
            )
        }
    }
}

fun devicesFrom(list: JSONArray): List<Device> =
    (0 until list.length()).map { list.getJSONObject(it).run { Device(getString("id"), getString("name"), getString("kind"), getLong("seen")) } }

/** The settings as the server has them. [seq] says which version. */
data class Agreed(val seq: Long, val list: List<Dated>)
