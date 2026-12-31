package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.rules.MINUTE

private fun kindOf(group: Group) = when (group.kind) {
    Kind.Picked -> "only some apps"
    Kind.Everything -> "everything"
    Kind.Open -> "never closed"
}

/** What is different in [after], one line for each thing. [name] tells what to call an app. */
fun differences(before: Config, after: Config, name: (String) -> String): List<String> = buildList {
    for (group in before.groups) if (after.find(group.id) == null) add("Deleted ${group.name}")
    for (group in after.groups) {
        val was = before.find(group.id)
        val id = group.id
        if (was == null) {
            add("Made ${group.name}, ${after.describe(id).replaceFirstChar { it.lowercase() }}")
            continue
        }
        if (was.name != group.name) add("${was.name} is now called ${group.name}")
        if (was.kind != group.kind) add("${group.name}: ${kindOf(was)} → ${kindOf(group)}")
        else {
            fun list(apps: Set<String>, groups: Set<String>, from: Config) = (groups.mapNotNull { from.find(it)?.name } + apps.map(name).sorted()).together()
            val more = list(group.apps - was.apps, group.groups - was.groups, after)
            val less = list(was.apps - group.apps, was.groups - group.groups, before)
            val (plus, minus) = when (group.kind) {
                Kind.Picked -> "added" to "took out"
                Kind.Everything -> "left out" to "no longer leaves out"
                Kind.Open -> "keeps open" to "no longer keeps open"
            }
            if (more.isNotEmpty()) add("${group.name}: $plus $more")
            if (less.isNotEmpty()) add("${group.name}: $minus $less")
        }
        val then = before.limitWords(id)
        val now = after.limitWords(id)
        for ((old, new) in then.zip(now)) when {
            old == new -> Unit
            old == null -> add("${group.name}: added $new")
            new == null -> add("${group.name}: no more $old")
            else -> add("${group.name}: $old → $new")
        }
        if ((id in before.focusCloses) != (id in after.focusCloses)) add("${group.name}: ${if (id in after.focusCloses) "closes" else "stays open"} while you focus")
        if ((id in before.gate.closes) != (id in after.gate.closes)) add("${group.name}: ${if (id in after.gate.closes) "waits" else "no longer waits"} for the morning focus")
        if ((id in before.night?.closes.orEmpty()) != (id in after.night?.closes.orEmpty())) add("${group.name}: ${if (id in after.night?.closes.orEmpty()) "closes" else "no longer closes"} in the evening")
    }
    (after.sorted - before.sorted).let { if (it.isNotEmpty()) add("${it.map(name).sorted().together()} ${if (it.size == 1) "counts" else "count"}") }
    (before.sorted - after.sorted).let { if (it.isNotEmpty()) add("Not sorted any more: ${it.map(name).sorted().together()}") }
    if (before.gate.on != after.gate.on) add("Morning gate ${if (after.gate.on) "on" else "off"}")
    if (before.gate.focus != after.gate.focus) add("Morning gate: ${before.gate.focus / MINUTE} min → ${after.gate.focus / MINUTE} min")
    if (before.focusLength != after.focusLength) add("Focus: ${before.focusLength / MINUTE} min → ${after.focusLength / MINUTE} min")
    if (before.restLength != after.restLength) add("Breaks: ${before.restLength / MINUTE} min → ${after.restLength / MINUTE} min")
    if (before.evening.on != after.evening.on) add("Wind-down ${if (after.evening.on) "on" else "off"}")
    if (before.evening.from != after.evening.from) add("Wind-down: ${clockOf(before.evening.from)} → ${clockOf(after.evening.from)}")
    if (before.passes.perWeek != after.passes.perWeek) add("Passes: ${before.passes.perWeek} → ${after.passes.perWeek} a week")
    if (before.passes.length != after.passes.length) add("Passes: ${before.passes.length / MINUTE} min → ${after.passes.length / MINUTE} min each")
}
