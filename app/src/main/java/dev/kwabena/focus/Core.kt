package dev.kwabena.focus

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.PowerManager
import dev.kwabena.focus.data.Anchor
import dev.kwabena.focus.data.AndroidTime
import dev.kwabena.focus.data.Clock
import dev.kwabena.focus.data.Data
import dev.kwabena.focus.data.Store
import dev.kwabena.focus.data.zone
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Dated
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.Rules
import dev.kwabena.focus.rules.Slack
import dev.kwabena.focus.rules.Status
import dev.kwabena.focus.rules.answer
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.change
import dev.kwabena.focus.rules.keepNew
import dev.kwabena.focus.rules.keepShut
import dev.kwabena.focus.rules.known
import dev.kwabena.focus.rules.rebase
import dev.kwabena.focus.rules.recent
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.rules.unanswer
import dev.kwabena.focus.rules.unsorted
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.rules.zone
import dev.kwabena.focus.share.Agreed
import dev.kwabena.focus.share.Link
import dev.kwabena.focus.share.Shelf
import dev.kwabena.focus.share.Updates
import dev.kwabena.focus.share.Wire
import dev.kwabena.focus.ui.closeUntil
import dev.kwabena.focus.ui.essentials
import dev.kwabena.focus.ui.fixed
import dev.kwabena.focus.watch.LET_BE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The one place the screens and the service ask what is going on, so they cannot disagree. */
class Core(
    val store: Store,
    val clock: Clock,
    /** Apps that are never closed on this phone, and what Essentials starts with. */
    private val essentials: (() -> Pair<Set<String>, Set<String>>)? = null,
    /** When an app came onto the phone. Null when that is not known. */
    private val installed: (String) -> Long? = { null },
) {
    init {
        store.time = clock::now
        keepOpen()
        // It may have stopped right after they came in.
        settle()
    }

    val data: Data get() = store.data.value
    val config: Config get() = data.configs.at(clock.now())
    val rules: Rules get() = Rules(clock.zone.zone(), data.configs)

    /** Null when no rule covers [app]. */
    fun status(app: String, now: Long = clock.now()): Status? = rules.app(app, data.configs.at(now), data.history, now)

    fun change(wanted: Config) {
        val now = clock.now()
        store.change(wanted, now, rules.days(config).next(now), slack(wanted, now))
    }

    // Apps nobody ever said anything about, which a group with everything in it closes all the same.

    /** When the question about an app was closed without an answer. */
    private val letBe = HashMap<String, Long>()
    /** The apps that were answered for last, for as long as that can be undone. */
    private var answered = emptySet<String>()

    fun unsorted(apps: Collection<String>): Set<String> = config.unsorted(data.configs.wanted().unsorted(apps))
    fun unsorted(app: String): Boolean = unsorted(listOf(app)).isNotEmpty()

    fun asks(app: String, now: Long): Boolean = unsorted(app) && now - (letBe[app] ?: Long.MIN_VALUE / 2) > LET_BE

    /** The question about [app] was closed. It is asked again the next time the app is opened. */
    fun letBe(app: String) { letBe[app] = clock.now() }

    /** What somebody says about [apps]. It applies at once, but only to those that were never sorted. */
    fun answer(apps: Set<String>, answer: Answer) {
        answered = unsorted(apps)
        if (answered.isEmpty()) return
        val now = clock.now()
        val wanted = data.configs.wanted().answer(answered, answer)
        store.change(wanted, now, rules.days(config).next(now), slack(wanted, now).copy(answered = answered))
    }

    /** Takes back the last answer, and nothing else. */
    fun undo() {
        val now = clock.now()
        val wanted = data.configs.wanted().unanswer(answered)
        store.change(wanted, now, rules.days(config).next(now), slack(wanted, now).copy(undone = answered))
        answered = emptySet()
    }

    /** What [change] would make of [wanted] today. */
    fun today(wanted: Config): Config = clock.now().let { strictest(data.configs.at(it), wanted, slack(wanted, it)) }

    /** When [group] would open again, if [wanted] closes it on the spot because of what was used before. */
    fun closing(group: String, wanted: Config): Long? {
        val now = clock.now()
        fun closed(config: Config) = rules.group(group, config, data.history, now).closed
        return if (closed(config) == null) closed(today(wanted))?.until else null
    }

    private fun slack(wanted: Config, now: Long): Slack {
        val picked = wanted.groups.filter { it.kind != Group.Kind.Picked }.flatMap { wanted.apps(it.id) } - data.configs.at(now).groups.flatMap { it.apps }.toSet()
        return Slack(data.configs.at(rules.days(config).start(now)), picked.filter { isNew(it, now) }.toSet())
    }

    /** Whether [app] was put on the phone in the last day, and is not one that was only taken off and put back. */
    private fun isNew(app: String, now: Long): Boolean {
        val since = now - 24 * HOUR
        return (installed(app) ?: return false) >= since && (store.firstUse(app) ?: now) >= since &&
            data.configs.none { dated -> dated.from < since && dated.config.groups.any { app in it.apps } }
    }

    private fun keepOpen() = essentials?.invoke()?.let { (fixed, first) -> store.keepOpen(fixed, first) }

    /** The settings, if other devices do not have them yet, and the version they were made from. */
    fun unshared(): Agreed? {
        val now = clock.now()
        val mine = data.configs.recent(now)
        val agreed = store.agreed
        return if (data.home == null || store.arrived != null || agreed?.list?.recent(now) == mine) null else Agreed(agreed?.seq ?: 0, mine)
    }

    private fun List<Dated>.recent(now: Long) = recent(now, rules.days(config), data.history.shut(now))

    /**
     * Takes over settings from another device. If they were changed here in the meantime, both changes are made. What is
     * looser about that waits for the next day, like any change.
     */
    fun settle() {
        val theirs = store.arrived ?: return
        val given = theirs.list.keepNew(data.configs).keepShut(data.configs, data.history.shut(clock.now()))
        val now = clock.now()
        val mine = data.configs.recent(now)
        val agreed = store.agreed
        val changed = when {
            theirs.list.recent(now) == mine -> false
            agreed != null -> agreed.list.recent(now) != mine
            // Joining. Settings nobody made here have nothing to add.
            else -> data.edits.isNotEmpty() || mine.wanted().groups.any { it.kind != Group.Kind.Open && !it.empty }
        }
        val both = if (changed) rebase(agreed?.list?.wanted() ?: Config.first(), mine.wanted(), given.wanted()) else given.wanted()
        // What was answered here a moment ago goes on being so.
        val answered = config.known()
        val configs = if (both == given.wanted()) given else given.change(both, now, rules.days(both).next(now), slack(both, now).copy(answered = answered))
        store.settle(configs, theirs)
        keepOpen()
    }

    /** Closes [groups] for as long as the one of CLOSE_FOR with this number says. Nothing ends that early but a pass. */
    fun closeNow(groups: List<String>, choice: Int) = clock.now().let { store.shut(groups, closeUntil(choice, it, rules.days(config)), it) }

    /** Ends focus and starts a break. */
    fun startRest() = store.startRest(config.restLength, clock.now())

    fun usePass(): Boolean {
        val now = clock.now()
        if (rules.passesLeft(config, data.history, now) == 0 || data.history.session?.running == true) return false
        store.usePass(config.passes.length, now)
        return true
    }
}

class FocusApp : Application() {
    val core: Core by lazy {
        val clock = Clock(AndroidTime(this), prefs().anchor()) { prefs().save(it) }
        Core(
            Store(this, clock.now()), clock,
            installed = { app -> try { packageManager.getPackageInfo(app, 0).firstInstallTime } catch (_: PackageManager.NameNotFoundException) { null } },
            essentials = { fixed().toSet() to essentials().toSet() },
        )
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val updates: Updates by lazy { Updates(this, scope) }
    val link: Link by lazy { Link(core, Wire(), Shelf(this, core.store), scope) }

    override fun onCreate() {
        super.onCreate()
        link.awake(getSystemService(PowerManager::class.java).isInteractive)
        link.start()
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = link.awake(intent.action == Intent.ACTION_SCREEN_ON)
            },
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
        )
        scope.launch {
            core.store.data.map { Triple(it.history.sessions, it.history.rests, it.configs) }.distinctUntilChanged().collect { Ring.set(this@FocusApp, core, core.data) }
        }
    }

    private fun prefs() = getSharedPreferences("clock", Context.MODE_PRIVATE)

    private fun SharedPreferences.anchor() =
        getString("zone", null)?.let { Anchor(getInt("boot", 0), getLong("offset", 0), it) }

    private fun SharedPreferences.save(anchor: Anchor) = edit()
        .putInt("boot", anchor.boot).putLong("offset", anchor.offset).putString("zone", anchor.zoneName).apply()
}

val Context.core: Core get() = (applicationContext as FocusApp).core
val Context.link: Link get() = (applicationContext as FocusApp).link
val Context.updates: Updates get() = (applicationContext as FocusApp).updates
