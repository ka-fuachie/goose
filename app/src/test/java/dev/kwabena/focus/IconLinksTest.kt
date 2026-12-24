package dev.kwabena.focus

import dev.kwabena.focus.ui.iconsIn
import org.junit.Assert.assertEquals
import org.junit.Test

class IconLinksTest {
    private fun icons(page: String) = iconsIn(page, "https://news.example.com/front/")

    @Test fun `finds icons however they are written`() {
        assertEquals(listOf("https://news.example.com/y18.ico"), icons("<link rel=icon href=/y18.ico>"))
        assertEquals(listOf("https://news.example.com/front/a.png?x=1&y=2"), icons("<LINK href='a.png?x=1&amp;y=2' REL='shortcut icon'>"))
        assertEquals(listOf("https://cdn.example.net/i.png"), icons("<link rel=\"icon\" href=\"//cdn.example.net/i.png\" />"))
    }

    @Test fun `takes a sharp one that is not huge`() {
        val page = "<link rel=icon sizes=16x16 href=/16.png><link rel=icon sizes=512x512 href=/512.png>" +
            "<link rel=icon sizes=\"32x32 48x48\" href=/48.png><link rel=apple-touch-icon href=/touch.png>"
        assertEquals(listOf("/touch.png", "/512.png", "/48.png", "/16.png").map { "https://news.example.com$it" }, icons(page))
    }

    @Test fun `leaves out what cannot be used`() {
        val page = "<link rel=icon type=image/svg+xml href=/a><link rel=icon href=/b.svg?v=2><link rel=stylesheet href=/c.css>" +
            "<link rel=icon href=''><link rel=icon href=http://example.com/d.png><link rel=icon href='data:image/png;base64,AA'><link rel=icon href='a b.png'>"
        assertEquals(emptyList<String>(), icons(page))
    }
}
