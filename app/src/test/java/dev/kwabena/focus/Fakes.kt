package dev.kwabena.focus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.SystemTime
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

const val LOOPS = "app.loops"
const val CHIRP = "app.chirp"
const val MAPS = "app.maps"

/** Tuesday 22 December 2026 unless another day is given. */
fun at(hour: Int, minute: Int, second: Int = 0, day: Int = 22): Long =
    LocalDateTime.of(2026, 12, day, hour, minute, second).toInstant(ZoneOffset.UTC).toEpochMilli()

class FakeTime(start: Long = at(10, 0)) : SystemTime {
    override var wall = start
    override var elapsed = 1_000_000L
    override var boot = 1
    override var automatic = true
    var zone: ZoneId = ZoneOffset.UTC
    override val zoneName get() = zone.id

    fun pass(millis: Long) {
        wall += millis
        elapsed += millis
    }
}

val context: Context get() = ApplicationProvider.getApplicationContext()

fun testConfig(gate: Boolean = false) = Config.first(setOf(LOOPS, CHIRP)).let { it.copy(gate = it.gate.copy(on = gate)) }

/** Writes at once and to memory, unless [name] is given. */
fun testCore(time: FakeTime, config: Config? = testConfig(), name: String? = null): Core {
    val clock = Clock(time, null) {}
    val store = Store(context, clock.now(), name, { it.run() }, { it.run() })
    if (config != null) store.reset(config)
    return Core(store, clock)
}

fun Core.focusFor(minutes: Int, time: FakeTime) {
    store.startFocus(null, clock.now())
    time.pass(minutes * MINUTE)
    store.stopFocus(clock.now())
}
