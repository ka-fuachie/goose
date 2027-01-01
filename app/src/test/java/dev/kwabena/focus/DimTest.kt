package dev.kwabena.focus

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.ui.LeftAlone
import dev.kwabena.focus.ui.Plain
import dev.kwabena.focus.ui.TextButton
import dev.kwabena.focus.ui.faint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The block screen, focus and a break go dark when nobody touches them. */
@RunWith(RobolectricTestRunner::class)
class DimTest {
    @get:Rule val rule = createComposeRule()
    private var inFront by mutableStateOf(true)
    private var over by mutableStateOf(false)
    private var stays by mutableStateOf(false)
    private var open by mutableStateOf(true)
    private var low = false
    private lateinit var view: View
    private var pressed = 0
    private var dark: () -> Float = { 0f }

    @Before fun open() {
        val window = object : WindowInfo { override val isWindowFocused get() = inFront }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                view = LocalView.current
                if (open) LeftAlone({ low = it }, news = over, stays = stays) { now ->
                    dark = now
                    Column {
                        TextButton("Never mind", { pressed++ })
                        Plain("03:12", Modifier.faint(now))
                    }
                }
            }
        }
    }

    private fun pass(time: Long) {
        // What was changed or touched before it has to have arrived first, because time only moves here.
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(time)
        rule.waitForIdle()
    }
    private val button get() = rule.onNodeWithText("Never mind")

    @Test fun `it waits, and then fades`() {
        pass(1900)
        assertEquals(0f, dark(), 0f)
        pass(1000)
        assertTrue("${dark()}", dark() > 0f && dark() < 0.9f)
        pass(2500)
        assertEquals(1f, dark(), 0f)
        assertTrue(low)
    }

    @Test fun `the tap that brings it back presses nothing`() {
        pass(5500)
        button.performClick()
        pass(400)
        assertEquals(0, pressed)
        assertEquals(0f, dark(), 0f)
        assertEquals(false, low)
        button.performClick()
        pass(100)
        assertEquals(1, pressed)
        // And it starts from the beginning.
        pass(1700)
        assertEquals(0f, dark(), 0f)
        pass(3700)
        assertEquals(1f, dark(), 0f)
    }

    @Test fun `it stays as it is while a finger is on it`() {
        button.performTouchInput { down(center) }
        pass(6000)
        assertEquals(0f, dark(), 0f)
        button.performTouchInput { up() }
        pass(5500)
        assertEquals(1f, dark(), 0f)
    }

    @Test fun `behind something else it is not dark`() {
        pass(5500)
        inFront = false
        pass(400)
        assertEquals(0f, dark(), 0f)
        pass(6000)
        assertEquals(0f, dark(), 0f)
        inFront = true
        pass(5500)
        assertEquals(1f, dark(), 0f)
    }

    @Test fun `it comes back by itself when it is over`() {
        pass(5500)
        assertTrue(low)
        over = true
        pass(400)
        assertEquals(0f, dark(), 0f)
        assertEquals(false, low)
        pass(5500)
        assertEquals(1f, dark(), 0f)
    }

    @Test fun `what comes after it is not dark`() {
        pass(5500)
        assertTrue(low)
        open = false
        pass(100)
        assertEquals(false, low)
    }

    @Test fun `the phone stays on only while it runs and is in front`() {
        pass(100)
        assertEquals(false, view.keepScreenOn)
        stays = true
        pass(100)
        assertTrue(view.keepScreenOn)
        pass(5500)
        assertTrue(view.keepScreenOn)
        inFront = false
        pass(100)
        assertEquals(false, view.keepScreenOn)
        inFront = true
        pass(100)
        assertTrue(view.keepScreenOn)
        open = false
        pass(100)
        assertEquals(false, view.keepScreenOn)
    }

    @Test fun `the timer moves every minute, and only in the dark`() {
        fun place(): Offset = rule.onNodeWithText("03:12").fetchSemanticsNode().positionInRoot
        val first = place()
        pass(5500)
        assertEquals(first, place())
        val seen = (1..6).map { pass(MINUTE); place() }
        for ((one, next) in (listOf(first) + seen).zipWithNext()) {
            assertNotEquals(one, next)
            // A few pixels, and not to another part of the screen.
            assertTrue("$one $next", (next - one).getDistance() < 12)
        }
        button.performClick()
        pass(400)
        assertEquals(first, place())
    }
}
