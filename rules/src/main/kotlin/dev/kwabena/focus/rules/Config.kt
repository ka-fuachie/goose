package dev.kwabena.focus.rules

/** Apps that belong together. [apps] holds package names. */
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

    /** When the next day starts. */
    data object Morning : Back
}

/**
 * The group [closes] stays closed each day until [focus] is done.
 * Focus from [early] before the day starts counts too, for days that begin before dawn.
 */
data class Gate(val on: Boolean, val closes: String, val focus: Long, val early: Long = 2 * HOUR)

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
            gate = Gate(on = true, closes = SOCIAL, focus = 10 * MINUTE),
            passes = Passes(perWeek = 2, length = 5 * MINUTE),
            focusCloses = setOf(SOCIAL),
            focusLength = 10 * MINUTE,
            dayStartHour = 4,
        )
    }
}
