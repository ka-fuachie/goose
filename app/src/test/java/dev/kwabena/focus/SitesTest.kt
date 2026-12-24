package dev.kwabena.focus

import dev.kwabena.focus.watch.hostIn
import dev.kwabena.focus.watch.siteIn
import dev.kwabena.focus.watch.typedSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val INSTAGRAM = "com.instagram.android"
private const val YOUTUBE = "com.google.android.youtube"

class SitesTest {
    @Test fun `finds the host however the bar shows it`() {
        for (text in listOf("instagram.com", "www.instagram.com/reels", "https://www.instagram.com/p/1?x=y#z", "Instagram.com:443", "\u200einstagram.com\u200e")) {
            assertEquals("instagram.com", hostIn(text))
        }
        assertEquals("m.youtube.com", hostIn("m.youtube.com/watch?v=1"))
    }

    @Test fun `a search is not an address`() {
        for (text in listOf("", "cats", "instagram.com login", "how to use x.com", "127.0.0.1:46673/abc", "localhost:3000", "chrome://flags")) assertNull(text, hostIn(text))
    }

    @Test fun `a site counts as its app`() {
        assertEquals(INSTAGRAM, siteIn("instagram.com", setOf(INSTAGRAM)))
        assertEquals("com.twitter.android", siteIn("x.com", setOf("com.twitter.android")))
        assertEquals("com.facebook.lite", siteIn("m.facebook.com", setOf("com.facebook.lite")))
        assertNull(siteIn("instagram.com", setOf(YOUTUBE)))
    }

    @Test fun `names that only look alike do not count`() {
        assertNull(siteIn("netflix.com", setOf("com.twitter.android")))
        assertNull(siteIn("notinstagram.com", setOf(INSTAGRAM)))
        assertNull(siteIn("instagram.com.example.org", setOf(INSTAGRAM)))
        assertNull(siteIn("music.youtube.com", setOf(YOUTUBE)))
    }

    @Test fun `a site can be chosen by itself`() {
        assertEquals("site:example.com", siteIn("news.example.com", setOf("site:example.com")))
        assertEquals("site:news.example.com", siteIn("news.example.com", setOf("site:example.com", "site:news.example.com")))
    }

    @Test fun `typing a site picks its app when that is installed`() {
        assertEquals(INSTAGRAM, typedSite("instagram.com", listOf(INSTAGRAM)))
        assertEquals("site:instagram.com", typedSite("instagram.com", emptyList()))
        assertEquals("site:news.ycombinator.com", typedSite("https://news.ycombinator.com/newest", emptyList()))
        assertNull(typedSite("insta", emptyList()))
    }
}
