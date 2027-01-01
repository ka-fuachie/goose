package dev.kwabena.focus

import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.AppUse
import dev.kwabena.focus.rules.DayUse
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.Usage
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.share.Server
import dev.kwabena.focus.ui.Change
import dev.kwabena.focus.ui.ChangesScreen
import dev.kwabena.focus.ui.Closable
import dev.kwabena.focus.ui.CloseScreen
import dev.kwabena.focus.ui.DeviceLine
import dev.kwabena.focus.ui.DevicesActions
import dev.kwabena.focus.ui.DevicesScreen
import dev.kwabena.focus.ui.DevicesState
import dev.kwabena.focus.ui.EVERYTHING
import dev.kwabena.focus.ui.Picks
import dev.kwabena.focus.ui.differences
import dev.kwabena.focus.ui.BreakScreen
import dev.kwabena.focus.ui.FocusScreen
import dev.kwabena.focus.ui.Focusing
import dev.kwabena.focus.ui.LimitsActions
import dev.kwabena.focus.ui.LimitsScreen
import dev.kwabena.focus.ui.LimitsState
import dev.kwabena.focus.ui.MorningsEditor
import dev.kwabena.focus.ui.PausedScreen
import dev.kwabena.focus.ui.Resting
import dev.kwabena.focus.ui.PickerScreen
import dev.kwabena.focus.ui.SetupActions
import dev.kwabena.focus.ui.SetupScreen
import dev.kwabena.focus.ui.SetupState
import dev.kwabena.focus.ui.GroupEditor
import dev.kwabena.focus.ui.SortScreen
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.StoppedScreen
import dev.kwabena.focus.ui.TaskActions
import dev.kwabena.focus.ui.TasksScreen
import dev.kwabena.focus.ui.TodayActions
import dev.kwabena.focus.ui.TodayScreen
import dev.kwabena.focus.ui.TodayState
import dev.kwabena.focus.ui.Unsorted
import dev.kwabena.focus.ui.UpdateActions
import dev.kwabena.focus.ui.UpdateNote
import dev.kwabena.focus.ui.UpdateScreen
import dev.kwabena.focus.ui.UpdateState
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
    private val rest = Standing("rest", "Everything else", listOf(EVERYTHING), false, "open", null, "90 min a day", 64 * MINUTE, "left today")
    private val essentials = Standing("essentials", "Essentials", listOf("Phone", "Clock", "Settings", "Messages", "Maps"), false, "open", null, "Never closed", null, "", quiet = true)
    private val config = Rules.first(social.toSet())
    private val focusing = Focusing(tasks[0].title, tasks[0].next, 3 * MINUTE + 18 * SECOND, 10 * MINUTE, "10:34", "10:44", social)
    private val todayActions = TodayActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    private val today = TodayState("Tuesday 22 December", "10:37", tasks, 10 * MINUTE, listOf(standing))

    @Test fun today() = shot("today") { TodayScreen(today, todayActions) }
    @Test fun todayEmpty() = shot("today-empty") { TodayScreen(today.copy(tasks = emptyList(), standings = listOf(standing.copy(apps = emptyList()))), todayActions) }
    @Test fun todayOff() = shot("today-off") { TodayScreen(today.copy(tasks = tasks.take(1), off = "since 09:12"), todayActions) }

    @Test fun todayGroups() = shot("today-groups") { TodayScreen(today.copy(tasks = tasks.take(2), standings = listOf(video, shopping, standing)), todayActions) }

    private val taskActions = TaskActions({}, {}, {}, {}, {}, {})
    @Test fun tasks() = shot("tasks") { TasksScreen(tasks, taskActions) }
    @Test fun tasksDone() = shot("tasks-done") { TasksScreen(listOf(tasks[0].copy(doneAt = 1), tasks[1]), taskActions) }

    @Test fun focus() = shot("focus") { FocusScreen(focusing, {}, {}, {}) }
    @Test fun focusPast() = shot("focus-past") { FocusScreen(focusing.copy(done = 23 * MINUTE + 8 * SECOND), {}, {}, {}) }
    @Test fun focusLong() = shot("focus-long") { FocusScreen(focusing.copy(done = 104 * MINUTE + 8 * SECOND), {}, {}, {}) }
    @Test fun focusDark() = shot("focus-dark") { FocusScreen(focusing, {}, {}, {}, { 1f }) }
    @Test fun focusPastDark() = shot("focus-past-dark-half") { FocusScreen(focusing.copy(done = 23 * MINUTE + 8 * SECOND), {}, {}, {}, { 0.5f }) }
    private val resting = Resting(3 * MINUTE + 20 * SECOND, 5 * MINUTE, tasks[0], "11:04", listOf("Social"), social)
    @Test fun takeABreak() = shot("break") { BreakScreen(resting, {}, {}) }
    @Test fun restMany() = shot("break-many") { BreakScreen(resting.copy(open = listOf("Social", "Video and news", "Everything else"), apps = social + listOf("Tube", "News")), {}, {}) }
    @Test fun restOver() = shot("break-over") { BreakScreen(resting.copy(left = 0, open = emptyList(), apps = emptyList()), {}, {}) }
    @Test fun restDark() = shot("break-dark") { BreakScreen(resting, {}, {}, { 1f }) }
    @Test fun paused() = shot("paused") { PausedScreen(tasks[0].title, tasks[0].next, "10:41", FakeApps.essentials(), {}, {}) }
    @Test fun stopped() = shot("stopped") { StoppedScreen(23, "Write the two pointer loop, then test an empty list", {}, {}, {}) }

    private val limitsActions = LimitsActions({}, {}, {}, {}, {}, {}, {}, {})
    @Test fun limits() = shot("limits") { LimitsScreen(LimitsState(listOf(standing), config, false, 2), limitsActions) }
    @Test fun closeNow() = shot("close-now") {
        CloseScreen(listOf(Closable("social", "Social", social, "3 apps"), Closable("video", "Video and news", video.apps, "You closed it until 11:37"), Closable("rest", "Everything else", listOf(EVERYTHING), "Everything but essentials")), 2, { _, _ -> }, {})
    }
    @Test fun closeNowOne() = shot("close-now-one") { CloseScreen(listOf(Closable("social", "Social", social, "3 apps")), 0, { _, _ -> }, {}) }
    @Test fun limitsOpen() = shot("limits-open") {
LimitsScreen(LimitsState(listOf(standing.copy(apps = social + listOf("Tube", "News"), closed = false, line = "open", countdown = null, waits = true)), config, true, 1), limitsActions)
    }

    @Test fun limitsGroups() = shot("limits-groups") {
        LimitsScreen(LimitsState(listOf(standing, video, rest, essentials), withVideo.copy(gate = withVideo.gate.copy(closes = setOf("social", "video"))), false, 2, "3 this week"), limitsActions)
    }

    private val withVideo = config.limited(Group("video", "Video and news", setOf("Tube", "News")), null, 15 * MINUTE to 60 * MINUTE, 90 * MINUTE)
    private val open = Group("essentials", "Essentials", setOf("Phone", "Clock", "Settings", "Messages", "Maps"), kind = Group.Kind.Open)
    private val withRest = withVideo.copy(groups = withVideo.groups + open).limited(Group("rest", "Everything else", setOf("Code", "Docs"), kind = Group.Kind.Everything), null, null, 90 * MINUTE)
    @Test fun editorEverything() = editor("editor-everything", "rest", withRest, withRest, delete = true)
    @Test fun editorUsedUp() = editor("editor-used-up", "rest", config, withRest, closing = "04:00")
    @Test fun editorOpen() = editor("editor-open", "essentials", withRest, withRest)
    @Test fun editorClash() = editor("editor-clash", "video", withRest, withRest.change("video") { it.copy(apps = it.apps + "Maps") }, delete = true)
    @Test fun changes() = shot("changes") {
        ChangesScreen(
            listOf(
                "Thursday 24 December" to listOf(
                    Change("10:41", differences(withVideo, withVideo.limited(withVideo.groups[0], 5 * MINUTE to 5 * MINUTE, null, 60 * MINUTE)) { it }, "3 minutes after Loops closed. The looser part starts at 04:00"),
                    Change("09:12", listOf("Used a pass"), ""),
                ),
                "Wednesday 23 December" to listOf(Change("21:30", differences(config, withRest.change("social") { it.copy(apps = it.apps + "Tube") }) { it }, "")),
            ),
        ) {}
    }
    private fun editor(name: String, id: String, now: Rules, draft: Rules, delete: Boolean = false, closing: String? = null) =
        shot(name) { GroupEditor(id, now, draft, strictest(now, draft), closing, {}, {}, {}, {}, if (delete) ({}) else null) }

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
    @Test fun todayEvening() = shot("today-evening") { TodayScreen(today.copy(opens = false, standings = listOf(standing.copy(line = "closed until morning", countdown = null))), todayActions) }
    @Test fun mornings() = shot("mornings") { MorningsEditor(config, config, {}, {}) }
    @Test fun evenings() = shot("evenings") { withVideo.copy(night = Night(true, setOf("social", "video"), 22 * HOUR + 30 * MINUTE)).let { MorningsEditor(it, it, {}, {}) } }

    @Test fun picker() = shot("picker") { PickerScreen(Picks(Group.Kind.Picked, social.toSet() + "site:news.ycombinator.com" + "com.instagram.android", held = social.toSet() + "Tube")) { _, _ -> } }
    @Test fun pickerGroups() = shot("picker-groups") {
        PickerScreen(Picks(Group.Kind.Picked, setOf("Arcade", "Maps"), setOf("video"), others = listOf(withVideo.groups[0] to social, withVideo.groups[1] to listOf("Tube", "News")), open = mapOf("Maps" to "Essentials"))) { _, _ -> }
    }
    @Test fun pickerMac() = shot("picker-mac", FakeMac) { PickerScreen(Picks(Group.Kind.Picked, social.toSet() + setOf("mac:Loops", "mac:Chess", "Code"))) { _, _ -> } }
    @Test fun sort() = shot("sort", FakeMac) { SortScreen(Unsorted(listOf("Docs", "Maps", "Mail", "Bazaar", "Code", "Arcade", "News", "Messages", "Pics"), listOf("mac:Terminal", "mac:Chess")), "2 apps are left out", { _, _ -> }, {}, {}) }
    @Test fun sortDone() = shot("sort-done") { SortScreen(Unsorted(), "Docs counts now", { _, _ -> }, {}, {}) }
    @Test fun limitsUnsorted() = shot("limits-unsorted") { LimitsScreen(LimitsState(listOf(standing, rest, essentials), withRest, false, 2, unsorted = 20), limitsActions) }

    @Test fun pickerOpen() = shot("picker-open") { PickerScreen(Picks(Group.Kind.Open, open.apps)) { _, _ -> } }
    @Test fun pickerExcept() = shot("picker-except") { PickerScreen(Picks(Group.Kind.Everything, setOf("Code", "Docs"), open = mapOf("Maps" to "Essentials"))) { _, _ -> } }

    private val week = Usage(
        192 * MINUTE,
        listOf(AppUse("Loops", 92 * MINUTE, 85 * MINUTE), AppUse("Tube", 51 * MINUTE, 80 * MINUTE), AppUse("Code", 30 * MINUTE, 5 * MINUTE), AppUse("site:news.ycombinator.com", 19 * MINUTE, null)),
        List(7) { day -> DayUse(LocalDate.of(2026, 12, 16).toEpochDay() + day, List(12) { part -> if (day == 6 && part > 5) 0 else ((day * 5 + part * 7) % 11 - 4L).coerceAtLeast(0) * 9 * MINUTE }) },
        at(8, 0), 6,
    )
    private fun usage(name: String, usage: Usage, chosen: String?) =
        shot(name) { UsageScreen(UsageState(usage, listOf("social" to "Social", "video" to "Video and news"), chosen, 4, ZoneOffset.UTC), UsageActions({}, {}, {})) }
    @Test fun usage() = usage("usage", week, null)
    @Test fun usageGroup() = usage("usage-group", week.copy(total = 42 * MINUTE, stops = 1, busiest = null, apps = week.apps.take(1)), "social")
    @Test fun usageEmpty() = usage("usage-empty", Usage(0, emptyList(), week.days.map { it.copy(parts = List(12) { 0L }) }, null, 0), null)

    private val ready = UpdateNote("0.5.1 is ready", "Three fixes")
    private val news = UpdateState("0.5.1", "0.5.0", listOf("Scrolling the app list no longer jumps back", "A group shows the same apps on both devices", "The one minute notice shows the time that is left"))
    private val updateActions = UpdateActions({}, {}, {}, {}, {})
    @Test fun todayUpdate() = shot("today-update") { TodayScreen(today.copy(tasks = tasks.take(2), update = ready), todayActions) }
    @Test fun todayOld() = shot("today-old") {
        TodayScreen(today.copy(tasks = tasks.take(2), update = UpdateNote("Update to keep sharing", "Your limits still work here, but nothing has come from your Mac since 10:12.", old = true)), todayActions)
    }
    @Test fun updateNone() = shot("update-none") { UpdateScreen(UpdateState(null, "0.5.0"), updateActions) }
    @Test fun update() = shot("update") { UpdateScreen(news, updateActions) }
    @Test fun updateGetting() = shot("update-getting") { UpdateScreen(news.copy(got = 12 to 18), updateActions) }
    @Test fun updateBusy() = shot("update-busy") { UpdateScreen(news.copy(busy = true), updateActions) }
    @Test fun updateHere() = shot("update-here") { UpdateScreen(news.copy(here = true, first = true, problem = "Android did not take it. Try again."), updateActions) }

    private val alone = DevicesState()
    private val devicesActions = DevicesActions({}, { _, _ -> }, {}, {}, {}, {}, {}, {})
    private val together = DevicesState(listOf(DeviceLine("a", "Galaxy Note20", false, "This phone"), DeviceLine("b", "MacBook Air", true, "Up to date")), "goose-share.someone.workers.dev")
    @Test fun devices() = shot("devices") { DevicesScreen(alone, devicesActions) }
    @Test fun devicesAsked() = shot("devices-asked") { DevicesScreen(alone.copy(invited = together.host), devicesActions) }
    @Test fun devicesTogether() = shot("devices-together") { DevicesScreen(together, devicesActions) }
    @Test fun devicesStuck() = shot("devices-stuck") { DevicesScreen(together.copy(behind = Server.stuck(settings = true, clock = false, "phone")), devicesActions) }
    @Test fun devicesCode() = shot("devices-code") { DevicesScreen(together.copy(devices = together.devices.take(1), link = "https://${together.host}/join#code=K7QM2FXB", code = "K7QM2FXB", codeLeft = "04:41"), devicesActions) }
    @Test fun devicesLeaving() = shot("devices-leaving") {
        DevicesScreen(together.copy(devices = listOf(together.devices[0], together.devices[1].copy(leaving = "Goes at 04:00")), behind = "Offline. What the others used comes in later."), devicesActions)
    }

    private val setupActions = SetupActions({}, {}, {}, {}, {})
    private val setup = SetupState(usage = true, watching = false, battery = false, canBeGreyedOut = true, samsung = true, hasApps = false)
    @Test fun setup() = shot("setup") { SetupScreen(setup, setupActions) }
    @Test fun setupDone() = shot("setup-done") { SetupScreen(setup.copy(watching = true, battery = true, samsung = false, hasApps = true), setupActions) }
}
