package dev.kwabena.focus

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import dev.kwabena.focus.data.Anchor
import dev.kwabena.focus.data.AndroidTime
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Status
import dev.kwabena.focus.rules.at
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The one place the screens and the service ask what is going on, so they cannot disagree. */
class Core(val store: Store, val clock: Clock) {
    val data: Data get() = store.data.value
    val config: Config get() = data.configs.at(clock.now())
    val rules: Rules get() = Rules(clock.zone)

    /** Null when no rule covers [app]. */
    fun status(app: String, now: Long = clock.now()): Status? = rules.app(app, data.configs.at(now), data.history, now)

    fun change(wanted: Config) {
        val now = clock.now()
        store.change(wanted, now, rules.days(config).next(now))
    }

    fun usePass(): Boolean {
        val now = clock.now()
        if (rules.passesLeft(config, data.history, now) == 0 || data.history.session?.running == true) return false
        store.usePass(config.passes.length, now)
        return true
    }
}

class FocusApp : Application() {
    val core: Core by lazy {
        val clock = Clock(AndroidTime(this), prefs().anchor()) { prefs().save(it) }
        Core(Store(this, clock.now()), clock)
    }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            core.store.data.map { it.history.sessions to it.configs }.distinctUntilChanged().collect { Ring.set(this@FocusApp, core, core.data) }
        }
    }

    private fun prefs() = getSharedPreferences("clock", Context.MODE_PRIVATE)

    private fun SharedPreferences.anchor() =
        getString("zone", null)?.let { Anchor(getInt("boot", 0), getLong("offset", 0), it) }

    private fun SharedPreferences.save(anchor: Anchor) = edit()
        .putInt("boot", anchor.boot).putLong("offset", anchor.offset).putString("zone", anchor.zone).apply()
}

val Context.core: Core get() = (applicationContext as FocusApp).core
