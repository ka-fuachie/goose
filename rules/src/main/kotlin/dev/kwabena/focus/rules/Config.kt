package dev.kwabena.focus.rules

/** Apps and sites that belong together. [apps] holds package names, and sites as "site:example.com". */
data class Group(val id: String, val name: String, val apps: Set<String>)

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
) {
    fun groupsWith(app: String): Set<String> = groups.filter { app in it.apps }.map { it.id }.toSet()
    fun apps(group: String): Set<String> = groups.firstOrNull { it.id == group }?.apps.orEmpty()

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
        ).tidy()
    }

    fun without(group: String) = copy(
        groups = groups.filter { it.id != group },
        limits = limits.filter { it.closes != group && it.counts != group },
        gate = gate.copy(closes = gate.closes - group),
        focusCloses = focusCloses - group,
    )

    companion object {
        const val SOCIAL = "social"
        const val VISIT = "social-visit"
        const val DAY = "social-day"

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
