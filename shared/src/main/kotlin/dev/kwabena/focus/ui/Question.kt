package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.History
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Zone
import dev.kwabena.focus.rules.catchers
import dev.kwabena.focus.rules.unsorted

/** What to ask about an app that is closed with everything else, although nobody thought of it. */
data class Question(
    val app: String,
    val title: String,
    /** With the parts that matter between stars. */
    val why: String,
    /** The same where there is less room. */
    val brief: String,
    /** What comes of letting it count, and of leaving it out. */
    val count: String,
    val leave: String,
    val closed: Boolean,
)

/** What to ask about [app], or null when there is nothing to ask. */
fun question(app: String, name: String, rules: Rules, config: Config, history: History, zone: Zone, now: Long): Question? {
    if (!config.unsorted(app)) return null
    val status = rules.app(app, config, history, now) ?: return null
    // The one that closed it, or else the one that closes first.
    val group = config.find(status.by.orEmpty()) ?: config.catchers().minBy { rules.group(it.id, config, history, now).left ?: Long.MAX_VALUE }
    val reason = status.closed
    if (reason == null) {
        val limits = config.describe(group.id).replace("every hour", "an hour").replaceFirstChar { it.lowercase() }
        return Question(
            app, "Should $name count?", "It is in *${group.name}*, because you never left it out.", "It is in ${group.name}, because you never left it out",
            "In ${group.name}, $limits", "Its time does not count", closed = false,
        )
    }
    val until = when (reason) {
        is Reason.Day -> "closed until tomorrow"
        is Reason.Night -> "closed until morning"
        Reason.Focus -> "closed until you stop"
        is Reason.Gate -> "closed until your morning focus"
        is Reason.Shut -> "closed until ${untilWhen(reason.until, now, rules.days(config), zone)}"
        is Reason.Break, is Reason.Window -> "closed until ${clockTime(reason.until!!, zone)}"
    }
    return Question(
        app, "$name was never sorted", "*${group.name}* is $until, and $name with it.", "${group.name} is $until, and $name with it",
        until.replaceFirstChar { it.uppercase() }, "Opens now", closed = true,
    )
}

/** How many apps are left to sort, for the top of the list. */
fun leftToSort(count: Int): Pair<String, String> = when (count) {
    0 -> "That was" to "all of them"
    1 -> "1 app left" to "to sort"
    else -> "$count apps left" to "to sort"
}

/** What was just said about the apps called [names]. */
fun answered(names: List<String>, answer: Answer): String {
    val one = names.size == 1
    return (names.singleOrNull() ?: "${names.size} apps") + when (answer) {
        Answer.Count -> if (one) " counts now" else " count now"
        Answer.Leave -> if (one) " is left out" else " are left out"
        Answer.Essential -> if (one) " is essential" else " are essential"
    }
}
