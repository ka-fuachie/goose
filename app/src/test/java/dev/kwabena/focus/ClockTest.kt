package dev.kwabena.focus

import dev.kwabena.focus.data.Anchor
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.zone
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTest {
    private val time = FakeTime()
    private var saved: Anchor? = null
    private fun clock() = Clock(time, saved) { saved = it }

    @Test fun `follows the phone`() {
        val clock = clock()
        time.pass(MINUTE)
        assertEquals(at(10, 1), clock.now())
    }

    @Test fun `ignores a clock set by hand`() {
        val clock = clock()
        time.automatic = false
        time.wall += 24 * HOUR
        time.pass(MINUTE)
        assertEquals(at(10, 1), clock.now())
    }

    @Test fun `still ignores it after the app restarts`() {
        clock()
        time.automatic = false
        time.wall += 24 * HOUR
        assertEquals(at(10, 0), clock().now())
    }

    @Test fun `trusts it again when it is automatic or the phone restarts`() {
        clock()
        time.automatic = false
        time.wall += HOUR
        time.boot++
        assertEquals(at(11, 0), clock().now())
        time.wall += HOUR
        time.automatic = true
        assertEquals(at(12, 0), clock().now())
    }

    @Test fun `ignores a time zone set by hand`() {
        val clock = clock()
        time.automatic = false
        time.zone = ZoneId.of("Asia/Tokyo")
        assertEquals("Z", clock.zone.id)
        time.automatic = true
        assertEquals("Asia/Tokyo", clock.zone.id)
    }

    @Test fun `converts to and from the phone's time`() {
        val clock = clock()
        time.automatic = false
        time.wall += HOUR
        assertEquals(at(10, 0), clock.fromWall(at(11, 0)))
        assertEquals(at(11, 10), clock.toWall(at(10, 10)))
    }
}
