package dev.kwabena.focus

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.kwabena.focus.ui.LeftAlone
import dev.kwabena.focus.ui.TextButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The block screen goes dark when nobody touches it. */
@RunWith(RobolectricTestRunner::class)
class DimTest {
    @get:Rule val rule = createComposeRule()
    private var inFront by mutableStateOf(true)
    private var low = false
    private var pressed = 0
    private var dark: () -> Float = { 0f }

    @Before fun open() {
        val window = object : WindowInfo { override val isWindowFocused get() = inFront }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                LeftAlone({ low = it }) { now ->
                    dark = now
                    Column { TextButton("Never mind", { pressed++ }) }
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
}
