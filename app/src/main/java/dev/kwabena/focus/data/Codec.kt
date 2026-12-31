package dev.kwabena.focus.data

import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Gate
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Limit
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.Passes
import org.json.JSONArray
import org.json.JSONObject

/** Settings are saved whole, as one JSON document for each moment they changed. */
fun Config.toJson(): String = json().toString()

private fun Config.json(): JSONObject = JSONObject()
    .put("groups", JSONArray(groups.map { group ->
        JSONObject().put("id", group.id).put("name", group.name).put("apps", JSONArray(group.apps.sorted())).apply {
            if (group.groups.isNotEmpty()) put("groups", JSONArray(group.groups.sorted()))
            if (group.kind != Group.Kind.Picked) put("kind", group.kind.name)
        }
    }))
    .put("limits", JSONArray(limits.map { limit ->
        JSONObject()
            .put("id", limit.id)
            .put("counts", limit.counts)
            .put("closes", limit.closes)
            .put("allow", limit.allow)
            .apply {
                when (val back = limit.back) {
                    is Back.Break -> put("away", back.away)
                    is Back.Window -> put("window", back.length)
                    // No value means it comes back in the morning.
                    Back.Morning -> Unit
                }
            }
    }))
    .put("gate", JSONObject().put("on", gate.on).put("closes", JSONArray(gate.closes.sorted())).put("focus", gate.focus).put("early", gate.early))
    .put("passes", JSONObject().put("perWeek", passes.perWeek).put("length", passes.length))
    .put("focusCloses", JSONArray(focusCloses.sorted()))
    .put("focusLength", focusLength)
    .put("dayStartHour", dayStartHour)
    .apply { if (sorted.isNotEmpty()) put("sorted", JSONArray(sorted.sorted())) }
    .apply { night?.let { put("night", JSONObject().put("on", it.on).put("closes", JSONArray(it.closes.sorted())).put("from", it.from)) } }
    .apply { rest?.let { put("rest", it) } }

/** The settings now and later, the way devices send them to each other. */
fun List<Dated>.toBody(): JSONObject = JSONObject().put("list", JSONArray(map { JSONObject().put("from", it.from).put("config", it.config.json()) }))

fun datedFrom(body: JSONObject): List<Dated> = body.getJSONArray("list").objects { Dated(getLong("from"), configFromJson(getJSONObject("config").toString())) }

fun configFromJson(text: String): Config = JSONObject(text).run {
    Config(
        groups = getJSONArray("groups").objects {
            Group(
                getString("id"), getString("name"), getJSONArray("apps").strings(), optJSONArray("groups")?.strings().orEmpty(),
                Group.Kind.valueOf(optString("kind", Group.Kind.Picked.name)),
            )
        },
        limits = getJSONArray("limits").objects {
            Limit(
                id = getString("id"),
                counts = getString("counts"),
                closes = getString("closes"),
                allow = getLong("allow"),
                back = when {
                    has("away") -> Back.Break(getLong("away"))
                    has("window") -> Back.Window(getLong("window"))
                    else -> Back.Morning
                },
            )
        },
        gate = getJSONObject("gate").run {
            // It was a single group before there could be more.
            val closes = optJSONArray("closes")?.strings() ?: setOf(getString("closes"))
            Gate(getBoolean("on"), closes, getLong("focus"), getLong("early"))
        },
        passes = getJSONObject("passes").run { Passes(getInt("perWeek"), getLong("length")) },
        focusCloses = getJSONArray("focusCloses").strings(),
        focusLength = getLong("focusLength"),
        dayStartHour = getInt("dayStartHour"),
        sorted = optJSONArray("sorted")?.strings().orEmpty(),
        night = optJSONObject("night")?.run { Night(getBoolean("on"), getJSONArray("closes").strings(), getLong("from")) },
        rest = if (has("rest")) getLong("rest") else null,
    )
}

private fun <T> JSONArray.objects(read: JSONObject.() -> T): List<T> = (0 until length()).map { getJSONObject(it).read() }
private fun JSONArray.strings(): Set<String> = (0 until length()).map { getString(it) }.toSet()
