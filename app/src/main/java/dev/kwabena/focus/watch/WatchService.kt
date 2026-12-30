package dev.kwabena.focus.watch

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Browser
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import dev.kwabena.focus.AskActivity
import dev.kwabena.focus.BlockActivity
import dev.kwabena.focus.BuildConfig
import dev.kwabena.focus.MainActivity
import dev.kwabena.focus.core
import dev.kwabena.focus.page.PageServer
import dev.kwabena.focus.ui.InstalledApps
import dev.kwabena.focus.ui.hasIcon
import dev.kwabena.focus.updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Tells the watcher which apps are on screen, and does what it asks. */
class WatchService : AccessibilityService(), Hands {
    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { look(glance = true) }
    private val tick = Runnable { watcher?.tick() }
    private var watcher: Watcher? = null
    private var scope: CoroutineScope? = null
    private var hidden = emptySet<String>()
    /** Apps known to have an icon to open them with. */
    private val opened = mutableSetOf<String>()
    private var last = emptyList<Seen>()
    private val warning by lazy { Warning(this) }
    private val browsers by lazy { Browsers(this) }
    private val pages by lazy { PageServer(this, InstalledApps(this)) }
    /** Whether a browser is on screen, with a website to look out for. */
    private var browsing = false
    /** The website last seen in each browser, for while its address bar is out of sight. */
    private val hosts = mutableMapOf<String, String?>()

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                handler.removeCallbacks(tick)
                watcher?.rest()
                last = emptyList()
            } else {
                lookSoon()
            }
        }
    }

    override fun onServiceConnected() {
        hidden = quietApps()
        fillGap(core) { it !in hidden && opens(it) }
        watcher = Watcher(core, this)
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        // Starting focus, using a pass or changing a limit can close or open what is on screen.
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).apply {
            launch {
                core.store.data.map { listOf(it.configs, it.history.sessions, it.history.passes, it.history.shuts) }.distinctUntilChanged().drop(1).collect { lookSoon() }
            }
        }
        connected.value = true
        lookSoon()
        if (updates.justHappened()) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = lookSoon()

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        val running = watcher ?: return
        watcher = null
        connected.value = false
        running.rest()
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(screen)
        scope?.cancel()
        pages.close()
    }

    /** Events come in bursts while a screen opens, so look now and once more when it has settled. */
    private fun lookSoon() {
        handler.removeCallbacks(look)
        look()
        handler.postDelayed(look, SETTLE)
    }

    private fun look(glance: Boolean = false) {
        var asking = false
        browsing = false
        var apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.flatMap { window ->
            val app = window.root?.packageName?.toString()
            val question = app != null && app.endsWith(".permissioncontroller")
            if (question) asking = true
            when {
                app == null || question || app in hidden || !opens(app) -> emptyList()
                window.isInPictureInPictureMode || !browsers.has(app) -> listOf(Seen(app, window.isInPictureInPictureMode))
                else -> websites(app, window)
            }
        }.distinct()
        // What is behind our own question can be seen and not used, except for a video in a small window.
        if (AskActivity.asking) apps = apps.filter { it.floating }
        // Android leaves out an app that is behind a permission question, but it is still the one in use.
        if (asking) apps = (apps + last).distinct()
        // Moving to another page in a browser tells nobody, so keep looking while one is open.
        if (browsing) {
            handler.removeCallbacks(look)
            handler.postDelayed(look, GLANCE)
        }
        if (glance && apps == last) return
        last = apps
        if (BuildConfig.DEBUG) Log.d(TAG, "seen $apps")
        watcher?.see(apps)
    }

    /** Parts of Android, like the screen of a running call, are not apps anyone opened. A group with everything in it must not close them, and nobody could leave them out of it. */
    private fun opens(app: String) = app in opened || hasIcon(app).also { if (it) opened += app }

    /** The browser, and the website in it if that is in a group. */
    private fun websites(browser: String, window: AccessibilityWindowInfo): List<Seen> {
        val config = core.config
        val chosen = config.groups.flatMap { it.apps }.toSet()
        if (chosen.none(::hasSite)) return listOf(Seen(browser))
        browsing = true
        val bar = browsers.again(browser) ?: run {
            forgetNodes()
            window.root?.let(browsers::find) ?: Bar.Unknown
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "bar $bar")
        if (bar is Bar.At || browser !in hosts) hosts[browser] = (bar as? Bar.At)?.host
        val site = hosts[browser]?.let { siteIn(it, chosen) } ?: return listOf(Seen(browser))
        // Time on the site is not also time in the browser, unless a group has the browser and not the site as an exception.
        return listOfNotNull(Seen(site, browser = browser), Seen(browser).takeIf { config.countsBrowser(browser, site) })
    }

    /** Android keeps a copy of what it showed us, and only drops it for events this service does not ask for. */
    private fun forgetNodes() {
        if (Build.VERSION.SDK_INT >= 33) clearCache() else serviceInfo = serviceInfo
    }

    /** The launcher, the system and this app are never counted. */
    private fun quietApps(): Set<String> {
        val launchers = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        return launchers.map { it.activityInfo.packageName }.toSet() + packageName + "com.android.systemui" - "com.android.settings"
    }

    override fun wake(delay: Long) {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, delay)
    }

    override fun block(app: String) {
        Log.i(TAG, "block $app")
        BlockActivity.open(this, app)
    }

    override fun turnAway(browser: String, app: String) {
        Log.i(TAG, "turn away $app")
        val address = pages.address(app, hosts[browser].orEmpty()) ?: return block(app)
        // Not seen again until its address bar is, or a browser with its bar hidden would be sent here for ever.
        hosts[browser] = null
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage(browser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    // Asks for the same tab each time, so these do not pile up.
                    .putExtra(Browser.EXTRA_APPLICATION_ID, packageName),
            )
        } catch (_: ActivityNotFoundException) {
            block(app)
        }
    }

    override fun ask(app: String): Boolean {
        Log.i(TAG, "ask $app")
        AskActivity.open(this, app)
        return true
    }

    override fun home() {
        Log.i(TAG, "home")
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun dismiss(app: String) {
        windows.filter { it.isInPictureInPictureMode }.forEach { it.root?.performAction(AccessibilityNodeInfo.ACTION_DISMISS) }
    }

    override fun warn(app: String) {
        Log.i(TAG, "warn $app")
        warning.show(onClose = ::home)
    }

    override fun unwarn() = warning.hide()

    companion object {
        const val TAG = "Watch"

        /** Whether it is really running. Android can list a service as on after it has stopped. */
        val connected = MutableStateFlow(false)
        private const val SETTLE = 400L
        private const val GLANCE = 1_000L

        fun isOn(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val self = ComponentName(context, WatchService::class.java)
            return on.split(':').any { ComponentName.unflattenFromString(it) == self }
        }
    }
}
