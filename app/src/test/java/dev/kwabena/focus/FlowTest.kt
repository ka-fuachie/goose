package dev.kwabena.focus

import android.content.ComponentName
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.watch.WatchService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as Device

/** Taps through the real app. */
@RunWith(RobolectricTestRunner::class)
@Device(qualifiers = "w412dp-h915dp-xhdpi")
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

    private fun type(text: String) = rule.onNode(hasSetTextAction()).performTextInput(text)

    private fun add(title: String) {
        rule.onNode(hasSetTextAction()).performTextInput(title)
        press("Add")
    }

    /** As if the apps were picked before today, so letting go of them waits. */
    private fun settled() {
        core.store.reset(testConfig(gate = true).copy(groups = testConfig().groups + Group(Config.ESSENTIALS, "Essentials", setOf(MAPS), kind = Group.Kind.Open)))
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
        settled()
        press("Limits")
        tap("Social")
        tap("45 min")
        press("More")
        see("This is looser, so it starts at 04:00.")
        tap("Save")
        see("Your looser change starts at 04:00.")
        see("5 min on, 5 off, 45 a day. Changes at 04:00")
    }

    @Test fun `a stricter limit starts at once`() {
        settled()
        press("Limits")
        tap("Social")
        tap("45 min")
        press("Less")
        see("This is stricter, so it starts now.")
        tap("Save")
        see("5 min on, 5 off, 40 a day")
    }

    @Test fun `the gate and passes can be changed`() {
        settled()
        press("Limits")
        tap("Morning gate")
        press("Morning gate, on")
        see("Social opens as soon as the day does.")
        tap("Save")
        see("Your looser change starts at 04:00.")
    }

    @Test fun `a second group with a website in it`() {
        press("Limits")
        press("Add a group")
        type("Video")
        tap("15 min")
        press("Less")
        tap("+ daily total")
        tap("Pick apps")
        type("example.com")
        press("example.com")
        see("1 chosen")
        tap("Done")
        see("This is stricter, so it starts now.")
        tap("Save")
        see("Video")
        see("10 min every hour, 45 a day")
        val group = core.config.groups.last()
        assertEquals(setOf("site:example.com"), group.apps)
        assertTrue(group.id in core.config.focusCloses)

        // It was made today, so it can go today.
        tap("Video")
        rule.onNodeWithText("Delete this group").performScrollTo().performClick()
        assertNull(core.config.find(group.id))
        assertEquals(1, core.config.groups.count { it.kind == Group.Kind.Picked })
    }

    @Test fun `everything except what is essential`() {
        settled()
        press("Limits")
        press("Add a group")
        type("The rest")
        tap("Everything")
        see("What is in Essentials stays open too, and apps you install later count.")
        tap("Save")
        assertNotNull(core.status("any.app"))
        assertNull(core.status(MAPS))

        // Keeping another app open waits when a group from before today closes it.
        core.change(core.config.change(Config.ESSENTIALS) { it.copy(apps = it.apps + LOOPS + "any.app") })
        assertNull(core.status("any.app"))
        assertNotNull(core.status(LOOPS))
    }

    @Test fun `it says so when a new limit is used up already`() {
        settled()
        val now = core.clock.now()
        core.store.addUses(listOf(Use("any.app", Span(now - 30 * MINUTE, now - 10 * MINUTE))))
        press("Limits")
        press("Add a group")
        type("The rest")
        rule.onNodeWithText("You have used that up already", substring = true).assertDoesNotExist()
        tap("Everything")
        rule.onNodeWithText("You have used that up already", substring = true).assertIsDisplayed()
        // It was made today, so it can be made looser right after.
        tap("Save")
        assertNotNull(core.status("any.app")!!.closed)
        core.change(core.config.without(core.config.groups.last().id))
        assertNull(core.status("any.app"))
    }

    @Test fun `a group inside another`() {
        settled()
        press("Limits")
        press("Add a group")
        type("Distractions")
        tap("Pick apps")
        press("Social")
        see("1 chosen")
        tap("Done")
        tap("Save")
        val outer = core.config.groups.last()
        assertEquals(setOf(Config.SOCIAL), outer.groups)
        assertTrue(core.config.covers(outer.id, LOOPS))
        rule.onNodeWithText("Social").performScrollTo().performClick()
        see("Part of Distractions")
    }

    @Test fun `a group can lose its last limit`() {
        settled()
        press("Limits")
        tap("Social")
        press("Remove the daily total")
        press("Remove the breaks")
        see("without a limit")
        see("This is looser, so it starts at 04:00.")
    }

    @Test fun `changes are kept, with what came before`() {
        settled()
        core.store.stopped(LOOPS, core.clock.now() - 3 * MINUTE)
        press("Limits")
        tap("Social")
        tap("45 min")
        press("More")
        tap("Save")
        rule.onNodeWithText("Changes").performScrollTo().performClick()
        see("Social: 45 min a day → 50 min a day")
        see("3 minutes after loops closed. The looser part starts at 04:00")
        press("Back")
        see("Around it")
    }

    @Test fun `a typed website counts without tapping it`() {
        press("Limits")
        tap("Social")
        tap("Pick apps")
        type("example.com")
        tap("Done")
        tap("Save")
        assertEquals(setOf("site:example.com"), core.config.apps("social"))
    }

    @Test fun `leaving the editor changes nothing`() {
        val before = core.config
        press("Limits")
        press("Add a group")
        type("Video")
        press("Back")
        assertEquals(before, core.data.configs.wanted())
    }

    @Test fun `plus on today is ready to type`() {
        add("Kitchen")
        press("Add a task")
        rule.onNode(hasSetTextAction()).assertIsFocused()
        add("Laundry")
        see("Laundry")
    }

    @Test fun `usage follows the group that is picked`() {
        val config = core.config
        core.store.reset(config.copy(groups = listOf(config.groups[0].copy(apps = setOf(LOOPS)))))
        val now = core.clock.now()
        for ((app, long) in listOf(LOOPS to 12L, MAPS to 5L)) core.store.endUse(core.store.startUse(app, now - long * MINUTE), now)
        press("Usage")
        see("5 min")
        tap("Social")
        rule.onNodeWithText("5 min").assertDoesNotExist()
        press("Today")
        see("What is one\nsmall thing?")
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
