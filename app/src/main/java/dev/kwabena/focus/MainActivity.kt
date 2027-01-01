package dev.kwabena.focus

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.data.configFromJson
import dev.kwabena.focus.data.toJson
import dev.kwabena.focus.data.zone
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Session
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.catchers
import dev.kwabena.focus.rules.closes
import dev.kwabena.focus.rules.usage
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.rules.zone
import dev.kwabena.focus.share.Invite
import dev.kwabena.focus.share.Link
import dev.kwabena.focus.share.Server
import dev.kwabena.focus.share.Updates
import dev.kwabena.focus.ui.ANYTHING
import dev.kwabena.focus.ui.Apps
import dev.kwabena.focus.ui.Change
import dev.kwabena.focus.ui.ChangesScreen
import dev.kwabena.focus.ui.CloseScreen
import dev.kwabena.focus.ui.DeviceLine
import dev.kwabena.focus.ui.DevicesActions
import dev.kwabena.focus.ui.DevicesScreen
import dev.kwabena.focus.ui.DevicesState
import dev.kwabena.focus.ui.EVERYTHING
import dev.kwabena.focus.ui.BreakScreen
import dev.kwabena.focus.ui.FocusScreen
import dev.kwabena.focus.ui.Focusing
import dev.kwabena.focus.ui.GroupEditor
import dev.kwabena.focus.ui.LeftAlone
import dev.kwabena.focus.ui.LimitsActions
import dev.kwabena.focus.ui.LimitsScreen
import dev.kwabena.focus.ui.LimitsState
import dev.kwabena.focus.ui.LocalApps
import dev.kwabena.focus.ui.MorningsEditor
import dev.kwabena.focus.ui.PausedScreen
import dev.kwabena.focus.ui.PickerScreen
import dev.kwabena.focus.ui.Picks
import dev.kwabena.focus.ui.SetupActions
import dev.kwabena.focus.ui.SetupScreen
import dev.kwabena.focus.ui.SetupState
import dev.kwabena.focus.ui.SiteIcons
import dev.kwabena.focus.ui.SortScreen
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.StoppedScreen
import dev.kwabena.focus.ui.TaskActions
import dev.kwabena.focus.ui.TasksScreen
import dev.kwabena.focus.ui.TodayActions
import dev.kwabena.focus.ui.TodayScreen
import dev.kwabena.focus.ui.TodayState
import dev.kwabena.focus.ui.UpdateActions
import dev.kwabena.focus.ui.UpdateNote
import dev.kwabena.focus.ui.UpdateScreen
import dev.kwabena.focus.ui.UpdateState
import dev.kwabena.focus.ui.Unsorted
import dev.kwabena.focus.ui.UsageActions
import dev.kwabena.focus.ui.UsageScreen
import dev.kwabena.focus.ui.UsageState
import dev.kwabena.focus.ui.answered
import dev.kwabena.focus.ui.clockTime
import dev.kwabena.focus.ui.closables
import dev.kwabena.focus.ui.countdown
import dev.kwabena.focus.ui.describe
import dev.kwabena.focus.ui.differences
import dev.kwabena.focus.ui.fullDate
import dev.kwabena.focus.ui.lower
import dev.kwabena.focus.ui.minutes
import dev.kwabena.focus.ui.minutesUp
import dev.kwabena.focus.ui.rememberNow
import dev.kwabena.focus.ui.resting
import dev.kwabena.focus.ui.same
import dev.kwabena.focus.ui.show
import dev.kwabena.focus.ui.shown
import dev.kwabena.focus.ui.since
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.WatchService
import dev.kwabena.focus.watch.canReadUsage
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Place { Today, Tasks, Limits, Usage, Group, Mornings, Changes, Devices, Picker, Setup, Update, Sort, Close }

private val ConfigSaver = Saver<Config?, String>(save = { it?.toJson() }, restore = ::configFromJson)

class MainActivity : ComponentActivity() {
    /** So the ten minutes can ring. The timer works without it. */
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) invited(intent)
        show { Main() }
    }

    /** The server a link asked to share with. Nothing is shared until that is confirmed. */
    private var invite by mutableStateOf<Invite?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        invited(intent)
    }

    private fun invited(intent: Intent) {
        if (core.data.home == null) invite = intent.dataString?.let { Invite.from(it, secure = !BuildConfig.DEBUG) } ?: return
    }

    private fun phoneName() = (Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL).trim().take(60).ifEmpty { "Phone" }

    @Composable
    private fun Main() {
        val data by core.store.data.collectAsStateWithLifecycle()
        val now = rememberNow(core.clock, data)
        val config = data.configs.at(now)

        // Permissions change in Settings, so read them again on the way back.
        var visits by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) {
            visits++
            updates.look()
            onPauseOrDispose {}
        }
        val setup = remember(visits, data.configs) { setupState(config) }
        val connected by WatchService.connected.collectAsStateWithLifecycle()
        // The service takes a moment to connect after the app starts, so give it one before saying it stopped.
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(connected, setup.watching) {
            waited = false
            delay(5 * SECOND)
            waited = true
        }
        val off = when {
            !setup.watching -> data.watchedAt?.let { "since ${clockTime(it, core.clock.zone)}" } ?: "It is not set up yet"
            !connected && waited -> "Turn accessibility off and on again"
            else -> null
        }
        val standings = core.standings(data, now)
        val installed = LocalApps.current
        // Not looked up again while time goes on, so what is in the list stays where it is.
        val unsorted = remember(visits, config, data.configs, data.elsewhere) { core.toSort(installed) }
        val update by updates.state.collectAsStateWithLifecycle()
        val old = data.home?.old
        LaunchedEffect(old) { if (old != null) updates.look(again = true) }
        val note = if (old != null) UpdateNote(Server.UPDATE, Server.missing(data.home?.others.orEmpty().map { it.kind }, since(old, now, core.clock.zone)), old = true)
            else update.newer?.let { UpdateNote("${it.version} is ready", it.line) }

        var place by rememberSaveable { mutableStateOf(if (!setup.watching && data.watchedAt == null) Place.Setup else Place.Today) }
        var before by rememberSaveable { mutableStateOf(Place.Today) }
        /** The session that was just stopped, until it has been dealt with. */
        var stopped by rememberSaveable { mutableStateOf<String?>(null) }
        /** The group being edited and what the settings would become. Nothing applies until it is saved. */
        var editing by rememberSaveable { mutableStateOf("") }
        var draft by rememberSaveable(stateSaver = ConfigSaver) { mutableStateOf(null) }
        var typing by rememberSaveable { mutableStateOf(false) }
        var usageOf by rememberSaveable { mutableStateOf<String?>(null) }

        LaunchedEffect(invite) {
            if (invite != null) {
                before = Place.Limits
                place = Place.Devices
            }
        }

        fun go(to: Place) {
            before = if (to == Place.Picker || to == Place.Setup) place else Place.Limits
            place = to
        }
        fun back() {
            if (place == Place.Group) draft = null
            place = if (place == Place.Tasks || place == Place.Limits || place == Place.Usage) Place.Today else before
            before = Place.Limits
        }
        fun openTasks(another: Boolean) {
            typing = another
            go(Place.Tasks)
        }
        fun goUpdate(get: Boolean) {
            place = Place.Update
            before = Place.Today
            if (get && update.newer != null && update.step == Updates.Step.None) updates.get()
        }
        fun edit(group: String) {
            editing = group
            draft = data.configs.wanted().let { wanted ->
                // Deleted, but still here until tomorrow. Saving it now keeps it.
                if (wanted.find(group) != null) wanted else wanted.with(group, config)
            }
            go(Place.Group)
        }
        fun create() {
            val group = Group(UUID.randomUUID().toString().take(8), "", emptySet())
            editing = group.id
            val wanted = data.configs.wanted()
            go(Place.Group)
            draft = wanted.limited(group, null, 15 * MINUTE to 60 * MINUTE, null).copy(focusCloses = wanted.focusCloses + group.id)
        }

        // Icons of websites come from the websites, one time each.
        val sites = (data.configs.wanted().groups + draft?.groups.orEmpty()).flatMap { it.apps }.filter { it.startsWith(SITE) }.toSet()
        LaunchedEffect(sites) { SiteIcons.get(this@MainActivity, sites.map { it.removePrefix(SITE) }) }

        fun start(task: String?) {
            core.store.startFocus(task, core.clock.now())
            place = Place.Today
            stopped = null
            val canNotify = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        fun stop(session: Session) {
            core.store.stopFocus(core.clock.now())
            stopped = session.id.takeIf { data.tasks.any { task -> task.id == session.task } }
        }

        val session = data.history.session
        val ended = data.history.sessions.firstOrNull { it.id == stopped }
        if (session != null) {
            val task = data.tasks.firstOrNull { it.id == session.task }
            if (session.running) {
                val focusing = focusing(session, task?.title, task?.next, config, now)
                LeftAlone(::lower, news = focusing.past, stays = true) { dark ->
                    FocusScreen(focusing, { stop(session) }, { core.store.pauseFocus(core.clock.now()) }, core::startRest, dark)
                }
            } else {
                PausedScreen(
                    task?.title ?: ANYTHING, task?.next.orEmpty(), clockTime(session.runs.last().end ?: now, core.clock.zone), LocalApps.current.essentials(),
                    onBack = { core.store.resumeFocus(core.clock.now()) }, onStop = { stop(session) },
                )
            }
            return
        }
        val rest = resting(core.rules, config, data.history, data.tasks, core.clock.zone.zone(), now, LocalApps.current::alike)
        if (rest != null) {
            LeftAlone(::lower, news = rest.over, stays = !rest.over) { dark ->
                BreakScreen(rest, { core.store.endRest(core.clock.now()); place = Place.Today }, { start(rest.task?.id) }, dark)
            }
            return
        }
        if (ended != null) {
            val task = data.tasks.first { it.id == ended.task }
            BackHandler { stopped = null }
            StoppedScreen(
                ended.done(now) / MINUTE, task.next,
                onSave = { next -> core.store.changeTask(task.id) { it.copy(next = next) }; stopped = null },
                onSkip = { stopped = null },
                onDone = { core.store.changeTask(task.id) { it.copy(doneAt = core.clock.now()) }; stopped = null },
            )
            return
        }

        BackHandler(place != Place.Today) { back() }
        val today = core.rules.days(config).start(now)
        val tasks = data.tasks.filter { (it.doneAt ?: now) >= today }
        fun add(text: String) {
            core.store.addTask(text)
        }
        when (place) {
            Place.Today -> TodayScreen(
                TodayState(
                    fullDate(now, core.clock.zone), clockTime(now, core.clock.zone), tasks.filter { it.doneAt == null }, config.focusLength, standings, off, note,
                    opens = !core.rules.winding(config, data.history, now),
                ),
                TodayActions(
                    { start(it.id) }, ::add, { openTasks(false) }, { openTasks(true) }, { go(Place.Limits) }, { go(Place.Usage) }, { go(Place.Setup) },
                    { if (config.groups.any { it.kind == Group.Kind.Picked }) go(Place.Picker) else create() },
                    { goUpdate(false) }, { goUpdate(true) },
                ),
            )
            Place.Tasks -> TasksScreen(tasks, TaskActions(
                back = ::back,
                add = ::add,
                done = { task -> core.store.changeTask(task.id) { it.copy(doneAt = if (it.doneAt == null) core.clock.now() else null) } },
                first = { core.store.doFirst(it.id) },
                change = { task -> core.store.changeTask(task.id) { it.copy(title = task.title, next = task.next, minutes = task.minutes) } },
                remove = { core.store.removeTask(it.id) },
            ), typing)
            Place.Limits -> LimitsScreen(
                LimitsState(standings, config, data.configs.wanted() != config, core.rules.passesLeft(config, data.history, now), core.changesNote(data, now), off, data.home?.others?.map { it.name }, link.status.collectAsStateWithLifecycle().value != Link.Status.Offline, link.stuck.collectAsStateWithLifecycle().value != null, unsorted.size),
                LimitsActions({ place = Place.Today }, { go(Place.Usage) }, ::edit, ::create, { go(Place.Mornings) }, { go(Place.Setup) }, { go(Place.Changes) }, { go(Place.Devices) }, { go(Place.Sort) }, { go(Place.Close) }),
            )
            Place.Close -> CloseScreen(
                closables(core.rules, config, data.history, core.clock.zone.zone(), now, LocalApps.current::alike), core.rules.passesLeft(config, data.history, now),
                onClose = { groups, length -> core.closeNow(groups, length); back() }, onBack = ::back,
            )
            Place.Sort -> {
                val apps = LocalApps.current
                var said by remember { mutableStateOf<String?>(null) }
                SortScreen(
                    unsorted, said, { picked, answer ->
                        core.answer(picked.flatMap(apps::same).toSet(), answer)
                        said = answered(picked.map(apps::name), answer)
                    },
                    onUndo = { core.undo(); said = null }, onBack = ::back,
                )
            }
            Place.Usage -> {
                val groups = config.groups.filter { it.kind != Group.Kind.Open && !it.empty }
                val chosen = groups.firstOrNull { it.id == usageOf }
                val week = remember(data, now / MINUTE, chosen) { 
                    usage(data.history, data.stops, core.rules.days(config), now) { chosen == null || config.covers(chosen.id, it) }
                }
                UsageScreen(
                    UsageState(week, groups.map { it.id to it.name }, chosen?.id, config.dayStartHour, core.clock.zone, data.home?.others?.isNotEmpty() == true),
                    UsageActions({ usageOf = it }, { place = Place.Today }, { go(Place.Limits) }),
                )
            }
            Place.Group -> {
                val current = draft ?: data.configs.wanted()
                val today = remember(current, config) { core.today(current) }
                GroupEditor(
                    editing, config, current, today, core.closing(editing, current)?.let { clockTime(it, core.clock.zone) }, onChange = { draft = it }, onBack = ::back, onPick = { go(Place.Picker) },
                    onSave = {
                        core.change(current.copy(groups = current.groups.map { it.copy(name = it.name.trim().ifEmpty { "Group" }) }))
                        back()
                    },
                    onDelete = {
                        core.change(data.configs.wanted().without(editing))
                        back()
                    }.takeIf { editing != Config.ESSENTIALS && data.configs.wanted().find(editing) != null },
                )
            }
            Place.Mornings -> MorningsEditor(config, data.configs.wanted(), ::back) { core.change(it); back() }
            Place.Changes -> ChangesScreen(core.changes(data, now, LocalApps.current::name), ::back)
            Place.Devices -> Devices(data, now, ::back)
            Place.Update -> Update(update, ::back)
            Place.Picker -> {
                val current = draft ?: data.configs.wanted()
                // Straight from Today or the first run, it is about the first group and applies at once.
                val group = if (draft == null) (current.groups.firstOrNull { it.kind == Group.Kind.Picked } ?: current.groups.first()).id else editing
                val state = remember { core.picks(group, current) }
                PickerScreen(state) { apps, groups ->
                    val changed = current.change(group) { it.copy(apps = apps, groups = groups) }
                    if (draft == null) core.change(changed) else draft = changed
                    back()
                }
            }
            Place.Setup -> SetupScreen(setup.copy(stuck = setup.watching && off != null), SetupActions(
                usage = { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                watching = { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                battery = ::askForBattery,
                appInfo = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) },
                next = { if (setup.hasApps) back() else { place = Place.Picker; before = Place.Today } },
            ))
        }
    }

    @Composable
    private fun Update(state: Updates.State, back: () -> Unit) {
        val step = state.step
        fun megabytes(bytes: Long) = ((bytes + 500_000) / 1_000_000).toInt()
        UpdateScreen(
            UpdateState(
                state.newer?.version, BuildConfig.VERSION_NAME, state.newer?.news.orEmpty(),
                got = (step as? Updates.Step.Getting)?.let { megabytes(it.done) to megabytes(it.all) },
                here = step == Updates.Step.Here, busy = step == Updates.Step.Installing || state.looking,
                first = !packageManager.canRequestPackageInstalls(), problem = state.problem,
            ),
            UpdateActions(back, updates::get, updates::stop, updates::install) { updates.look(again = true) },
        )
    }

    @Composable
    private fun Devices(data: Data, now: Long, back: () -> Unit) {
        val scope = rememberCoroutineScope()
        val status by link.status.collectAsStateWithLifecycle()
        var busy by remember { mutableStateOf(false) }
        var problem by remember { mutableStateOf<String?>(null) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var code by remember { mutableStateOf<Pair<String, Long>?>(null) }
        val home = data.home
        LaunchedEffect(home?.token, status) { if (home != null) link.lookAgain() }
        // The other device used it, so it is in the list now.
        var count by remember { mutableIntStateOf(home?.devices?.size ?: 0) }
        LaunchedEffect(home?.devices?.size) {
            val size = home?.devices?.size ?: 0
            if (size > count) adding = false
            count = size
        }
        BackHandler(adding) { adding = false }
        // While there is a code, somebody is about to use it.
        LaunchedEffect(adding) {
            code = null
            problem = null
            while (adding) {
                // Not the last second of one, because it still has to be typed.
                if ((code?.second ?: 0) < core.clock.now() + SECOND) code = link.code()
                problem = if (code == null) "Your server did not answer." else null
                delay(2 * SECOND)
                link.lookAgain()
            }
        }
        fun attempt(work: suspend () -> Unit) {
            busy = true
            problem = null
            scope.launch {
                work()
                busy = false
            }
        }
        val left = code?.let { it.second - now }?.takeIf { it > 0 }
        DevicesScreen(
            DevicesState(
                devices = home?.devices.orEmpty().sortedBy { it.id != home?.device }.map { device ->
                    val ago = (now - device.seen) / MINUTE
                    DeviceLine(
                        device.id, device.name, device.kind == "mac",
                        when {
                            device.id == home?.device -> "This phone"
                            ago < 3 -> "Up to date"
                            ago < 60 -> "Last seen ${minutes(ago)} ago"
                            ago < 24 * 60 -> "Last seen at ${clockTime(device.seen, core.clock.zone)}"
                            else -> "Last seen on ${fullDate(device.seen, core.clock.zone)}"
                        },
                        home?.leaving?.get(device.id)?.let { if (device.id == home.device) "Stops sharing at 04:00" else "Goes at 04:00" },
                    )
                },
                host = home?.host.orEmpty(),
                behind = if (home?.old != null) "Update Goose to go on sharing." else if (status == Link.Status.Offline) "Offline. What the others used comes in later." else link.stuck.collectAsStateWithLifecycle().value,
                invited = invite?.host, busy = busy, problem = problem,
                link = if (!adding || home == null) null else code?.first?.takeIf { left != null }?.let { Invite.link(home.server, it) }.orEmpty(),
                code = code?.first.orEmpty(), codeLeft = left?.let(::countdown).orEmpty(),
            ),
            DevicesActions(
                back = { if (adding) adding = false else { invite = null; back() } },
                typed = { code, server ->
                    val typed = Invite.typed(code, server, secure = !BuildConfig.DEBUG)
                    if (typed == null) problem = "That does not look right. A code has eight letters and digits, and it needs the server too."
                    else attempt { problem = link.join(typed, phoneName()) }
                },
                join = { invite?.let { wanted -> attempt { problem = link.join(wanted, phoneName()); if (problem == null) invite = null } } },
                cancel = { invite = null; problem = null },
                add = { adding = true },
                copy = { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Goose", it)) },
                remove = link::remove,
                keep = link::keep,
            ),
        )
    }

    private fun focusing(session: Session, task: String?, next: String?, config: Config, now: Long): Focusing {
        val done = session.done(now)
        val left = config.focusLength - done
        // Once past it, the moment it was reached is the end of the run it happened in, less what came after.
        var over = -left
        var reached = now + left
        for (run in session.runs.reversed()) {
            val end = run.end ?: now
            if (over <= end - run.start) {
                reached = if (left > 0) now + left else end - over
                break
            }
            over -= end - run.start
        }
        return Focusing(
            task ?: ANYTHING, next.orEmpty(), done, config.focusLength, clockTime(session.start, core.clock.zone), clockTime(reached, core.clock.zone),
            config.focusCloses.flatMap { config.shown(it) }.distinct().filter { config.opener(it) == null }.let { if (EVERYTHING in it) listOf(EVERYTHING) else it.sorted() },
        )
    }

    private fun setupState(config: Config) = SetupState(
        usage = canReadUsage(),
        watching = WatchService.isOn(this),
        battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
        canBeGreyedOut = Build.VERSION.SDK_INT >= 33,
        samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true),
        hasApps = config.groups.any { it.kind != Group.Kind.Open && !it.empty },
        shared = core.data.home != null,
    )

    private fun open(settings: String) = startActivity(Intent(settings))

    /** Google Play limits who may ask this directly. The app is not on Google Play. */
    @SuppressLint("BatteryLife")
    private fun askForBattery() = startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null)))
}

/** What the picker needs to know about [group], in the settings being edited. */
private fun Core.picks(group: String, wanted: Config): Picks {
    val about = wanted.find(group)!!
    val none = wanted.change(group) { it.copy(apps = emptySet(), groups = emptySet()) }
    return Picks(
        about.kind, about.apps, about.groups,
        held = if (about.kind == Group.Kind.Picked) today(none).apps(group) else emptySet(),
        others = wanted.canHold(group).filter { !it.empty }.map { it to wanted.apps(it.id).sorted() },
        open = wanted.groups.filter { it.kind == Group.Kind.Open && it.id != group }.flatMap { open -> wanted.apps(open.id).map { it to open.name } }.toMap(),
    )
}

/** Apps that were never sorted, on all devices. What was used most comes first. */
private fun Core.toSort(apps: Apps): Unsorted {
    if (config.catchers().isEmpty()) return Unsorted()
    val used = data.history.uses.groupBy { apps.alike(it.app) }.mapValues { (_, uses) -> uses.sumOf { it.span.length } }
    fun List<String>.left() = unsorted(this).let { left -> filter { it in left } }.sortedByDescending { used[it] ?: 0 }
    val here = apps.all().left()
    return Unsorted(here, apps.elsewhere().left().filter { apps.alike(it) !in here })
}

private fun Core.changesNote(data: Data, now: Long): String {
    val count = data.edits.count { it.time > now - 7 * 24 * HOUR }
    return if (count == 0) "" else "$count this week"
}

/** Changes and passes, by day, the latest first. */
private fun Core.changes(data: Data, now: Long, name: (String) -> String): List<Pair<String, List<Change>>> {
    val zone = clock.zone
    val edits = data.edits.map { edit ->
        val after = edit.stop?.let {
            val ago = (edit.time - it.time) / MINUTE
            "${if (ago == 0L) "Right" else minutes(ago)} after ${name(it.app)} closed"
        }
        val start = if (!edit.waits) null else if (rules.days(edit.after).next(edit.time) > now) "The looser part starts at 04:00" else "The looser part started at 04:00"
        edit.time to Change(clockTime(edit.time, zone), differences(edit.before, edit.after, name), listOfNotNull(after, start).joinToString(". "))
    }.filter { it.second.lines.isNotEmpty() }
    val passes = data.history.passes.map { it.start to Change(clockTime(it.start, zone), listOf("Used a pass"), "") }
    return (edits + passes).sortedByDescending { it.first }.groupBy({ fullDate(it.first, zone) }, { it.second }).toList()
}
