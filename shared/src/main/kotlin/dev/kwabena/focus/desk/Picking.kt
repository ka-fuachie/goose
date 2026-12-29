package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.share.MAC
import dev.kwabena.focus.ui.together
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.typedOnMac

/** One thing to pick. */
data class Pick(
    val key: String,
    val name: String,
    /** What to draw: the app itself, or what is in the group. */
    val apps: List<String>,
    val group: Boolean,
    val on: Boolean,
    /** It is always in, and cannot be taken out. */
    val always: Boolean,
    /** It is on another device too, and both go together. */
    val both: Boolean,
)

/** What to write over [apps], which are not on this Mac. */
internal fun onlyOn(apps: List<String>) = if (apps.none { it.startsWith(MAC) }) "Only on your phone" else "Only on your other devices"

/** Picks what is in the group of a [draft]. */
class Picking(private val draft: Draft, private val face: Face) {
    private val config = draft.config
    private val group = draft.group
    private val fixed = if (group.kind == Kind.Open) face.fixed.sortedBy(face::name) else emptyList()
    private val open = config.groups.filter { it.kind == Kind.Open && it.id != group.id }.flatMap { open -> config.apps(open.id).map { it to open.name } }.toMap()
    private val here = fixed + (face.here - face.fixed).filter { group.kind != Kind.Everything || it !in open }
    private val there = face.there.filter { group.kind != Kind.Everything || it !in open }
    /** Apps of other devices that are the same as one here. */
    private val twins = there.filter { face.alike(it) in here }.groupBy(face::alike)
    private var split = twins.filter { (app, others) -> app !in fixed && (others + app).any { it in group.apps } && !(others + app).all { it in group.apps } }.keys
    private val others = config.canHold(group.id).filter { !it.empty }.associateBy { GROUP + it.id }
    private var chosen: List<String> = group.apps.toList() + group.groups.map { GROUP + it }
    /** Chosen ones first when it opens, and they stay put after that. */
    private val order = others.keys.toList() + group.apps.filter { it !in here && it !in there }.sortedBy(face::name) + here.sortedBy { it !in group.apps }
    /** Closed today whatever is picked, because letting go of them waits. */
    private val held = if (group.kind != Kind.Picked) emptySet() else face.today(config.change(group.id) { it.copy(apps = emptySet(), groups = emptySet()) }).apps(group.id)

    val title = when (group.kind) { Kind.Picked -> "What counts"; Kind.Everything -> "What to leave out"; Kind.Open -> "What stays open" }

    private fun name(key: String) = others[key]?.name ?: face.name(key)
    private fun both(key: String) = if (key in split) listOf(key) else listOf(key) + twins[key].orEmpty()
    private fun typed(search: String) = typedOnMac(search, there.toSet())

    private fun pick(key: String) = Pick(
        key, name(key), others[key]?.let { config.apps(it.id).sorted() } ?: listOf(key), key in others,
        on = key in fixed || key in chosen, always = key in fixed, both = key in twins && key !in split,
    )

    /** What fits [search]: an address that was typed, and what is here. */
    fun shown(search: String): List<Pick> = typed(search).let { typed ->
        (listOfNotNull(typed) + chosen.filter { it !in there && it !in here } + order).distinct().filter { it == typed || name(it).contains(search.trim(), ignoreCase = true) }.map(::pick)
    }

    /** What is only on other devices. */
    fun away(search: String): List<Pick> = there.filter { app -> twins.none { (here, others) -> app in others && here !in split } && name(app).contains(search.trim(), ignoreCase = true) }.map(::pick)
    val awayTitle: String get() = onlyOn(there)

    fun toggle(key: String) {
        if (key in fixed) return
        chosen = if (key in chosen) chosen - both(key).toSet() else (chosen + both(key)).distinct()
    }

    /** From now on [key] is only the one here. */
    fun separate(key: String) { if (key in twins) split = split + key }

    /** Takes what was typed, when that is an address. */
    fun take(search: String): Boolean {
        chosen = (chosen + (typed(search) ?: return false)).distinct()
        return true
    }

    private val all: List<String> get() = (chosen.filter { it !in others } + chosen.flatMap { key -> others[key]?.let { config.apps(it.id) }.orEmpty() }).distinct()

    val count: String get() {
        val count = (fixed + chosen).map { app -> twins.keys.firstOrNull { it !in split && app in twins.getValue(it) } ?: app }.distinct().size
        return when (group.kind) {
            Kind.Picked -> if (count == 0) "Pick what drains you" else "$count chosen"
            Kind.Everything -> if (count == 0) "Nothing left out" else "$count left out"
            Kind.Open -> "$count never close"
        }
    }

    val note: String get() {
        val leaving = held - all.toSet()
        val clash = if (group.kind == Kind.Picked) all.filter { it in open } else emptyList()
        return when {
            leaving.size == 1 -> "${face.name(leaving.first())} opens up at 04:00"
            leaving.isNotEmpty() -> "${leaving.size} open up at 04:00"
            clash.size == 1 -> "${face.name(clash[0])} stays open, it is in ${open[clash[0]]}"
            clash.isNotEmpty() -> "${clash.size} stay open, they are in ${clash.mapNotNull { open[it] }.distinct().together()}"
            chosen.any { it in twins && it !in split } -> "Also on your phone. Right-click an app to pick just one"
            else -> ""
        }
    }

    fun done(search: String) {
        take(search)
        draft.pick(chosen.filter { it !in others }.toSet(), chosen.filter { it in others }.map { it.removePrefix(GROUP) }.toSet())
    }

    private companion object { const val GROUP = "group:" }
}
