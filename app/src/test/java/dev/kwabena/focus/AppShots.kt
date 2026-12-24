package dev.kwabena.focus

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.AppUse
import dev.kwabena.focus.rules.DayUse
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Usage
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
import dev.kwabena.focus.ui.GroupEditor
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.StoppedScreen
import dev.kwabena.focus.ui.TaskActions
import dev.kwabena.focus.ui.TasksScreen
import dev.kwabena.focus.ui.TodayActions
import dev.kwabena.focus.ui.TodayScreen
import dev.kwabena.focus.ui.TodayState
import dev.kwabena.focus.ui.UsageActions
import dev.kwabena.focus.ui.UsageScreen
import dev.kwabena.focus.ui.UsageState
import java.time.LocalDate
import java.time.ZoneOffset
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
    private val standing = Standing("social", "Social", social, true, "opens at 10:41", "03:48", "5 min on, 5 off, 45 a day", 20 * MINUTE, "left today")
    private val video = Standing("video", "Video and news", listOf("Tube", "News", "site:news.ycombinator.com"), false, "open", null, "15 min every hour", 7 * MINUTE, "left for now")
    private val shopping = Standing("shop", "Shopping", listOf("Bazaar"), false, "open", null, "30 min a day", 30 * MINUTE, "left today")
    private val config = Rules.first(social.toSet())
    private val focusing = Focusing(tasks[0].title, tasks[0].next, 3 * MINUTE + 18 * SECOND, 10 * MINUTE, "10:34", "10:44", social)
    private val todayActions = TodayActions({}, {}, {}, {}, {}, {}, {}, {})
    private val today = TodayState("Tuesday 22 December", "10:37", tasks, 10 * MINUTE, listOf(standing))

    @Test fun today() = shot("today") { TodayScreen(today, todayActions) }
    @Test fun todayEmpty() = shot("today-empty") { TodayScreen(today.copy(tasks = emptyList(), standings = listOf(standing.copy(apps = emptyList()))), todayActions) }
    @Test fun todayOff() = shot("today-off") { TodayScreen(today.copy(tasks = tasks.take(1), off = "since 09:12"), todayActions) }

    @Test fun todayGroups() = shot("today-groups") { TodayScreen(today.copy(tasks = tasks.take(2), standings = listOf(video, shopping, standing)), todayActions) }

    private val taskActions = TaskActions({}, {}, {}, {}, {}, {})
    @Test fun tasks() = shot("tasks") { TasksScreen(tasks, taskActions) }
    @Test fun tasksDone() = shot("tasks-done") { TasksScreen(listOf(tasks[0].copy(doneAt = 1), tasks[1]), taskActions) }

    @Test fun focus() = shot("focus") { FocusScreen(focusing, {}, {}) }
    @Test fun focusPast() = shot("focus-past") { FocusScreen(focusing.copy(done = 23 * MINUTE + 8 * SECOND), {}, {}) }
    @Test fun focusLong() = shot("focus-long") { FocusScreen(focusing.copy(done = 104 * MINUTE + 8 * SECOND), {}, {}) }
    @Test fun paused() = shot("paused") { PausedScreen(tasks[0].title, tasks[0].next, "10:41", FakeApps.essentials(), {}, {}) }
    @Test fun stopped() = shot("stopped") { StoppedScreen(23, "Write the two pointer loop, then test an empty list", {}, {}, {}) }

    private val limitsActions = LimitsActions({}, {}, {}, {}, {}, {})
    @Test fun limits() = shot("limits") { LimitsScreen(LimitsState(listOf(standing), config, false, 2), limitsActions) }
    @Test fun limitsOpen() = shot("limits-open") {
LimitsScreen(LimitsState(listOf(standing.copy(apps = social + listOf("Tube", "News"), closed = false, line = "open", countdown = null)), config, true, 1), limitsActions)
    }

    @Test fun limitsGroups() = shot("limits-groups") {
        LimitsScreen(LimitsState(listOf(standing, video, shopping), withVideo.copy(gate = withVideo.gate.copy(closes = setOf("social", "video"))), false, 2), limitsActions)
    }

    private val withVideo = config.limited(Group("video", "Video and news", setOf("Tube", "News")), null, 15 * MINUTE to 60 * MINUTE, 90 * MINUTE)
    private fun editor(name: String, id: String, now: Rules, draft: Rules, delete: Boolean = false) =
        shot(name) { GroupEditor(id, now, draft, {}, {}, {}, {}, if (delete) ({}) else null) }

    private fun wanted(visit: Int, day: Int) = config.copy(limits = listOf(config.limits[0].copy(allow = visit * MINUTE), config.limits[1].copy(allow = day * MINUTE)))
    @Test fun editor() = editor("editor", "social", config, config)
    @Test fun editorMixed() = editor("editor-mixed", "social", config, wanted(3, 60))
    @Test fun editorWindow() = editor("editor-window", "video", config, withVideo, delete = true)
    @Test fun editorNew() = editor("editor-new", "new", config, config.limited(Group("new", "", emptySet()), null, 15 * MINUTE to 60 * MINUTE, null))
    @Test fun editorAll() = editor("editor-all", "social", config, config.limited(config.groups[0], 5 * MINUTE to 5 * MINUTE, 20 * MINUTE to 90 * MINUTE, 45 * MINUTE))
    @Test fun `limits under a minute do not break the editor`() {
        val short = config.copy(limits = listOf(config.limits[0].copy(allow = 22 * SECOND), config.limits[1]))
        editor("editor-short", "social", short, short)
    }
    @Test fun mornings() = shot("mornings") { MorningsEditor(config, config, {}, {}) }

    @Test fun picker() = shot("picker") { PickerScreen(social.toSet() + "Tube", social.toSet() + "site:news.ycombinator.com") {} }

    private val week = Usage(
        192 * MINUTE,
        listOf(AppUse("Loops", 92 * MINUTE, 85 * MINUTE), AppUse("Tube", 51 * MINUTE, 80 * MINUTE), AppUse("Code", 30 * MINUTE, 5 * MINUTE), AppUse("site:news.ycombinator.com", 19 * MINUTE, null)),
        List(7) { day -> DayUse(LocalDate.of(2026, 12, 16).plusDays(day.toLong()), List(12) { part -> if (day == 6 && part > 5) 0 else ((day * 5 + part * 7) % 11 - 4L).coerceAtLeast(0) * 9 * MINUTE }) },
        at(8, 0), 6,
    )
    private fun usage(name: String, usage: Usage, chosen: String?) =
        shot(name) { UsageScreen(UsageState(usage, listOf("social" to "Social", "video" to "Video and news"), chosen, 4, ZoneOffset.UTC), UsageActions({}, {}, {})) }
    @Test fun usage() = usage("usage", week, null)
    @Test fun usageGroup() = usage("usage-group", week.copy(total = 42 * MINUTE, stops = 1, busiest = null, apps = week.apps.take(1)), "social")
    @Test fun usageEmpty() = usage("usage-empty", Usage(0, emptyList(), week.days.map { it.copy(parts = List(12) { 0L }) }, null, 0), null)

    private val setupActions = SetupActions({}, {}, {}, {}, {})
    private val setup = SetupState(usage = true, watching = false, battery = false, canBeGreyedOut = true, samsung = true, hasApps = false)
    @Test fun setup() = shot("setup") { SetupScreen(setup, setupActions) }
    @Test fun setupDone() = shot("setup-done") { SetupScreen(setup.copy(watching = true, battery = true, samsung = false, hasApps = true), setupActions) }
}
