package dev.kwabena.focus.share

/** Marks an app on a Mac. What follows is its bundle id. */
const val MAC = "mac:"

/** Mac apps that are the same thing as an Android app, where their names do not say so or could be anything. */
private val TWINS = mapOf(
    "com.google.Chrome" to "com.android.chrome",
    "com.hnc.Discord" to "com.discord",
    "com.microsoft.edgemac" to "com.microsoft.emmx",
    "com.microsoft.teams2" to "com.microsoft.teams",
    "com.spotify.client" to "com.spotify.music",
    "com.tinyspeck.slackmacgap" to "com.Slack",
    "net.whatsapp.WhatsApp" to "com.whatsapp",
    "notion.id" to "notion.id",
    "org.mozilla.firefox" to "org.mozilla.firefox",
    "ru.keepcoder.Telegram" to "org.telegram.messenger",
    "org.telegram.desktop" to "org.telegram.messenger",
    "us.zoom.xos" to "us.zoom.videomeetings",
)

/** Which app of [here], by id and name, each app of [there] is the same as. The well known ones first, and otherwise by name. */
fun twins(here: Map<String, String>, there: List<Elsewhere>): Map<String, String> {
    val names = here.entries.groupBy({ it.value.trim().lowercase() }, { it.key })
    return there.mapNotNull { other ->
        val twin = other.app.takeIf { it in here } ?: TWINS[other.app.removePrefix(MAC)]?.takeIf { it in here } ?: names[other.name.trim().lowercase()]?.singleOrNull()
        twin?.let { other.app to it }
    }.toMap()
}
