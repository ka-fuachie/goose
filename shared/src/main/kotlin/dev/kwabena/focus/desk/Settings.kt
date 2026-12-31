package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Gate
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Limit
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.Passes

// The same as the phone's Codec.kt, which has tests that it is.

fun Config.toBody(): Body = mapOf(
    "groups" to groups.map { group ->
        buildMap {
            put("id", group.id)
            put("name", group.name)
            put("apps", group.apps.sorted())
            if (group.groups.isNotEmpty()) put("groups", group.groups.sorted())
            if (group.kind != Group.Kind.Picked) put("kind", group.kind.name)
        }
    },
    "limits" to limits.map { limit ->
        buildMap {
            put("id", limit.id)
            put("counts", limit.counts)
            put("closes", limit.closes)
            put("allow", limit.allow)
            when (val back = limit.back) {
                is Back.Break -> put("away", back.away)
                is Back.Window -> put("window", back.length)
                Back.Morning -> Unit
            }
        }
    },
    "gate" to mapOf("on" to gate.on, "closes" to gate.closes.sorted(), "focus" to gate.focus, "early" to gate.early),
    "passes" to mapOf("perWeek" to passes.perWeek, "length" to passes.length),
    "focusCloses" to focusCloses.sorted(),
    "focusLength" to focusLength,
    "dayStartHour" to dayStartHour,
) + (if (sorted.isEmpty()) emptyMap() else mapOf("sorted" to sorted.sorted())) +
    (night?.let { mapOf("night" to mapOf("on" to it.on, "closes" to it.closes.sorted(), "from" to it.from)) }.orEmpty()) + (rest?.let { mapOf("rest" to it) }.orEmpty())

fun configFrom(body: Body) = Config(
    groups = body.bodies("groups").map { group ->
        Group(group.text("id"), group.text("name"), group.texts("apps"), group.texts("groups"), Group.Kind.valueOf(group["kind"] as? String ?: "Picked"))
    },
    limits = body.bodies("limits").map { limit ->
        Limit(
            limit.text("id"), limit.text("counts"), limit.text("closes"), limit.time("allow"),
            limit.timeOrNull("away")?.let { Back.Break(it) } ?: limit.timeOrNull("window")?.let { Back.Window(it) } ?: Back.Morning,
        )
    },
    gate = body.inner("gate").let { Gate(it["on"] == true, (it["closes"] as? String)?.let(::setOf) ?: it.texts("closes"), it.time("focus"), it.time("early")) },
    passes = body.inner("passes").let { Passes(it.time("perWeek").toInt(), it.time("length")) },
    focusCloses = body.texts("focusCloses"),
    focusLength = body.time("focusLength"),
    dayStartHour = body.time("dayStartHour").toInt(),
    sorted = body.texts("sorted"),
    night = if (body["night"] == null) null else body.inner("night").let { Night(it["on"] == true, it.texts("closes"), it.time("from")) },
    rest = body.timeOrNull("rest"),
)

fun List<Dated>.toBody(): Body = mapOf("list" to map { mapOf("from" to it.from, "config" to it.config.toBody()) })
fun datedFrom(body: Body): List<Dated> = body.bodies("list").map { Dated(it.time("from"), configFrom(it.inner("config"))) }
