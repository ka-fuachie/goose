package dev.kwabena.focus.ui

private val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
private val PART = Regex("([a-zA-Z-]+)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)")

/** Where the icons of a web page are, best first. [address] is where the page came from. */
fun iconsIn(page: String, address: String): List<String> {
    return LINK.findAll(page).mapNotNull { link ->
        val parts = PART.findAll(link.value).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim('"', '\'') }
        val rel = parts["rel"]?.lowercase()?.split(' ').orEmpty()
        val href = parts["href"]?.replace("&amp;", "&")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val touch = rel.any { it.startsWith("apple-touch-icon") }
        // Neither Android nor a Mac draws these by itself.
        if ((!touch && "icon" !in rel) || parts["type"]?.contains("svg") == true || href.substringBefore('?').endsWith(".svg", ignoreCase = true)) return@mapNotNull null
        val size = parts["sizes"]?.lowercase()?.split(' ')?.mapNotNull { it.substringBefore('x').toIntOrNull() }?.maxOrNull() ?: if (touch) 180 else 16
        val whole = resolve(address, href.trim()) ?: return@mapNotNull null
        // Large enough to be sharp, and no larger than it has to be.
        whole.takeIf { it.startsWith("https://") }?.let { it to if (size >= 96) 10_000 - size else size }
    }.sortedByDescending { it.second }.map { it.first }.distinct().toList()
}

/** Where [link] on the page at [address] leads. */
private fun resolve(address: String, link: String): String? = when {
    link.any { it <= ' ' } -> null
    Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(link) -> link
    link.startsWith("//") -> address.substringBefore("//") + link
    else -> {
        val page = address.substringBefore('?').substringBefore('#')
        val start = page.indexOf('/', page.indexOf("//") + 2).let { if (it < 0) page.length else it }
        if (link.startsWith("/")) page.take(start) + link else page.take(start) + page.drop(start).substringBeforeLast('/', "") + "/" + link.removePrefix("./")
    }
}
