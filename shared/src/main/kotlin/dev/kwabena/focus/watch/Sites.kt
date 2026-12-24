package dev.kwabena.focus.watch

/** Marks a website in a group. Everything else in a group is an app. */
const val SITE = "site:"

/** Websites that are the same thing as an app, so closing one closes the other and their time adds up. */
private val APP_SITES = mapOf(
    "com.instagram.android" to listOf("instagram.com"),
    "com.instagram.barcelona" to listOf("threads.net", "threads.com"),
    "com.twitter.android" to listOf("x.com", "twitter.com"),
    "com.zhiliaoapp.musically" to listOf("tiktok.com"),
    "com.ss.android.ugc.trill" to listOf("tiktok.com"),
    "com.facebook.katana" to listOf("facebook.com", "fb.com"),
    "com.facebook.lite" to listOf("facebook.com", "fb.com"),
    "com.google.android.youtube" to listOf("youtube.com", "youtu.be"),
    "com.google.android.apps.youtube.music" to listOf("music.youtube.com"),
    "com.reddit.frontpage" to listOf("reddit.com", "redd.it"),
    "com.snapchat.android" to listOf("snapchat.com"),
    "com.pinterest" to listOf("pinterest.com"),
    "com.linkedin.android" to listOf("linkedin.com"),
    "com.netflix.mediaclient" to listOf("netflix.com"),
    "tv.twitch.android.app" to listOf("twitch.tv"),
    "com.discord" to listOf("discord.com"),
    "com.tumblr" to listOf("tumblr.com"),
    "com.quora.android" to listOf("quora.com"),
    "com.whatsapp" to listOf("web.whatsapp.com"),
    "org.telegram.messenger" to listOf("web.telegram.org"),
    "xyz.blueskyweb.app" to listOf("bsky.app"),
)

private val SITE_APPS: Map<String, List<String>> =
    APP_SITES.flatMap { (app, sites) -> sites.map { it to app } }.groupBy({ it.first }, { it.second })

private val HOST = Regex("([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}")

/** The host in what an address bar shows, or null when that is not an address. */
fun hostIn(text: String): String? {
    // Some browsers add invisible marks that keep the text running left to right.
    val address = text.filter { it.code in 0x21..0x7e || it == ' ' }.trim().lowercase()
    val host = address.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    return host.removePrefix("www.").takeIf(HOST::matches)
}

private fun covers(site: String, host: String) = host == site || host.endsWith(".$site")

/** The apps whose website [host] is. The closest name wins, so YouTube Music is not YouTube. */
private fun appsOf(host: String): List<String> =
    SITE_APPS.keys.filter { covers(it, host) }.maxByOrNull { it.length }?.let(SITE_APPS::getValue).orEmpty()

/** Which of [chosen] the page at [host] counts as. Null when it is none of them. */
fun siteIn(host: String, chosen: Set<String>): String? =
    chosen.filter { it.startsWith(SITE) && covers(it.removePrefix(SITE), host) }.maxByOrNull { it.length }
        ?: appsOf(host).firstOrNull { it in chosen }

/** Turns what was typed while picking into an app from [installed] or a site. Null when it is not an address. */
fun typedSite(text: String, installed: List<String>): String? {
    val host = hostIn(text) ?: return null
    return appsOf(host).firstOrNull { it in installed } ?: (SITE + host)
}

fun hasSite(app: String): Boolean = app.startsWith(SITE) || app in APP_SITES

/** The website of [app], when it is one of the well known ones. */
fun siteOf(app: String): String? = APP_SITES[app]?.first()

/** What people call the website at [host]. */
fun siteName(host: String): String = when (host) {
    "youtube.com" -> "YouTube"
    "music.youtube.com" -> "YouTube Music"
    "tiktok.com" -> "TikTok"
    "linkedin.com" -> "LinkedIn"
    "web.whatsapp.com" -> "WhatsApp"
    "web.telegram.org" -> "Telegram"
    "bsky.app" -> "Bluesky"
    else -> host.substringBefore('.').replaceFirstChar(Char::uppercase)
}

/** Like [typedSite] on a Mac, where a website goes by the name of its Android app, so that a phone knows it too. [there] are the apps on the phone. */
fun typedOnMac(text: String, there: Set<String>): String? {
    val host = hostIn(text) ?: return null
    val apps = appsOf(host)
    return apps.firstOrNull { it in there } ?: apps.firstOrNull() ?: (SITE + host)
}
