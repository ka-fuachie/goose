package dev.kwabena.focus

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.watch.WatchService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    @Test fun `closing a group for a while`() {
        settled()
        core.store.reset(core.config.copy(gate = core.config.gate.copy(on = false)))
        press("Limits")
        see("Open")
        tap("Close now")
        // There is only one group, so it is chosen already. Essentials are not there.
        see("Close something\nfor a while")
        see("You can't end this early. Passes still work.")
        rule.onNodeWithContentDescription("Essentials").assertDoesNotExist()
        see("Close Social for 30 min")
        press("Social, chosen")
        tap("Pick what to close")
        assertEquals(0, core.data.history.shuts.size)
        press("Social")
        tap("2 hours")
        tap("Close Social for 2 hours")
        see("Closed now")
        assertEquals(2 * HOUR, core.data.history.shuts.single().let { it.end - it.start })
        // It can be closed for longer from there.
        tap("Close now")
        rule.onNodeWithText("You closed it until", substring = true).assertIsDisplayed()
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

    @Test fun `a break from focus, and back`() {
        settled()
        core.store.reset(core.config.copy(gate = core.config.gate.copy(on = false)))
        add("LeetCode")
        press("Start LeetCode")
        press("Take a break")
        see("Take a break")
        see("Next is LeetCode")
        see("Social is open")
        assertNull(core.data.history.session)
        press("Start focus")
        see("LeetCode")
        assertTrue(core.data.history.session!!.running)
        press("Take a break")
        press("Stop")
        // Back on Today, with nothing left of it.
        press("Limits")
        rule.onNodeWithText("Focus timer").performScrollTo().performClick()
        rule.onNodeWithText("then a break of").performScrollTo()
        // The passes are five minutes too.
        rule.onAllNodesWithText("5 min")[0].performClick()
        press("More")
        rule.onNodeWithText("This starts now.").performScrollTo().assertIsDisplayed()
        tap("Save")
        assertEquals(6 * MINUTE, core.config.restLength)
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
        // The list is longer than this screen since the focus timer is in it.
        rule.onNodeWithText("Your looser change starts at 04:00.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("5 min on, 5 off, 45 a day. Changes at 04:00").performScrollTo().assertIsDisplayed()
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
        rule.onNodeWithText("Your looser change starts at 04:00.").performScrollTo().assertIsDisplayed()
    }

    @Test fun `groups can close in the evening`() {
        settled()
        press("Limits")
        rule.onNodeWithText("Wind-down").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Wind-down, off").performScrollTo().performClick()
        rule.onNodeWithText("22:30").performScrollTo().performClick()
        repeat(2) { rule.onNodeWithContentDescription("Less").performScrollTo().performClick() }
        rule.onNodeWithText("This is stricter, so it starts now.").performScrollTo().assertIsDisplayed()
        tap("Save")
        rule.onNodeWithText("Social, until morning").performScrollTo().assertIsDisplayed()
        assertEquals(Night(true, setOf(Config.SOCIAL), 22 * HOUR), core.config.night)
        rule.onNodeWithText("Wind-down").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Wind-down, on").performScrollTo().performClick()
        rule.onNodeWithText("This is looser, so it starts at 04:00.").performScrollTo().assertIsDisplayed()
        tap("Save")
        rule.onNodeWithText("Your looser change starts at 04:00.").performScrollTo().assertIsDisplayed()
        assertTrue(core.config.night!!.on)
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

    /** An app in the app drawer. */
    private fun install(app: String, name: String) {
        val packages = shadowOf(context.packageManager)
        packages.installPackage(PackageInfo().apply {
            packageName = app
            applicationInfo = ApplicationInfo().apply { packageName = app; nonLocalizedLabel = name }
        })
        val icon = ComponentName(app, "$app.Main")
        packages.addActivityIfNotPresent(icon)
        packages.addIntentFilterForActivity(icon, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    /** Everything but Maps counts, from before today. */
    private fun counting() {
        for ((app, name) in listOf("app.docs" to "Docs", "app.mail" to "Mail", "app.code" to "Code", MAPS to "Maps")) install(app, name)
        settled()
        core.store.reset(core.config.limited(Group("all", "Counting", emptySet(), kind = Group.Kind.Everything), null, 15 * MINUTE to 60 * MINUTE, null))
    }

    @Test fun `apps nobody sorted go down to none`() {
        press("Limits")
        rule.onNodeWithText("Sort your apps").assertDoesNotExist()
        counting()
        see("3 left")
        tap("Sort your apps")
        see("3 apps left\nto sort")
        press("Docs")
        press("Mail")
        tap("Leave out")
        see("2 apps are left out")
        see("1 app left\nto sort")
        assertNull(core.status("app.docs"))
        tap("Undo")
        see("3 apps left\nto sort")
        assertNotNull(core.status("app.docs"))
        press("Docs")
        tap("Essential")
        see("Docs is essential")
        assertEquals("Essentials", core.config.opener("app.docs")!!.name)
        press("Mail")
        press("Code")
        tap("Count")
        see("That was\nall of them")
        assertNotNull(core.status("app.mail"))
        assertEquals(core.config, core.data.configs.wanted())
        press("Back")
        rule.onNodeWithText("Sort your apps").assertDoesNotExist()
    }

    private fun ask(app: String) = ActivityScenario.launch<AskActivity>(Intent(context, AskActivity::class.java).putExtra("app", app))

    @Test fun `the question over an app`() {
        counting()
        ask("app.docs").use {
            see("Should Docs count?")
            see("In Counting, 15 min an hour")
            tap("Leave it out")
        }
        assertNull(core.status("app.docs"))
        val now = core.clock.now()
        core.store.addUses(listOf(Use("app.mail", Span(now - 15 * MINUTE, now))))
        ask("app.mail").use {
            see("Mail was never sorted")
            see("Opens now")
            tap("Let it count")
        }
        assertNotNull(core.status("app.mail")!!.closed)
        assertFalse(core.unsorted("app.mail"))
    }
}
