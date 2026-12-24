package dev.kwabena.focus.ui

/** Digits on a grid of 5 by 7, the way a dot matrix display has them. A colon takes one column. */
object DotFont {
    const val ROWS = 7

    private val shapes = mapOf(
        '0' to "01110 10001 10001 10001 10001 10001 01110",
        '1' to "00100 01100 00100 00100 00100 00100 01110",
        '2' to "01110 10001 00001 00010 00100 01000 11111",
        '3' to "11111 00010 00100 00010 00001 10001 01110",
        '4' to "00010 00110 01010 10010 11111 00010 00010",
        '5' to "11111 10000 11110 00001 00001 10001 01110",
        '6' to "00110 01000 10000 11110 10001 10001 01110",
        '7' to "11111 00001 00010 00100 01000 01000 01000",
        '8' to "01110 10001 10001 01110 10001 10001 01110",
        '9' to "01110 10001 10001 01111 00001 00010 01100",
        ':' to "0 0 1 0 1 0 0",
    )

    data class Dot(val column: Int, val row: Int, val lit: Boolean)

    /** Every dot there is for [text], lit or not, with an empty column between letters. */
    fun dots(text: String): List<Dot> {
        var left = 0
        return text.mapNotNull(shapes::get).flatMap { shape ->
            val rows = shape.split(' ')
            val start = left
            left += rows[0].length + 1
            rows.flatMapIndexed { row, line -> line.mapIndexed { column, dot -> Dot(start + column, row, dot == '1') } }
        }
    }

    /** How many columns [text] takes. */
    fun width(text: String): Int = text.mapNotNull(shapes::get).sumOf { it.substringBefore(' ').length + 1 } - 1

    /** The same shapes for a web page. */
    fun json(): String = shapes.entries.joinToString(",", "{", "}") { (letter, shape) -> "\"$letter\":\"$shape\"" }
}
