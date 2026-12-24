package dev.kwabena.focus.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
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
    /** Changes when an icon has arrived that was not there before. */
    val version: Int get() = 0
}

/** Stands for every app there is. */
const val EVERYTHING = "*"

/** Settings has to stay open too, because that is where this app is turned off. */
fun Context.fixed(): List<String> = listOfNotNull(dialer(), "com.android.settings") + clocks()

fun Context.essentials(): List<String> = (listOfNotNull(dialer(), Telephony.Sms.getDefaultSmsPackage(this)) + clocks()).distinct()

private fun Context.dialer() = getSystemService(TelecomManager::class.java)?.defaultDialerPackage

private fun Context.clocks() = packageManager.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0).map { it.activityInfo.packageName }.distinct()

val LocalApps = staticCompositionLocalOf<Apps> { error("No apps") }

class InstalledApps(private val context: Context) : Apps {
    private val packages = context.packageManager
    private val names = LruCache<String, String>(500)
    private val icons = LruCache<String, ImageBitmap>(300)

    override fun name(app: String): String = names[app] ?: (
        app.takeIf { it.startsWith(SITE) }?.removePrefix(SITE) ?: "Everything".takeIf { app == EVERYTHING } ?: find { packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString() } ?: app.substringAfterLast('.')
        ).also { names.put(app, it) }

    override val version get() = SiteIcons.version.intValue

    override fun icon(app: String): ImageBitmap? = icons[app]
        ?: (if (app.startsWith(SITE)) SiteIcons.icon(context, app.removePrefix(SITE))?.asImageBitmap() else find { packages.getApplicationIcon(app).toBitmap(SIZE, SIZE).asImageBitmap() })?.also { icons.put(app, it) }

    override fun all(): List<String> {
        val fixed = fixed()
        val open = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packages.queryIntentActivities(open, 0).map { it.activityInfo.packageName }.distinct()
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
