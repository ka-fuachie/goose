package dev.kwabena.focus.data

import java.time.ZoneId

/** What the phone says. Split out so tests can lie about it. */
interface PhoneTime {
    val wall: Long
    /** Time since the phone started. It cannot be changed in settings. */
    val elapsed: Long
    val boot: Int
    /** The network sets the clock, so it can be trusted. */
    val automatic: Boolean
    val zone: ZoneId
}

data class Anchor(val boot: Int, val offset: Long, val zone: String)

/**
 * The time, without letting a changed clock end a break or start a new day.
 *
 * While the phone sets its own clock, this follows it. When someone sets the clock by hand, this keeps counting from the
 * last moment it was trusted, until the clock is automatic again or the phone restarts.
 */
class Clock(private val phone: PhoneTime, saved: Anchor?, private val save: (Anchor) -> Unit) {
    private var anchor = saved?.takeIf { it.boot == phone.boot } ?: fresh().also(save)

    private fun fresh() = Anchor(phone.boot, phone.wall - phone.elapsed, phone.zone.id)

    private fun follow() {
        if (!phone.automatic) return
        val now = fresh()
        val moved = kotlin.math.abs(now.offset - anchor.offset) > DRIFT || now.zone != anchor.zone
        if (moved) {
            anchor = now
            save(now)
        }
    }

    fun now(): Long {
        follow()
        return anchor.offset + phone.elapsed
    }

    /** Another clock, that nobody here can change, says it is [time]. It counts for more than one that was set by hand. */
    fun agree(time: Long) {
        if (phone.automatic || kotlin.math.abs(time - now()) <= FAR) return
        anchor = Anchor(phone.boot, time - phone.elapsed, anchor.zone)
        save(anchor)
    }

    val zone: ZoneId
        get() {
            follow()
            return ZoneId.of(anchor.zone)
        }

    /** Turns a time from the phone's own records into this clock's time. */
    fun fromWall(wall: Long): Long = wall - (phone.wall - phone.elapsed) + anchor.offset

    /** Turns this clock's time into the phone's, for setting an alarm. */
    fun toWall(time: Long): Long = time - anchor.offset + (phone.wall - phone.elapsed)

    private companion object {
        const val DRIFT = 2_000L
        const val FAR = 5_000L
    }
}
