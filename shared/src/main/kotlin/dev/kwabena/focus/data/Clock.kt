package dev.kwabena.focus.data

/** What the phone or Mac says. Split out so tests can lie about it. */
interface SystemTime {
    val wall: Long
    /** Time since it started. It cannot be changed in settings. */
    val elapsed: Long
    val boot: Int
    /** The network sets the clock, so it can be trusted. */
    val automatic: Boolean
    /** Like Africa/Accra. */
    val zoneName: String
}

data class Anchor(val boot: Int, val offset: Long, val zoneName: String)

/**
 * The time, without letting a changed clock end a break or start a new day.
 *
 * While the system sets its own clock, this follows it. When someone sets the clock by hand, this keeps counting from the
 * last moment it was trusted, until the clock is automatic again or it restarts.
 */
class Clock(private val system: SystemTime, saved: Anchor?, private val save: (Anchor) -> Unit) {
    private var anchor = saved?.takeIf { it.boot == system.boot } ?: fresh().also(save)

    private fun fresh() = Anchor(system.boot, system.wall - system.elapsed, system.zoneName)

    private fun follow() {
        if (!system.automatic) return
        val now = fresh()
        val moved = kotlin.math.abs(now.offset - anchor.offset) > DRIFT || now.zoneName != anchor.zoneName
        if (moved) {
            anchor = now
            save(now)
        }
    }

    fun now(): Long {
        follow()
        return anchor.offset + system.elapsed
    }

    /** Another clock, that nobody here can change, says it is [time]. It counts for more than one that was set by hand. */
    fun agree(time: Long) {
        if (system.automatic || kotlin.math.abs(time - now()) <= FAR) return
        anchor = Anchor(system.boot, time - system.elapsed, anchor.zoneName)
        save(anchor)
    }

    val zoneName: String
        get() {
            follow()
            return anchor.zoneName
        }

    /** Turns a time from the system's own records into this clock's time. */
    fun fromWall(wall: Long): Long = wall - (system.wall - system.elapsed) + anchor.offset

    /** Turns this clock's time into the system's, for setting an alarm. */
    fun toWall(time: Long): Long = time - anchor.offset + (system.wall - system.elapsed)

    private companion object {
        const val DRIFT = 2_000L
        const val FAR = 5_000L
    }
}
