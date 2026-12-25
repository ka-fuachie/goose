package dev.kwabena.focus.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewsTest {
    private val file = """{"phone":[{"version":"0.5.0","news":[{"fix":false,"text":"Say when there is an update"}]}],
        "mac":[{"version":"0.5.10","news":[{"fix":true,"text":"Close it again"}]},{"version":"0.5.9","news":[{"fix":true,"text":"Stay in place"},{"fix":false,"text":"A goose"}]},{"version":"0.5.0","news":[]}]}"""

    @Test fun `each device only hears of its own`() {
        assertNull(News.newer(file, "phone", "0.5.0"))
        assertEquals(Newer("0.5.0", listOf("Say when there is an update"), "One new thing"), News.newer(file, "phone", "0.4.0"))
    }

    @Test fun `what was skipped is in there too, and ten is more than nine`() {
        assertEquals(Newer("0.5.10", listOf("Close it again"), "One fix"), News.newer(file, "mac", "0.5.9"))
        assertEquals(Newer("0.5.10", listOf("A goose", "Close it again", "Stay in place"), "One new thing and two fixes"), News.newer(file, "mac", "0.5.0"))
        assertNull(News.newer(file, "mac", "0.6.0"))
    }

    @Test fun `only for releases, and nothing goes wrong with something else`() {
        for (mine in listOf("dev.300", "0.0.0", "")) assertNull(News.newer(file, "mac", mine))
        assertEquals("0.5.10", News.newer(file, "mac", "0.5.0-debug")?.version)
        for (text in listOf("", "Not Found", "[]", "{}", """{"mac":[{"version":7},{"news":1}]}""")) assertNull(News.newer(text, "mac", "0.4.0"))
        assertEquals("Small changes", News.newer("""{"mac":[{"version":"1.0.0"}]}""", "mac", "0.4.0")?.line)
    }

    @Test fun `what a version misses that is too old`() {
        assertEquals("Your limits still work here, but nothing has come from your Mac since 10:12.", Server.missing(listOf("mac"), "10:12"))
        assertEquals("Your limits still work here, but nothing has come from your phones and your Mac since 10:12.", Server.missing(listOf("mac", "phone", "phone"), "10:12"))
        assertEquals("No phone time since 10:12", Server.missingShort(listOf("phone"), "10:12"))
    }

    @Test fun `a code can be typed in any way`() {
        val right = Invite("https://goose.example", "code", "K7M4QX2P")
        assertEquals(right, Invite.typed(" k7m4 qx2p", "goose.example/ "))
        assertEquals(right, Invite.typed("K7M4-QX2P", "https://goose.example"))
        assertEquals(right, Invite.from(Invite.link("https://goose.example", "K7M4QX2P")))
        assertNull(Invite.typed("K7M4", "goose.example"))
        assertNull(Invite.typed("K7M4QX2P", ""))
        assertNull(Invite.typed("K7M4QX2P", "http://goose.example"))
    }
}
