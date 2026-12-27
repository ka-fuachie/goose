package dev.kwabena.focus.watch

import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Status

/**
 * An app on screen. [floating] is a small video window that stays when you leave the app.
 * [browser] is set when it is really a website, open in that browser.
 */
data class Seen(val app: String, val floating: Boolean = false, val browser: String? = null)

/** What the watcher can do to the phone. */
interface Hands {
    /** Opens the block screen over [app]. */
    fun block(app: String)
    /** Opens a page in [browser] that says [app] is closed. */
    fun turnAway(browser: String, app: String)
    fun home()
    /** Closes the floating window of [app]. */
    fun dismiss(app: String)
    fun warn(app: String)
    fun unwarn()
    /** Asks for [Watcher.tick] after [delay], in place of any earlier request. */
    fun wake(delay: Long)
}

/** Where the watcher writes down what it sees, and asks what is open. */
interface Keeper {
    fun now(): Long
    fun status(app: String, now: Long): Status?
    /** Returns a key for [extendUse] and [endUse]. */
    fun startUse(app: String, now: Long): Int
    fun extendUse(key: Int, now: Long)
    fun endUse(key: Int, now: Long)
    /** [app] was closed, or would not open. */
    fun stopped(app: String, now: Long)
    /** It is still watching. */
    fun watched(now: Long)
}

/** Records what is on screen and closes what should be closed. Knows nothing about the system it runs on. */
class Watcher(private val keeper: Keeper, private val hands: Hands) {
    private var seen = emptyList<Seen>()
    private val uses = mutableMapOf<String, Int>()
    private val blockedAt = mutableMapOf<String, Long>()
    private var warned: String? = null
    private var savedAt = 0L

    fun see(apps: List<Seen>) {
        seen = apps
        tick()
    }

    fun tick() {
        val now = keeper.now()
        val gone = uses.keys - seen.map { it.app }.toSet()
        gone.forEach { end(it, now) }
        blockedAt.keys.retainAll(seen.map { it.app }.toSet())

        var next = now + CALM
        for (one in seen) {
            uses[one.app]?.let { keeper.extendUse(it, now) }
            val status = keeper.status(one.app, now)
            if (status?.closed != null) {
                end(one.app, now)
                close(one, now)
                next = minOf(next, now + SECOND)
                continue
            }
            if (one.app !in uses) uses[one.app] = keeper.startUse(one.app, now)
            if (status == null) continue

            next = minOf(next, now + BUSY, status.next)
            val left = status.left ?: continue
            if (left > WARNING) {
                next = minOf(next, now + left - WARNING)
                if (warned == one.app) unwarn()
            } else if (warned == null && !one.floating) {
                // One at a time. Two beside each other would take turns otherwise.
                warned = one.app
                hands.warn(one.app)
            }
        }
        if (warned != null && warned !in uses) unwarn()

        if (now - savedAt >= SAVE) {
            savedAt = now
            keeper.watched(now)
        }
        hands.wake(maxOf(next - now, MIN_WAIT))
    }

    /** The screen went off or the service is stopping. */
    fun rest() {
        val now = keeper.now()
        uses.keys.toList().forEach { end(it, now) }
        seen = emptyList()
        if (warned != null) unwarn()
        keeper.watched(now)
    }

    private fun close(one: Seen, now: Long) {
        val first = blockedAt.getOrPut(one.app) {
            keeper.stopped(one.app, now)
            now
        }
        when {
            one.floating -> hands.dismiss(one.app)
            first == now -> if (one.browser != null) hands.turnAway(one.browser, one.app) else hands.block(one.app)
            // Still there after the block screen opened, for example beside another app in split screen.
            // A browser needs longer to open a page.
            now - first >= (if (one.browser != null) PAGE else STUCK) -> {
                // First, because a Mac looks again right away.
                blockedAt -= one.app
                hands.home()
            }
        }
    }

    private fun end(app: String, now: Long) {
        uses.remove(app)?.let { keeper.endUse(it, now) }
        if (warned == app) unwarn()
    }

    private fun unwarn() {
        warned = null
        hands.unwarn()
    }

    companion object {
        const val WARNING = MINUTE
        /** How often use is saved while a limited app is open, and otherwise. */
        const val BUSY = 5 * SECOND
        const val CALM = 30 * SECOND
        private const val SAVE = 25 * SECOND
        /**
         * How long an app may stay after its block screen was opened. A busy phone can take a second or two to show it,
         * and going home then would hide the block screen, or whatever was opened since.
         */
        private const val STUCK = 3 * SECOND
        private const val PAGE = 5 * SECOND
        private const val MIN_WAIT = 100L
    }
}
