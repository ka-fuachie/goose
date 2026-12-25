package dev.kwabena.focus.share

/** What a link to join says. [secret] is the server's key or a code from another device, and [how] says which. */
data class Invite(val server: String, val how: String, val secret: String) {
    val host get() = server.substringAfter("://")

    companion object {
        /** Reads https://server/join#key=..., or goose://join?server=...&key=..., or null when it is neither. */
        fun from(link: String, secure: Boolean = true): Invite? {
            val text = link.trim()
            val given = pairs(text.substringAfter(if (text.startsWith("goose://join?")) '?' else '#', ""))
            val server = when {
                text.startsWith("goose://join?") -> given["server"].orEmpty()
                "/join#" in text -> text.substringBefore("/join#")
                else -> return null
            }
            val how = listOf("key", "code").firstOrNull { !given[it].isNullOrEmpty() } ?: return null
            if (!SERVER.matches(server) || (secure && !server.startsWith("https://"))) return null
            return Invite(server, how, given.getValue(how))
        }

        /** What somebody typed: a [code] and where the [server] is. Null when that cannot be right. */
        fun typed(code: String, server: String, secure: Boolean = true): Invite? {
            val letters = code.filter { it.isLetterOrDigit() }.uppercase()
            val at = server.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }
            return if (letters.length != CODE) null else from("$at/join#code=$letters", secure)
        }

        /** A code as people read it, like K7M4 QX2P. */
        fun spaced(code: String): String = code.chunked(4).joinToString(" ")

        /** What to send to another device of the same person. */
        fun link(server: String, code: String): String = "$server/join#code=$code"

        private const val CODE = 8
        private val SERVER = Regex("https?://[A-Za-z0-9.-]+(:[0-9]+)?")

        private fun pairs(text: String): Map<String, String> =
            text.split('&').filter { '=' in it }.associate { it.substringBefore('=') to decoded(it.substringAfter('=')) }
    }
}

private fun decoded(text: String): String {
    val bytes = mutableListOf<Byte>()
    var at = 0
    while (at < text.length) {
        val code = if (text[at] == '%') text.substring(at + 1, minOf(at + 3, text.length)).toIntOrNull(16) else null
        if (code != null) bytes += code.toByte() else bytes += (if (text[at] == '+') ' ' else text[at]).toString().encodeToByteArray().toList()
        at += if (code != null) 3 else 1
    }
    return bytes.toByteArray().decodeToString()
}
