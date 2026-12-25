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

    /** [others] are the kinds of the other devices, "phone" or "mac", and [since] a time or a day. */
    fun missing(others: List<String>, since: String): String = "Your limits still work here, but nothing has come from ${name(others)} since $since."

    /** The same where there is less room. */
    fun missingShort(others: List<String>, since: String): String =
        when (others.distinct().singleOrNull()) { "phone" -> "No phone time since $since"; "mac" -> "No Mac time since $since"; else -> "Nothing came since $since" }

    private fun name(others: List<String>) = if (others.isEmpty()) "your other devices"
        else others.groupBy { it }.entries.sortedByDescending { it.key }.map { (kind, all) -> (if (kind == "mac") "your Mac" else "your phone") + if (all.size > 1) "s" else "" }.together()
}
