package dev.kwabena.focus

import android.content.ComponentName
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import dev.kwabena.focus.watch.WatchService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Taps through the real app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class FlowTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var app: ActivityScenario<MainActivity>
    private val core get() = context.core

    @Before fun open() {
        val service = ComponentName(context, WatchService::class.java).flattenToString()
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, service)
        app = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun close() = app.close()

    private fun see(text: String) = rule.onNodeWithText(text).assertIsDisplayed()
    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun press(label: String) = rule.onNodeWithContentDescription(label).performClick()

    private fun add(title: String) {
        rule.onNode(hasSetTextAction()).performTextInput(title)
        press("Add")
    }

    @Test fun `from an empty day to a saved next step`() {
        see("What is one\nsmall thing?")
        add("LeetCode")
        see("LeetCode")
        press("Start LeetCode")
        see("closed until you stop".takeIf { core.config.apps("social").isNotEmpty() } ?: "LeetCode")
        assertTrue(core.data.history.session!!.running)

        press("Pause, something came up")
        see("Go deal\nwith it.")
        press("Start LeetCode")
        assertTrue(core.data.history.session!!.running)

        press("Stop")
        see("Where did\nyou stop?")
        rule.onNode(hasSetTextAction()).performTextReplacement("Problem 167")
        tap("Save")
        see("Problem 167")
        assertNull(core.data.history.session)
        assertEquals("Problem 167", core.data.tasks.single().next)
    }

    @Test fun `finishing a task moves on to the next`() {
        add("Kitchen")
        tap("Edit")
        add("Laundry")
        press("Back")
        press("Start Kitchen")
        press("Stop")
        tap("It is finished")
        press("Start Laundry")
        assertEquals("Laundry", core.data.tasks.first { it.id == core.data.history.session!!.task }.title)
    }

    @Test fun `typing slowly loses nothing`() {
        for (letter in "LeetCode, one easy problem") {
            rule.onNode(hasSetTextAction()).performTextInput(letter.toString())
            SystemClock.sleep(300)
            rule.mainClock.advanceTimeBy(300)
        }
        press("Add")
        see("LeetCode, one easy problem")
    }

    @Test fun `three tasks is the most`() {
        add("One")
        tap("Edit")
        add("Two")
        add("Three")
        see("Three is plenty. Finish one to add another.")
        press("Do Three first")
        press("Back")
        rule.onNodeWithContentDescription("Start Three").assertIsDisplayed()
    }

    @Test fun `a looser limit waits and says so`() {
        press("Limits")
        tap("Social")
        tap("45 min")
        press("More")
        see("This is looser, so it starts at 04:00.")
        tap("Save")
        see("Your looser change starts at 04:00.")
        see("5 min on, 5 off, 45 a day")
    }

    @Test fun `a stricter limit starts at once`() {
        press("Limits")
        tap("Social")
        tap("45 min")
        press("Less")
        see("This is stricter, so it starts now.")
        tap("Save")
        see("5 min on, 5 off, 40 a day")
    }

    @Test fun `the gate and passes can be changed`() {
        press("Limits")
        tap("Morning gate")
        press("Morning gate, on")
        see("Social opens as soon as the day does.")
        tap("Save")
        see("Your looser change starts at 04:00.")
    }

    @Test fun `back always ends up at today`() {
        press("Limits")
        tap("Social")
        tap("Pick apps")
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        see("No more than")
        press("Back")
        see("Around it")
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        see("What is one\nsmall thing?")
    }
}
