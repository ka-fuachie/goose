package dev.kwabena.focus

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import dev.kwabena.focus.data.Anchor
import dev.kwabena.focus.data.AndroidTime
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Slack
import dev.kwabena.focus.rules.Status
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.ui.essentials
import dev.kwabena.focus.ui.fixed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The one place the screens and the service ask what is going on, so they cannot disagree. */
class Core(
    val store: Store,
    val clock: Clock,
    /** When an app came onto the phone. Null when that is not known. */
    private val installed: (String) -> Long? = { null },
) {
    val data: Data get() = store.data.value
    val config: Config get() = data.configs.at(clock.now())
    val rules: Rules get() = Rules(clock.zone)

    /** Null when no rule covers [app]. */
    fun status(app: String, now: Long = clock.now()): Status? = rules.app(app, data.configs.at(now), data.history, now)

    fun change(wanted: Config) {
        val now = clock.now()
        store.change(wanted, now, rules.days(config).next(now), slack(wanted, now))
    }

    /** What [change] would make of [wanted] today. */
    fun today(wanted: Config): Config = clock.now().let { strictest(data.configs.at(it), wanted, slack(wanted, it)) }

    /** When [group] would open again, if [wanted] closes it on the spot because of what was used before. */
    fun closing(group: String, wanted: Config): Long? {
        val now = clock.now()
        fun closed(config: Config) = rules.group(group, config, data.history, now).closed
        return if (closed(config) == null) closed(today(wanted))?.until else null
    }

    private fun slack(wanted: Config, now: Long): Slack {
        val picked = wanted.groups.filter { it.kind != Group.Kind.Picked }.flatMap { wanted.apps(it.id) } - data.configs.at(now).groups.flatMap { it.apps }.toSet()
        return Slack(data.configs.at(rules.days(config).start(now)), picked.filter { isNew(it, now) }.toSet())
    }

    /** Whether [app] was put on the phone in the last day, and is not one that was only taken off and put back. */
    private fun isNew(app: String, now: Long): Boolean {
        val since = now - 24 * HOUR
        return (installed(app) ?: return false) >= since && (store.firstUse(app) ?: now) >= since &&
            data.configs.none { dated -> dated.from < since && dated.config.groups.any { app in it.apps } }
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
        Core(Store(this, clock.now()), clock) { app ->
            try { packageManager.getPackageInfo(app, 0).firstInstallTime } catch (_: PackageManager.NameNotFoundException) { null }
        }.also { it.store.keepOpen(fixed().toSet(), essentials().toSet()) }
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
