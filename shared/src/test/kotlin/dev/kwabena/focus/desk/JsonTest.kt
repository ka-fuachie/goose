package dev.kwabena.focus.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonTest {
    @Test fun `what is written is read back`() {
        val value = mapOf("a" to listOf(1L, -2L, 1_798_117_649_666L, true, false, null), "b\"\\" to "line\nbreak \u0001 \u2028 ü 🪿", "c" to mapOf<String, Any?>(), "d" to emptyList<Any>())
        assertEquals(value, Json.read(Json.write(value)))
    }

    @Test fun `it reads what others write`() {
        assertEquals(mapOf("a" to listOf(1L, 2.5, 1e3), "é" to "é\t/🪿"), Json.read(" { \"a\" : [ 1 , 2.5, 1e3 ] , \"\\u00e9\" : \"\\u00e9\\t\\/\\ud83e\\udebf\" } "))
    }

    @Test fun `anything else is not JSON`() {
        for (text in listOf("", "{", "[1,]", "{\"a\"}", "{\"a\":1,}", "tru", "\"a", "1 2", "nul", "-", "\"\\u12\"", "\"\\x\"", "[".repeat(1_000))) {
            assertThrows(text, IllegalArgumentException::class.java) { Json.read(text) }
        }
    }
}
