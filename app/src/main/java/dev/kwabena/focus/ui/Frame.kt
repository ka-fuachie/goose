package dev.kwabena.focus.ui

import android.graphics.Color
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
