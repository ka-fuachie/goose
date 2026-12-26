package dev.kwabena.focus.share

import dev.kwabena.focus.ui.together

/** What the phone and the Mac both know about the server. Its README says when [SPEAKS] goes up. */
object Server {
    /** Sent along with every request. */
    const val HEADER = "Goose-Speaks"
    const val SPEAKS = 1

    /** The answer to an app that is too old. */
    const val TOO_OLD = 426
    const val JOIN_TOO_OLD = "This Goose is too old for your server. Update it first."
    const val UPDATE = "Update to keep sharing"

    /** Settings that are longer than this stay here. The server does not take them, and may refuse what goes along with them too. */
    const val LARGEST_SETTINGS = 1024 * 1024

    /** Why a device is not in step although the server answers, or null when it is. [here] is "phone" or "Mac". */
    fun stuck(settings: Boolean, clock: Boolean, here: String): String? = when {
        settings -> "Not in step. The server did not take the last change to your limits, so this $here goes on with its own."
        clock -> "Not in step. The clock of this $here is off, so what is used here does not get to the others."
        else -> null
    }

    /** [others] are the kinds of the other devices, "phone" or "mac", and [since] a time or a day. */
    fun missing(others: List<String>, since: String): String = "Your limits still work here, but nothing has come from ${name(others)} since $since."

    /** The same where there is less room. */
    fun missingShort(others: List<String>, since: String): String =
        when (others.distinct().singleOrNull()) { "phone" -> "No phone time since $since"; "mac" -> "No Mac time since $since"; else -> "Nothing came since $since" }

    private fun name(others: List<String>) = if (others.isEmpty()) "your other devices"
        else others.groupBy { it }.entries.sortedByDescending { it.key }.map { (kind, all) -> (if (kind == "mac") "your Mac" else "your phone") + if (all.size > 1) "s" else "" }.together()
}
