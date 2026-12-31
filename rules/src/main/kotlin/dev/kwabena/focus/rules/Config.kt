package dev.kwabena.focus.rules

/** Apps and sites that belong together. [apps] holds package names, and sites as "site:example.com". */
data class Group(
    val id: String,
    val name: String,
    val apps: Set<String>,
    /** Groups inside this one. */
    val groups: Set<String> = emptySet(),
    val kind: Kind = Kind.Picked,
) {
    enum class Kind {
        /** What was picked and nothing else. */
        Picked,
        /** Everything, except what was picked. */
        Everything,
        /** What was picked is never closed, whatever other groups say. */
        Open,
    }

    val empty get() = kind != Kind.Everything && apps.isEmpty() && groups.isEmpty()
}

/** Time spent in the group [counts] closes the group [closes]. */
data class Limit(
    val id: String,
    val counts: String,
    val closes: String,
    val allow: Long,
    val back: Back,
)

/** How a used up limit opens again. */
sealed interface Back {
    /** After [away] without using it. A visit cut short is forgotten after the same time. */
    data class Break(val away: Long) : Back

    /** When [length] has passed since the first use. The next use after that starts a new window. */
    data class Window(val length: Long) : Back

    /** When the next day starts. */
    data object Morning : Back
}

/**
 * The groups in [closes] stay closed each day until [focus] is done.
 * Focus from [early] before the day starts counts too, for days that begin before dawn.
 */
data class Gate(val on: Boolean, val closes: Set<String>, val focus: Long, val early: Long = 2 * HOUR)

/**
 * The evening side of the gate: the groups in [closes] close at [from] and stay closed until the next day starts.
 * [from] is counted from the midnight before, so 00:30 is 24 hours and a half.
 */
data class Night(val on: Boolean, val closes: Set<String>, val from: Long) {
    companion object {
        const val STEP = 15 * MINUTE
        val TIMES = 18 * HOUR..27 * HOUR + 45 * MINUTE
    }
}

data class Passes(val perWeek: Int, val length: Long)

/** Everything the user can set. */
data class Config(
    val groups: List<Group>,
    val limits: List<Limit>,
    val gate: Gate,
    val passes: Passes,
    /** Groups that close while focus is running. */
    val focusCloses: Set<String>,
    /** What the focus timer counts down from. */
    val focusLength: Long,
    val dayStartHour: Int,
    /** Apps that may stay in a group with everything in it. They were asked about, so they are not asked about again. */
    val sorted: Set<String> = emptySet(),
    /** Null until somebody set it, which is the same as off. An app from before it leaves it out too, see [keepNew]. */
    val night: Night? = null,
    /** How long a break after focus is. Null until somebody set it, and the same about an app from before it. */
    val rest: Long? = null,
) {
    /** What there is to set in the evening. It starts out with the groups that wait in the morning. */
    val evening: Night get() = night ?: Night(false, gate.closes, 22 * HOUR + 30 * MINUTE)

    val restLength: Long get() = rest ?: REST

    /** [rest] set to this, which is not a change when it was that long already. */
    fun rests(length: Long) = if (length == restLength) this else copy(rest = length)

    /** Whether [other] closes and opens exactly the same. How long focus and a break take is up to whoever starts them. */
    fun closesLike(other: Config) = copy(focusLength = other.focusLength, rest = other.rest) == other

    /** Without anything that closes [group] at a time of day or during focus. */
    fun unclosed(group: String) = copy(gate = gate.copy(closes = gate.closes - group), night = night?.let { it.copy(closes = it.closes - group) }, focusCloses = focusCloses - group)

    fun find(group: String): Group? = groups.firstOrNull { it.id == group }

    /** What was picked in [group], in the groups inside it too. */
    fun apps(group: String): Set<String> = picks(group, mutableSetOf())

    private fun picks(id: String, seen: MutableSet<String>): Set<String> {
        val group = find(id)?.takeIf { seen.add(id) } ?: return emptySet()
        return group.apps + group.groups.filter { find(it)?.kind == Group.Kind.Picked }.flatMap { picks(it, seen) }
    }

    /** The group that keeps [app] open, if one does. */
    fun opener(app: String): Group? = groups.firstOrNull { it.kind == Group.Kind.Open && app in apps(it.id) }

    /** Whether time in [app] counts for [group], and [app] closes with it. */
    fun covers(group: String, app: String): Boolean = when (find(group)?.kind) {
        Group.Kind.Picked -> app in apps(group)
        Group.Kind.Everything -> app !in apps(group)
        Group.Kind.Open, null -> false
    } && opener(app) == null

    fun groupsWith(app: String): Set<String> = groups.filter { covers(it.id, app) }.map { it.id }.toSet()

    /** Whether time on [site] is time in [browser] too. Not when the site was let out of the group the browser is in. */
    fun countsBrowser(browser: String, site: String): Boolean =
        opener(site) == null && groupsWith(browser).any { find(it)?.kind == Group.Kind.Picked || covers(it, site) }

    /** Groups that [group] could hold without ending up inside itself. */
    fun canHold(group: String): List<Group> = groups.filter { it.id != group && it.kind == Group.Kind.Picked && !holds(it.id, group, mutableSetOf()) }

    private fun holds(outer: String, inner: String, seen: MutableSet<String>): Boolean =
        seen.add(outer) && find(outer)?.groups.orEmpty().any { it == inner || holds(it, inner, seen) }

    fun change(group: String, change: (Group) -> Group) = copy(groups = groups.map { if (it.id == group) change(it) else it })

    /** The limits a group can have, one of each. Null when it has none of that kind. */
    fun visit(group: String): Limit? = limits.firstOrNull { it.closes == group && it.back is Back.Break }
    fun window(group: String): Limit? = limits.firstOrNull { it.closes == group && it.back is Back.Window }
    fun day(group: String): Limit? = limits.firstOrNull { it.closes == group && it.back is Back.Morning }

    /** [group] with exactly these limits. Null leaves one out. */
    fun limited(group: Group, visit: Pair<Long, Long>?, window: Pair<Long, Long>?, day: Long?): Config {
        val id = group.id
        fun limit(kind: String, allow: Long, back: Back) = Limit("$id-$kind", id, id, allow, back)
        return copy(
            groups = if (groups.any { it.id == id }) groups.map { if (it.id == id) group else it } else groups + group,
            limits = limits.filter { it.closes != id } + listOfNotNull(
                visit?.let { (allow, away) -> limit("visit", allow, Back.Break(away)) },
                window?.let { (allow, length) -> limit("window", allow, Back.Window(length)) },
                day?.let { limit("day", it, Back.Morning) },
            ),
        ).tidy()
    }

    /** Limits in the order of their groups, so the same settings are always equal. */
    internal fun tidy(): Config {
        val place = groups.withIndex().associate { it.value.id to it.index }
        return copy(limits = limits.sortedWith(compareBy({ place[it.closes] ?: groups.size }, { kind(it.back) })))
    }

    private fun kind(back: Back) = when (back) {
        is Back.Break -> 0
        is Back.Window -> 1
        Back.Morning -> 2
    }

    /** Takes [group] back in as it is in [from]. */
    fun with(group: String, from: Config): Config {
        val order = from.groups.map { it.id }
        return copy(
            groups = (groups + from.groups.filter { it.id == group }).sortedBy { order.indexOf(it.id).let { place -> if (place < 0) order.size else place } },
            limits = limits + from.limits.filter { it.closes == group },
            gate = if (group in from.gate.closes) gate.copy(closes = gate.closes + group) else gate,
            focusCloses = if (group in from.focusCloses) focusCloses + group else focusCloses,
            night = if (group in from.night?.closes.orEmpty()) night?.let { it.copy(closes = it.closes + group) } else night,
        ).tidy()
    }

    fun without(group: String) = copy(
        groups = groups.filter { it.id != group }.map { it.copy(groups = it.groups - group) },
        limits = limits.filter { it.closes != group && it.counts != group },
    ).unclosed(group)

    companion object {
        const val SOCIAL = "social"
        const val ESSENTIALS = "essentials"
        const val VISIT = "social-visit"
        const val DAY = "social-day"
        const val REST = 5 * MINUTE

        fun first(apps: Set<String> = emptySet()) = Config(
            groups = listOf(Group(SOCIAL, "Social", apps)),
            limits = listOf(
                Limit(VISIT, SOCIAL, SOCIAL, 5 * MINUTE, Back.Break(5 * MINUTE)),
                Limit(DAY, SOCIAL, SOCIAL, 45 * MINUTE, Back.Morning),
            ),
            gate = Gate(on = true, closes = setOf(SOCIAL), focus = 10 * MINUTE),
            passes = Passes(perWeek = 2, length = 5 * MINUTE),
            focusCloses = setOf(SOCIAL),
            focusLength = 10 * MINUTE,
            dayStartHour = 4,
        )
    }
}
