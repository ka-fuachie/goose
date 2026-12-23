package dev.kwabena.focus.watch

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import dev.kwabena.focus.BlockActivity
import dev.kwabena.focus.BuildConfig
import dev.kwabena.focus.core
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
    private val look = Runnable { look() }
    private val tick = Runnable { watcher?.tick() }
    private var watcher: Watcher? = null
    private var scope: CoroutineScope? = null
    private var hidden = emptySet<String>()
    private val asker by lazy { packageManager.permissionControllerPackageName }
    private var last = emptyList<Seen>()
    private val warning by lazy { Warning(this) }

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
        fillGap(core, hidden)
        watcher = Watcher(core, this)
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        // Starting focus, using a pass or changing a limit can close or open what is on screen.
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).apply {
            launch {
                core.store.data.map { Triple(it.configs, it.history.sessions, it.history.passes) }.distinctUntilChanged().drop(1).collect { lookSoon() }
            }
        }
        connected.value = true
        lookSoon()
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
    }

    /** Events come in bursts while a screen opens, so look now and once more when it has settled. */
    private fun lookSoon() {
        handler.removeCallbacks(look)
        look()
        handler.postDelayed(look, SETTLE)
    }

    private fun look() {
        var asking = false
        var apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull { window ->
            val app = window.root?.packageName?.toString()
            if (app == asker) asking = true
            if (app == null || app == asker || app in hidden) null else Seen(app, window.isInPictureInPictureMode)
        }.distinct()
        // Android leaves out an app that is behind a permission question, but it is still the one in use.
        if (asking) apps = (apps + last).distinct()
        last = apps
        if (BuildConfig.DEBUG) Log.d(TAG, "seen $apps")
        watcher?.see(apps)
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

    override fun home() {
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

        fun isOn(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val self = ComponentName(context, WatchService::class.java)
            return on.split(':').any { ComponentName.unflattenFromString(it) == self }
        }
    }
}
