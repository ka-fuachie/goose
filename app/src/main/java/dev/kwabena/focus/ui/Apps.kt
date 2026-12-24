package dev.kwabena.focus.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
    /** Phone and messages, which are never closed. */
    fun essentials(): List<String>
}

val LocalApps = staticCompositionLocalOf<Apps> { error("No apps") }

class InstalledApps(private val context: Context) : Apps {
    private val packages = context.packageManager
    private val names = LruCache<String, String>(500)
    private val icons = LruCache<String, ImageBitmap>(300)

    override fun name(app: String): String = names[app] ?: (
        app.takeIf { it.startsWith(SITE) }?.removePrefix(SITE) ?: find { packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString() } ?: app.substringAfterLast('.')
        ).also { names.put(app, it) }

    override fun icon(app: String): ImageBitmap? = icons[app]
        ?: find { packages.getApplicationIcon(app).toBitmap(SIZE, SIZE).asImageBitmap() }?.also { icons.put(app, it) }

    override fun all(): List<String> {
        val open = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packages.queryIntentActivities(open, 0).map { it.activityInfo.packageName }.distinct()
            .filter { it != context.packageName && it != "com.android.settings" && it !in essentials() }
            .sortedBy { name(it).lowercase() }
    }

    override fun essentials(): List<String> = listOfNotNull(
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
        Telephony.Sms.getDefaultSmsPackage(context),
    ).distinct()

    private fun <T> find(read: () -> T): T? = try {
        read()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val SIZE = 192
    }
}
