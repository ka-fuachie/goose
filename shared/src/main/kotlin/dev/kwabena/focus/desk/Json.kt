package dev.kwabena.focus.desk

typealias Body = Map<String, Any?>

/**
 * As much JSON as devices send each other: objects, lists, text, whole numbers, true, false and null. Numbers with a
 * fraction are read as such, though nobody sends them. Throws [IllegalArgumentException] for anything else.
 */
object Json {
    fun read(text: String): Any? = Reader(text).run { value().also { end() } }

    @Suppress("UNCHECKED_CAST")
    fun body(text: String): Body = read(text) as? Body ?: throw IllegalArgumentException("not an object")

    fun write(value: Any?): String = StringBuilder().also { write(value, it) }.toString()

    private fun write(value: Any?, out: StringBuilder) {
        when (value) {
            null, is Boolean, is Long, is Int -> out.append(value.toString())
            is Double -> if (value.isFinite()) out.append(value.toString()) else out.append("null")
            is Map<*, *> -> {
                out.append('{')
                value.entries.forEachIndexed { index, (key, inner) ->
                    if (index > 0) out.append(',')
                    text(key.toString(), out)
                    out.append(':')
                    write(inner, out)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                value.forEachIndexed { index, inner ->
                    if (index > 0) out.append(',')
                    write(inner, out)
                }
                out.append(']')
            }
            else -> text(value.toString(), out)
        }
    }

    private fun text(value: String, out: StringBuilder) {
        out.append('"')
        for (letter in value) when {
            letter == '"' || letter == '\\' -> out.append('\\').append(letter)
            letter == '\n' -> out.append("\\n")
            letter < ' ' || letter == '\u2028' || letter == '\u2029' -> out.append("\\u").append(letter.code.toString(16).padStart(4, '0'))
            else -> out.append(letter)
        }
        out.append('"')
    }

    private class Reader(private val text: String) {
        private var at = 0
        private var depth = 0

        private fun no(): Nothing = throw IllegalArgumentException("not JSON at $at")
        private fun space() { while (at < text.length && text[at] in " \t\r\n") at++ }
        fun end() { space(); if (at < text.length) no() }
        private fun next(letter: Char) { space(); if (text.getOrNull(at) != letter) no(); at++ }
        private fun peek(): Char { space(); return text.getOrNull(at) ?: no() }
        private fun word(word: String, value: Any?): Any? { if (!text.startsWith(word, at)) no(); at += word.length; return value }

        fun value(): Any? {
            if (++depth > 100) no()
            return when (peek()) {
                '{' -> several('}') { string().also { next(':') } to value() }.toMap()
                '[' -> several(']') { value() }
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> number()
            }.also { depth-- }
        }

        private fun <T> several(close: Char, one: () -> T): List<T> {
            at++
            val all = mutableListOf<T>()
            if (peek() == close) { at++; return all }
            while (true) {
                all += one()
                when (peek()) { ',' -> at++; close -> { at++; return all }; else -> no() }
            }
        }

        private fun number(): Any {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] in "+-.eE")) at++
            val found = text.substring(start, at)
            return found.toLongOrNull() ?: found.toDoubleOrNull() ?: no()
        }

        private fun string(): String {
            next('"')
            val out = StringBuilder()
            while (true) {
                val letter = text.getOrNull(at++) ?: no()
                when (letter) {
                    '"' -> return out.toString()
                    '\\' -> when (val code = text.getOrNull(at++) ?: no()) {
                        'n' -> out.append('\n'); 't' -> out.append('\t'); 'r' -> out.append('\r'); 'b' -> out.append('\b'); 'f' -> out.append('\u000c')
                        'u' -> { out.append((text.drop(at).take(4).takeIf { it.length == 4 }?.toIntOrNull(16) ?: no()).toChar()); at += 4 }
                        '"', '\\', '/' -> out.append(code)
                        else -> no()
                    }
                    else -> out.append(letter)
                }
            }
        }
    }
}

internal fun Body.text(name: String) = this[name] as? String ?: throw IllegalArgumentException("no $name")
internal fun Body.time(name: String) = this[name] as? Long ?: throw IllegalArgumentException("no $name")
internal fun Body.timeOrNull(name: String) = this[name] as? Long
@Suppress("UNCHECKED_CAST")
internal fun Body.inner(name: String) = this[name] as? Body ?: throw IllegalArgumentException("no $name")
@Suppress("UNCHECKED_CAST")
internal fun Body.bodies(name: String) = this[name] as? List<Body> ?: throw IllegalArgumentException("no $name")
internal fun Body.texts(name: String) = (this[name] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty()
