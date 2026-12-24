package dev.kwabena.focus.watch

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo

/** What the top of a browser shows. */
sealed interface Bar {
    /** Scrolled out of sight, or being typed in. The page is still the one it was. */
    data object Unknown : Bar
    /** [host] is null on a new tab, or while it shows a search. */
    data class At(val host: String?) : Bar
}

/** Finds the address bar of a browser, and reads nothing else in it. */
class Browsers(private val context: Context) {
    private val known = mutableMapOf<String, Boolean>()

    /** Whether [app] opens any website, and not only its own. */
    fun has(app: String): Boolean = known.getOrPut(app) {
        val any = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app)
        context.packageManager.queryIntentActivities(any, PackageManager.MATCH_ALL).isNotEmpty()
    }

    fun read(root: AccessibilityNodeInfo): Bar {
        val queue = ArrayDeque(listOf(root))
        var looked = 0
        while (queue.isNotEmpty() && looked++ < MOST) {
            val node = queue.removeFirst()
            val name = node.viewIdResourceName?.substringAfterLast('/')
            if (name in NEW_TAB) return Bar.At(null)
            if (name in BARS && node.isVisibleToUser) {
                return if (node.isFocused) Bar.Unknown else Bar.At(if (node.isShowingHintText) null else hostIn(node.text?.toString().orEmpty()))
            }
            // The page itself can be endless, and is none of our business.
            if (node.className?.contains("WebView") == true) continue
            for (index in 0 until node.childCount) node.getChild(index)?.let(queue::add)
        }
        return Bar.Unknown
    }

    private companion object {
        const val MOST = 300

        /** Browsers do not promise to keep these names, so a browser update can break this. */
        val BARS = setOf(
            "url_bar", "url_bar_title", "location_bar_edit_text", "mozac_browser_toolbar_url_view",
            "omnibarTextInput", "url_field", "address_bar_edit_text", "origin_bar",
        )
        val NEW_TAB = setOf("search_box_text")
    }
}
