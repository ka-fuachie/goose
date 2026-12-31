package dev.kwabena.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.ui.BlockActions
import dev.kwabena.focus.ui.BlockScreen
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.LeftAlone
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
            LeftAlone(::lower) { dark -> BlockScreen(core.blocked(app, data, now), actions, dark) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        app = intent.getStringExtra(APP).orEmpty()
    }

    /** Only for this window, so the phone has its own brightness again as soon as something else is in front. */
    private fun lower(dark: Boolean) {
        window.attributes = window.attributes.apply { screenBrightness = if (dark) 0.01f else BRIGHTNESS_OVERRIDE_NONE }
        // The clock and the icons at the edges turn black, which is out of sight on black. Hiding them would make going home take two swipes.
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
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

        /** Shows why [app] is closed. While the timer runs that is the timer itself, with nothing to press first. An app nobody sorted is asked about first. */
        fun open(context: Context, app: String) {
            if (context.core.unsorted(app)) return AskActivity.open(context, app)
            val running = context.core.data.history.session?.running == true
            val screen = if (running) Intent(context, MainActivity::class.java) else Intent(context, BlockActivity::class.java).putExtra(APP, app)
            context.startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
}
