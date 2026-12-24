package dev.kwabena.focus

import dev.kwabena.focus.share.Elsewhere
import dev.kwabena.focus.share.Invite
import dev.kwabena.focus.share.twins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteTest {
    private val server = "https://goose-share.someone.workers.dev"

    @Test fun `both kinds of link are read`() {
        assertEquals(Invite(server, "key", "abc"), Invite.from(" $server/join#key=abc "))
        assertEquals(Invite(server, "code", "K7QM2FXB"), Invite.from("goose://join?server=https%3A%2F%2Fgoose-share.someone.workers.dev&code=K7QM2FXB"))
        assertEquals("goose-share.someone.workers.dev", Invite.from("$server/join#key=abc")!!.host)
    }

    @Test fun `anything else is not`() {
        for (link in listOf("", "hello", server, "$server/join", "$server/join#key=", "http://a.com/join#key=abc", "https://a.com@b.com/join#key=abc", "goose://join?key=abc", "goose://join?server=file:///x&key=abc")) {
            assertNull(link, Invite.from(link))
        }
        assertEquals("http://127.0.0.1:8787", Invite.from("http://127.0.0.1:8787/join#key=abc", secure = false)!!.server)
    }

    @Test fun `apps on both are found by what they are, then by name`() {
        fun mac(id: String, name: String) = Elsewhere("mac:$id", "m", name, null)
        val here = mapOf("com.Slack" to "Slack", "com.whatsapp" to "WhatsApp", "app.chess" to "Chess", "a.notes" to "Notes", "b.notes" to "Notes")
        val there = listOf(mac("com.tinyspeck.slackmacgap", "Slack for Mac"), mac("com.apple.Chess", "chess"), mac("com.apple.Terminal", "Terminal"), mac("com.apple.Notes", "Notes"))
        // Two apps here are called Notes, so it could be either.
        assertEquals(mapOf("mac:com.tinyspeck.slackmacgap" to "com.Slack", "mac:com.apple.Chess" to "app.chess"), twins(here, there))
    }
}
