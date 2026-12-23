package dev.kwabena.focus.data

import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Gate
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Limit
import dev.kwabena.focus.rules.Passes
import org.json.JSONArray
import org.json.JSONObject

/** Settings are saved whole, as one JSON document for each moment they changed. */
fun Config.toJson(): String = JSONObject()
    .put("groups", JSONArray(groups.map { JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps.sorted())) }))
    .put("limits", JSONArray(limits.map { limit ->
        JSONObject()
            .put("id", limit.id)
            .put("counts", limit.counts)
            .put("closes", limit.closes)
            .put("allow", limit.allow)
            // No value means it comes back in the morning.
            .apply { (limit.back as? Back.Break)?.let { put("away", it.away) } }
    }))
    .put("gate", JSONObject().put("on", gate.on).put("closes", gate.closes).put("focus", gate.focus).put("early", gate.early))
    .put("passes", JSONObject().put("perWeek", passes.perWeek).put("length", passes.length))
    .put("focusCloses", JSONArray(focusCloses.sorted()))
    .put("focusLength", focusLength)
    .put("dayStartHour", dayStartHour)
    .toString()

fun configFromJson(text: String): Config = JSONObject(text).run {
    Config(
        groups = getJSONArray("groups").objects { Group(getString("id"), getString("name"), getJSONArray("apps").strings()) },
        limits = getJSONArray("limits").objects {
            Limit(
                id = getString("id"),
                counts = getString("counts"),
                closes = getString("closes"),
                allow = getLong("allow"),
                back = if (has("away")) Back.Break(getLong("away")) else Back.Morning,
            )
        },
        gate = getJSONObject("gate").run { Gate(getBoolean("on"), getString("closes"), getLong("focus"), getLong("early")) },
        passes = getJSONObject("passes").run { Passes(getInt("perWeek"), getLong("length")) },
        focusCloses = getJSONArray("focusCloses").strings(),
        focusLength = getLong("focusLength"),
        dayStartHour = getInt("dayStartHour"),
    )
}

private fun <T> JSONArray.objects(read: JSONObject.() -> T): List<T> = (0 until length()).map { getJSONObject(it).read() }
private fun JSONArray.strings(): Set<String> = (0 until length()).map { getString(it) }.toSet()
