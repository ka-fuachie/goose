package dev.kwabena.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.ui.BlockActions
import dev.kwabena.focus.ui.BlockScreen
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.clockTime
import dev.kwabena.focus.ui.rememberNow
import dev.kwabena.focus.ui.show

/**
 * What you see in place of a closed app.
 *
 * It is a normal screen and not something drawn over everything, so calls and alarms still come through.
 */
class BlockActivity : ComponentActivity() {
    private var app by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = intent.getStringExtra(APP).orEmpty()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
        show {
            val data by core.store.data.collectAsStateWithLifecycle()
            val now = rememberNow(core.clock, data)
            BlockScreen(core.blocked(app, data, now), actions)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        app = intent.getStringExtra(APP).orEmpty()
    }

    private val actions = BlockActions(
        leave = ::leave,
        start = { task ->
            core.store.startFocus(task?.id, core.clock.now())
            openFocus()
        },
        backToFocus = {
            core.store.resumeFocus(core.clock.now())
            openFocus()
        },
        pass = { if (core.usePass()) openApp() },
        open = ::openApp,
    )

    /** Home, because going back would open the closed app again. */
    private fun leave() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun openFocus() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun openApp() {
        packageManager.getLaunchIntentForPackage(app)?.let { startActivity(it) }
        finish()
    }

    companion object {
        private const val APP = "app"

        /** Shows why [app] is closed. While the timer runs that is the timer itself, with nothing to press first. */
        fun open(context: Context, app: String) {
            val running = context.core.data.history.session?.running == true
            val screen = if (running) Intent(context, MainActivity::class.java) else Intent(context, BlockActivity::class.java).putExtra(APP, app)
            context.startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
}

fun Core.blocked(app: String, data: Data, now: Long): Blocked {
    val config = data.configs.at(now)
    val status = rules.app(app, config, data.history, now)
    val groups = config.groupsWith(app)
    val group = config.groups.firstOrNull { it.id == status?.by } ?: config.groups.firstOrNull { it.id in groups }
    // An app can be in two groups. The day's total is that of the one it is about.
    val own = group?.let { rules.group(it.id, config, data.history, now) }
    val session = data.history.session
    return Blocked(
        app = app,
        group = group?.name.orEmpty(),
        apps = listOf(app) + (if (group?.kind == Group.Kind.Picked) config.apps(group.id) else emptySet()).filter { it != app && config.opener(it) == null }.sorted(),
        reason = status?.closed,
        now = now,
        opensAt = status?.closed?.until?.let { clockTime(it, clock.zone) },
        dayAllow = own?.dayAllow,
        dayLeft = own?.dayLeft,
        visit = if (status?.closed == null) status?.left else group?.let { config.visit(it.id)?.allow },
        window = group?.let { config.window(it.id) }?.let { it.allow to (it.back as Back.Window).length },
        focused = session?.takeIf { it.running }?.done(now),
        paused = session != null && !session.running,
        focusTask = data.tasks.firstOrNull { it.id == session?.task },
        focusLength = config.focusLength,
        gateFocus = config.gate.focus,
        tasks = data.tasks.filter { it.doneAt == null },
        passesLeft = rules.passesLeft(config, data.history, now),
    )
}
