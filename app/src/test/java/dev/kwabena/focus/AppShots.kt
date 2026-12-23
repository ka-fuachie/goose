package dev.kwabena.focus

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.ui.FocusScreen
import dev.kwabena.focus.ui.Focusing
import dev.kwabena.focus.ui.LimitsActions
import dev.kwabena.focus.ui.LimitsScreen
import dev.kwabena.focus.ui.LimitsState
import dev.kwabena.focus.ui.MorningsEditor
import dev.kwabena.focus.ui.PausedScreen
import dev.kwabena.focus.ui.PickerScreen
import dev.kwabena.focus.ui.SetupActions
import dev.kwabena.focus.ui.SetupScreen
import dev.kwabena.focus.ui.SetupState
import dev.kwabena.focus.ui.SocialEditor
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.StoppedScreen
import dev.kwabena.focus.ui.TaskActions
import dev.kwabena.focus.ui.TasksScreen
import dev.kwabena.focus.ui.TodayActions
import dev.kwabena.focus.ui.TodayScreen
import dev.kwabena.focus.ui.TodayState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import dev.kwabena.focus.rules.Config as Rules

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class AppShots {
    private val tasks = listOf(
        Task("a", "LeetCode, one easy problem", "Try problem 167 without hints", 10),
        Task("b", "System design, rate limiters", "Redraw the diagram", 25),
        Task("c", "Clear the kitchen", "Start with the sink", 15),
    )
    private val social = listOf("Loops", "Chirp", "Pics")
    private val standing = Standing("Social", social, true, "opens at 10:41", "03:48", 20 * MINUTE)
    private val config = Rules.first(social.toSet())
    private val focusing = Focusing(tasks[0].title, tasks[0].next, 3 * MINUTE + 18 * SECOND, 10 * MINUTE, "10:34", "10:44", social)
    private val todayActions = TodayActions({}, {}, {}, {}, {}, {})
    private val today = TodayState("Tuesday 22 December", "10:37", tasks, 10 * MINUTE, standing)

    @Test fun today() = shot("today") { TodayScreen(today, todayActions) }
    @Test fun todayEmpty() = shot("today-empty") { TodayScreen(today.copy(tasks = emptyList(), standing = standing.copy(apps = emptyList())), todayActions) }
    @Test fun todayOff() = shot("today-off") { TodayScreen(today.copy(tasks = tasks.take(1), standing = standing.copy(off = "since 09:12")), todayActions) }

    private val taskActions = TaskActions({}, {}, {}, {}, {}, {})
    @Test fun tasks() = shot("tasks") { TasksScreen(tasks, taskActions) }
    @Test fun tasksDone() = shot("tasks-done") { TasksScreen(listOf(tasks[0].copy(doneAt = 1), tasks[1]), taskActions) }

    @Test fun focus() = shot("focus") { FocusScreen(focusing, {}, {}) }
    @Test fun focusPast() = shot("focus-past") { FocusScreen(focusing.copy(done = 23 * MINUTE + 8 * SECOND), {}, {}) }
    @Test fun focusLong() = shot("focus-long") { FocusScreen(focusing.copy(done = 104 * MINUTE + 8 * SECOND), {}, {}) }
    @Test fun paused() = shot("paused") { PausedScreen(tasks[0].title, tasks[0].next, "10:41", FakeApps.essentials(), {}, {}) }
    @Test fun stopped() = shot("stopped") { StoppedScreen(23, "Write the two pointer loop, then test an empty list", {}, {}, {}) }

    private val limitsActions = LimitsActions({}, {}, {}, {})
    @Test fun limits() = shot("limits") { LimitsScreen(LimitsState(standing, config, false, 2), limitsActions) }
    @Test fun limitsOpen() = shot("limits-open") {
        LimitsScreen(LimitsState(standing.copy(apps = social + listOf("Tube", "News"), closed = false, line = "open", countdown = null), config, true, 1), limitsActions)
    }

    private fun wanted(visit: Int, day: Int) = config.copy(limits = listOf(config.limits[0].copy(allow = visit * MINUTE), config.limits[1].copy(allow = day * MINUTE)))
    @Test fun editor() = shot("editor") { SocialEditor(config, config, {}, {}, {}) }
    @Test fun editorMixed() = shot("editor-mixed") { SocialEditor(config, wanted(3, 60), {}, {}, {}) }
    @Test fun `limits under a minute do not break the editor`() {
        val short = config.copy(limits = listOf(config.limits[0].copy(allow = 22 * SECOND), config.limits[1]))
        shot("editor-short") { SocialEditor(short, short, {}, {}, {}) }
    }
    @Test fun mornings() = shot("mornings") { MorningsEditor(config, config, {}, {}) }

    @Test fun picker() = shot("picker") { PickerScreen(social.toSet() + "Tube", social.toSet()) {} }

    private val setupActions = SetupActions({}, {}, {}, {}, {})
    private val setup = SetupState(usage = true, watching = false, battery = false, canBeGreyedOut = true, samsung = true, hasApps = false)
    @Test fun setup() = shot("setup") { SetupScreen(setup, setupActions) }
    @Test fun setupDone() = shot("setup-done") { SetupScreen(setup.copy(watching = true, battery = true, samsung = false, hasApps = true), setupActions) }
}
