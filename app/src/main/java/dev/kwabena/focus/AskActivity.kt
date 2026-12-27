package dev.kwabena.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.ui.AskScreen
import dev.kwabena.focus.ui.InstalledApps
import dev.kwabena.focus.ui.LocalApps
import dev.kwabena.focus.ui.rememberNow
import dev.kwabena.focus.ui.same
import dev.kwabena.focus.ui.show

/** Asks whether an app nobody ever sorted should count, over the app itself. When the app is closed, it comes in place of the block screen. */
class AskActivity : ComponentActivity() {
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
            val question = core.question(app, LocalApps.current.name(app), data, now)
            // It was answered for on another device.
            if (question == null) LaunchedEffect(app) { finish() } else AskScreen(question, ::say, ::leave)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        app = intent.getStringExtra(APP).orEmpty()
    }

    private val closed get() = core.status(app)?.closed != null

    private fun say(answer: Answer) {
        core.answer(InstalledApps(this).same(app), answer)
        if (closed) BlockActivity.open(this, app)
        finish()
    }

    /** Back to the app, or home when it is closed. */
    private fun leave() {
        if (closed) startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else core.letBe(app)
        finish()
    }

    override fun onResume() {
        super.onResume()
        asking = true
    }

    override fun onPause() {
        asking = false
        super.onPause()
    }

    /** Somebody went on to something else. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    companion object {
        private const val APP = "app"

        /** While it is there, nobody can use what is behind it. */
        var asking = false
            private set

        fun open(context: Context, app: String) =
            context.startActivity(Intent(context, AskActivity::class.java).putExtra(APP, app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
}
