package dev.kwabena.focus

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.rules.Session
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.ui.ANYTHING
import dev.kwabena.focus.ui.FocusScreen
import dev.kwabena.focus.ui.Focusing
import dev.kwabena.focus.ui.LimitsActions
import dev.kwabena.focus.ui.LimitsScreen
import dev.kwabena.focus.ui.LimitsState
import dev.kwabena.focus.ui.LocalApps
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
import dev.kwabena.focus.ui.clockTime
import dev.kwabena.focus.ui.countdown
import dev.kwabena.focus.ui.fullDate
import dev.kwabena.focus.ui.minutes
import dev.kwabena.focus.ui.minutesUp
import dev.kwabena.focus.ui.rememberNow
import dev.kwabena.focus.ui.show
import dev.kwabena.focus.watch.WatchService
import dev.kwabena.focus.watch.canReadUsage
import kotlinx.coroutines.delay

private enum class Place { Today, Tasks, Limits, Social, Mornings, Picker, Setup }

class MainActivity : ComponentActivity() {
    /** So the ten minutes can ring. The timer works without it. */
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show { Main() }
    }

    @Composable
    private fun Main() {
        val data by core.store.data.collectAsStateWithLifecycle()
        val now = rememberNow(core.clock, data)
        val config = data.configs.at(now)

        // Permissions change in Settings, so read them again on the way back.
        var visits by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) {
            visits++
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
        val standing = core.standing(data, now).copy(off = off)

        var place by rememberSaveable { mutableStateOf(if (!setup.watching && data.watchedAt == null) Place.Setup else Place.Today) }
        var before by rememberSaveable { mutableStateOf(Place.Today) }
        /** The session that was just stopped, until it has been dealt with. */
        var stopped by rememberSaveable { mutableStateOf<String?>(null) }

        fun go(to: Place) {
            before = if (to == Place.Picker || to == Place.Setup) place else Place.Limits
            place = to
        }
        fun back() {
            place = if (place == Place.Tasks || place == Place.Limits) Place.Today else before
            before = Place.Limits
        }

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
                FocusScreen(focusing(session, task?.title, task?.next, config, now), { stop(session) }, { core.store.pauseFocus(core.clock.now()) })
            } else {
                PausedScreen(
                    task?.title ?: ANYTHING, task?.next.orEmpty(), clockTime(session.runs.last().end ?: now, core.clock.zone), LocalApps.current.essentials(),
                    onBack = { core.store.resumeFocus(core.clock.now()) }, onStop = { stop(session) },
                )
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
        val tasks = data.tasks.filter { it.doneAt == null || it.doneAt >= today }
        fun add(text: String) {
            core.store.addTask(text)
        }
        when (place) {
            Place.Today -> TodayScreen(
                TodayState(fullDate(now, core.clock.zone), clockTime(now, core.clock.zone), tasks.filter { it.doneAt == null }, config.focusLength, standing),
                TodayActions({ start(it.id) }, ::add, { go(Place.Tasks) }, { go(Place.Limits) }, { go(Place.Setup) }, { go(Place.Picker) }),
            )
            Place.Tasks -> TasksScreen(tasks, TaskActions(
                back = ::back,
                add = ::add,
                done = { task -> core.store.changeTask(task.id) { it.copy(doneAt = if (it.doneAt == null) core.clock.now() else null) } },
                first = { core.store.doFirst(it.id) },
                change = { task -> core.store.changeTask(task.id) { it.copy(title = task.title, next = task.next, minutes = task.minutes) } },
                remove = { core.store.removeTask(it.id) },
            ))
            Place.Limits -> LimitsScreen(
                LimitsState(standing, config, data.configs.wanted() != config, core.rules.passesLeft(config, data.history, now)),
                LimitsActions({ place = Place.Today }, { go(Place.Social) }, { go(Place.Mornings) }, { go(Place.Setup) }),
            )
            Place.Social -> SocialEditor(config, data.configs.wanted(), ::back, { go(Place.Picker) }) { core.change(it); back() }
            Place.Mornings -> MorningsEditor(config, data.configs.wanted(), ::back) { core.change(it); back() }
            Place.Picker -> PickerScreen(config.apps(Config.SOCIAL), data.configs.wanted().apps(Config.SOCIAL)) { apps ->
                val wanted = core.data.configs.wanted()
                core.change(wanted.copy(groups = wanted.groups.map { if (it.id == Config.SOCIAL) it.copy(apps = apps) else it }))
                back()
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
            config.apps(Config.SOCIAL).sorted(),
        )
    }

    private fun setupState(config: Config) = SetupState(
        usage = canReadUsage(),
        watching = WatchService.isOn(this),
        battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
        canBeGreyedOut = Build.VERSION.SDK_INT >= 33,
        samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true),
        hasApps = config.apps(Config.SOCIAL).isNotEmpty(),
    )

    private fun open(settings: String) = startActivity(Intent(settings))

    /** Google Play limits who may ask this directly. The app is not on Google Play. */
    @SuppressLint("BatteryLife")
    private fun askForBattery() = startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null)))
}

fun Core.standing(data: Data, now: Long): Standing {
    val config = data.configs.at(now)
    val group = config.groups.first { it.id == Config.SOCIAL }
    val status = rules.group(group.id, config, data.history, now)
    val zone = clock.zone
    return Standing(
        name = group.name,
        apps = group.apps.sorted(),
        closed = status.closed != null,
        line = when (val reason = status.closed) {
            null -> if (status.passUntil != null) "open on a pass until ${clockTime(status.passUntil!!, zone)}" else "open"
            is Reason.Break -> "opens at ${clockTime(reason.until, zone)}"
            is Reason.Day -> "opens tomorrow"
            is Reason.Gate -> "opens after ${minutes(minutesUp(reason.left))}"
            Reason.Focus -> "closed until you stop"
        },
        countdown = (status.closed as? Reason.Break)?.let { countdown(it.until - now) },
        dayLeft = status.dayLeft ?: 0,
    )
}
