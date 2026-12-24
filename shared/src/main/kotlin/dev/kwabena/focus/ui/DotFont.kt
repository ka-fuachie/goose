package dev.kwabena.focus.ui

/**
 * The digits of the Doto font on their grid of 5 by 7, with every dot there and some of them lit.
 * Its colon is only what is lit, and hangs a row lower.
 *
 * Doto is under the SIL Open Font License, see licenses/Doto-OFL.txt.
 */
object DotFont {
    const val ROWS = 7

    /** How much of its place a dot fills. The rest is the space between them. */
    const val FILL = 0.86f

    private val shapes = mapOf(
        '0' to "00100 01010 10001 10001 10001 01010 00100",
        '1' to "00100 01100 10100 00100 00100 00100 11111",
        '2' to "01110 10001 00001 00110 01000 10000 11111",
        '3' to "11111 00001 00010 00110 00001 10001 01110",
        '4' to "00010 00110 01010 10010 11111 00010 00010",
        '5' to "11111 10000 10110 11001 00001 10001 01110",
        '6' to "00110 01000 10000 10110 11001 10001 01110",
        '7' to "11111 00001 00010 00010 00100 01000 01000",
        '8' to "01110 10001 10001 01110 10001 10001 01110",
        '9' to "01110 10001 10011 01101 00001 00010 01100",
        ':' to "000 010 111 010 000 010 111 010",
    )

    data class Dot(val column: Int, val row: Int, val lit: Boolean)

    /** Every dot there is for [text], with an empty column between letters. */
    fun dots(text: String): List<Dot> {
        var left = 0
        return text.filter { it in shapes }.flatMap { letter ->
            val rows = shapes.getValue(letter).split(' ')
            val start = left
            left += rows[0].length + 1
            rows.flatMapIndexed { row, line -> line.mapIndexed { column, dot -> Dot(start + column, row, dot == '1') } }
                .filter { it.lit || letter != ':' }
        }
    }

    /** How many columns [text] takes. */
    fun width(text: String): Int = text.mapNotNull(shapes::get).sumOf { it.substringBefore(' ').length + 1 } - 1

    /** The same shapes for a web page. */
    fun json(): String = shapes.entries.joinToString(",", "{", "}") { (letter, shape) -> "\"$letter\":\"$shape\"" }
}
