package dev.kwabena.focus

import dev.kwabena.focus.ui.DotFont
import org.junit.Assert.assertEquals
import org.junit.Test

class DotFontTest {
    @Test fun `every digit has all of its dots`() {
        for (digit in '0'..'9') assertEquals("$digit", 35, DotFont.dots("$digit").size)
        assertEquals(7, DotFont.dots(":").size)
        assertEquals(25, DotFont.width("03:48"))
        assertEquals(24, DotFont.dots("03:48").maxOf { it.column })
    }
}
