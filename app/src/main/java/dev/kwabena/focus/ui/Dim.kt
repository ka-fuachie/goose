package dev.kwabena.focus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import dev.kwabena.focus.rules.MINUTE
import kotlinx.coroutines.delay

/** How long nobody touches it before it starts, how long it takes, and how long to come back. In milliseconds. */
private const val ALONE = 2000L
private const val FADE = 3000
private const val WAKE = 200

/** From here on nobody can be sure which button they press. */
private const val UNSEEN = 0.5f

/**
 * Goes dark when it is left alone. [content] gets how dark it is, from 0 to 1, and [onDark] hears when the screen itself can follow.
 * Without the window in front, like behind the notifications, it is never dark.
 *
 * It comes back by itself when [news] is something else. While it [stays], the phone does not turn its screen off.
 */
@Composable
fun LeftAlone(onDark: (Boolean) -> Unit, news: Any? = null, stays: Boolean = false, content: @Composable (dark: () -> Float) -> Unit) {
    val dark = remember { Animatable(0f) }
    var touches by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val inFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(inFront, touches, held, news) {
        if (dark.value > 0f) dark.animateTo(0f, tween(WAKE))
        if (!inFront || held) return@LaunchedEffect
        delay(ALONE)
        dark.animateTo(1f, tween(FADE))
    }
    val tell by rememberUpdatedState(onDark)
    LaunchedEffect(Unit) { snapshotFlow { dark.value > UNSEEN }.collect { tell(it) } }
    // What comes after it in the same window has its normal brightness.
    DisposableEffect(Unit) { onDispose { tell(false) } }
    val view = LocalView.current
    DisposableEffect(view, stays && inFront) {
        view.keepScreenOn = stays && inFront
        onDispose { view.keepScreenOn = false }
    }
    Box(Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                // Before any button hears of it.
                var event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.none { it.pressed }) continue
                val unseen = dark.value > UNSEEN
                touches++
                held = true
                while (true) {
                    if (unseen) event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                    event = awaitPointerEvent(PointerEventPass.Initial)
                }
                held = false
            }
        }
    }) { content { dark.value } }
}

/** Not there in the dark. A trace of it stays, because a screen reader leaves out what cannot be seen at all. */
fun Modifier.gone(dark: () -> Float): Modifier = fading { (1f - dark()).coerceAtLeast(0.001f) }

/** What stays in the dark. It moves a little every minute there, so that it does not burn into the screen. */
@Composable
fun Modifier.faint(dark: () -> Float): Modifier {
    var moved by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE)
            moved++
        }
    }
    // Not equally far, so that it takes almost two hours until it is in the same place again.
    return fading({ dark() * zigzag(moved, 4) }, { dark() * zigzag(moved, 7) }) { 1f - 0.5f * dark() }
}

/** How far one move goes. */
private val STEP = 2.dp

/** From 0 up to [most], down to as much below it, and back. */
private fun zigzag(step: Int, most: Int): Int {
    val at = (step + most) % (4 * most)
    return if (at <= 2 * most) at - most else 3 * most - at
}

private fun Modifier.fading(right: () -> Float = { 0f }, down: () -> Float = { 0f }, left: () -> Float) = graphicsLayer {
    alpha = left()
    translationX = right() * STEP.toPx()
    translationY = down() * STEP.toPx()
    // Otherwise it is cut off at its edge, and the globe on an icon goes over that.
    compositingStrategy = CompositingStrategy.ModulateAlpha
}
