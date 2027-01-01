package dev.kwabena.focus.ui

import android.graphics.Color
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.rules.SECOND
import kotlinx.coroutines.delay

/** Fills the screen with [content], in the app's dark look. */
fun ComponentActivity.show(content: @Composable () -> Unit) {
    val bars = SystemBarStyle.dark(Color.TRANSPARENT)
    enableEdgeToEdge(bars, bars)
    val apps = InstalledApps(applicationContext)
    setContent { CompositionLocalProvider(LocalApps provides apps, content = content) }
}

/** Only for this window, so the phone has its own brightness again as soon as something else is in front. */
fun ComponentActivity.lower(dark: Boolean) {
    // Its window is on its way out already.
    if (isDestroyed) return
    window.attributes = window.attributes.apply { screenBrightness = if (dark) 0.01f else BRIGHTNESS_OVERRIDE_NONE }
    // The clock and the icons at the edges turn black, which is out of sight on black. Hiding them would make going home take two swipes.
    WindowCompat.getInsetsController(window, window.decorView).run {
        isAppearanceLightStatusBars = dark
        isAppearanceLightNavigationBars = dark
    }
}

/** The time, moving on each second and whenever [data] changes, so a change never shows late. */
@Composable
fun rememberNow(clock: Clock, data: Any): Long {
    var now by remember { mutableLongStateOf(clock.now()) }
    LaunchedEffect(clock) {
        while (true) {
            now = clock.now()
            delay(SECOND - now % SECOND + 5)
        }
    }
    return remember(now, data) { clock.now() }
}
