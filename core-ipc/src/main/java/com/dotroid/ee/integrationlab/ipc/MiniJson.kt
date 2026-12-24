package com.dotroid.ee.integrationlab.ipc

/**
 * Strict, minimal JSON reader (objects, arrays, strings, numbers, booleans, null) so report parsing
 * does not depend on android org.json and runs in JVM unit tests. Throws [IllegalArgumentException]
 * on malformed input.
 */
internal object MiniJson {
    fun parse(text: String): Any? {
        val reader = Reader(text)
        val value = reader.value()
        reader.skipWhitespace()
        require(reader.atEnd()) { "trailing characters at ${reader.pos}" }
        return value
    }

    private class Reader(private val s: String) {
        var pos = 0
        private var depth = 0

        fun atEnd() = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun value(): Any? {
            skipWhitespace()
            require(pos < s.length) { "unexpected end" }
            return when (val c = s[pos]) {
                '{' -> obj()
                '[' -> array()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else throw IllegalArgumentException("unexpected '$c' at $pos")
            }
        }

        private fun obj(): Map<String, Any?> {
            enter()
            pos++
            val out = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') { pos++; depth--; return out }
            while (true) {
                skipWhitespace()
                require(peek() == '"') { "object key expected at $pos" }
                val key = string()
                skipWhitespace()
                expect(':')
                out[key] = value()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; depth--; return out }
                    else -> throw IllegalArgumentException("',' or '}' expected at $pos")
                }
            }
        }

        private fun array(): List<Any?> {
            enter()
            pos++
            val out = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') { pos++; depth--; return out }
            while (true) {
                out += value()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; depth--; return out }
                    else -> throw IllegalArgumentException("',' or ']' expected at $pos")
                }
            }
        }

        private fun string(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                require(pos < s.length) { "unterminated string" }
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        require(pos < s.length) { "unterminated escape" }
                        when (val e = s[pos++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= s.length) { "short unicode escape" }
                                sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("bad escape '\\$e'")
                        }
                    }
                    c < ' ' -> throw IllegalArgumentException("control character in string")
                    else -> sb.append(c)
                }
            }
        }

        private fun number(): Any {
            val start = pos
            if (peek() == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] in ".eE+-")) pos++
            val raw = s.substring(start, pos)
            return raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: throw IllegalArgumentException("bad number '$raw'")
        }

        private fun literal(word: String, result: Any?): Any? {
            require(s.startsWith(word, pos)) { "bad literal at $pos" }
            pos += word.length
            return result
        }

        private fun enter() {
            depth++
            require(depth <= MAX_DEPTH) { "nesting too deep" }
        }

        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        private fun expect(c: Char) {
            require(peek() == c) { "'$c' expected at $pos" }
            pos++
        }
    }

    private const val MAX_DEPTH = 32
}
