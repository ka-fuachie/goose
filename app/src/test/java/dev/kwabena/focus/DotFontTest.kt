package dev.kwabena.focus

import dev.kwabena.focus.ui.DotFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotFontTest {
    @Test fun `every digit has all of its dots`() {
        for (digit in '0'..'9') assertEquals("$digit", 35, DotFont.dots("$digit").size)
        assertEquals(27, DotFont.width("03:48"))
        assertEquals(26, DotFont.dots("03:48").maxOf { it.column })
    }

    @Test fun `the colon has nothing faint behind it`() {
        assertEquals(10, DotFont.dots(":").size)
        assertTrue(DotFont.dots(":").all { it.lit })
    }
}
