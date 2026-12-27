package dev.kwabena.focus.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.provider.AlarmClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.kwabena.focus.core
import dev.kwabena.focus.share.Elsewhere
import dev.kwabena.focus.share.Shelf
import dev.kwabena.focus.share.twins
import dev.kwabena.focus.watch.SITE

/** Names and icons of installed apps. */
interface Apps {
    fun name(app: String): String
    fun icon(app: String): ImageBitmap?
    /** Every app that can be opened and closed, by name. */
    fun all(): List<String>
    /** Phone, clock and settings, which can never be closed. */
    fun fixed(): List<String>
    /** Phone, messages and clock. */
    fun essentials(): List<String>
    /** Apps that are only on other devices, by name. */
    fun elsewhere(): List<String> = emptyList()
    /** The app here that [app] of another device is the same as, or [app]. */
    fun alike(app: String): String = app
    /** Changes when an icon has arrived that was not there before. */
    val version: Int get() = 0
}

/** [app] here, and the same one on other devices. */
fun Apps.same(app: String): Set<String> = elsewhere().filter { alike(it) == app }.toSet() + app

/** Settings has to stay open too, because that is where this app is turned off. */
fun Context.fixed(): List<String> = listOfNotNull(dialer(), "com.android.settings") + clocks()

fun Context.essentials(): List<String> = (listOfNotNull(dialer(), Telephony.Sms.getDefaultSmsPackage(this)) + clocks()).distinct()

private fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

/** Whether [app] is in the app drawer. Android's own way to open an app also finds some that are not, like Samsung's Digital Wellbeing. */
fun Context.hasIcon(app: String): Boolean = packageManager.queryIntentActivities(launcher().setPackage(app), 0).isNotEmpty()

private fun Context.dialer() = getSystemService(TelecomManager::class.java)?.defaultDialerPackage

private fun Context.clocks() = packageManager.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0).map { it.activityInfo.packageName }.distinct()

val LocalApps = staticCompositionLocalOf<Apps> { error("No apps") }

class InstalledApps(private val context: Context) : Apps {
    private val packages = context.packageManager
    private val names = LruCache<String, String>(500)
    private val icons = LruCache<String, ImageBitmap>(300)

    override fun name(app: String): String = names[app] ?: (
        app.takeIf { it.startsWith(SITE) }?.removePrefix(SITE) ?: "Everything".takeIf { app == EVERYTHING } ?: find { packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString() }
        )?.also { names.put(app, it) } ?: others[app]?.name ?: app.substringAfterLast('.')

    /** What is known about apps on other devices. */
    private val others: Map<String, Elsewhere>
        get() {
            val list = context.core.data.elsewhere
            if (list !== seen) {
                known = list.associateBy { it.app }
                twins = if (list.isEmpty()) emptyMap() else twins((all() + fixed()).associateWith(::name), list)
                seen = list
            }
            return known
        }
    private var seen = emptyList<Elsewhere>()
    private var known = emptyMap<String, Elsewhere>()
    private var twins = emptyMap<String, String>()

    override fun elsewhere(): List<String> = others.values.filter { !here(it.app) }.sortedBy { it.name.lowercase() }.map { it.app }
    override fun alike(app: String): String = if (others.isEmpty()) app else twins[app] ?: app
    private fun here(app: String) = context.hasIcon(app)

    override val version get() = SiteIcons.version.intValue

    override fun icon(app: String): ImageBitmap? = icons[app]
        ?: (if (app.startsWith(SITE)) SiteIcons.icon(context, app.removePrefix(SITE))?.asImageBitmap() else find { packages.getApplicationIcon(app).toBitmap(SIZE, SIZE).asImageBitmap() } ?: far(app))?.also { icons.put(app, it) }

    private fun far(app: String): ImageBitmap? = others[app]?.icon?.let { Shelf.file(context, it) }?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()

    override fun all(): List<String> {
        val fixed = fixed()
        return packages.queryIntentActivities(launcher(), 0).map { it.activityInfo.packageName }.distinct()
            .filter { it != context.packageName && it !in fixed }
            .sortedBy { name(it).lowercase() }
    }

    override fun fixed(): List<String> = context.fixed()
    override fun essentials(): List<String> = context.essentials()

    private fun <T> find(read: () -> T): T? = try {
        read()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val SIZE = 192
    }
}
