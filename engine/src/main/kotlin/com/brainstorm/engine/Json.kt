package com.brainstorm.engine

/** A very small JSON reader and writer, so saving works the same on a TV and in tests. */
object Json {
    fun write(value: Any?): String = StringBuilder().also { write(value, it) }.toString()

    private fun write(v: Any?, out: StringBuilder) {
        when (v) {
            null -> out.append("null")
            is Boolean, is Int, is Long -> out.append(v.toString())
            is Double -> out.append(if (v.isFinite()) v.toString() else "0")
            is String -> string(v, out)
            is Map<*, *> -> {
                out.append('{')
                v.entries.forEachIndexed { i, e ->
                    if (i > 0) out.append(',')
                    string(e.key.toString(), out)
                    out.append(':')
                    write(e.value, out)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                v.forEachIndexed { i, e ->
                    if (i > 0) out.append(',')
                    write(e, out)
                }
                out.append(']')
            }
            else -> string(v.toString(), out)
        }
    }

    private fun string(s: String, out: StringBuilder) {
        out.append('"')
        for (c in s) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (c < ' ') out.append("\\u%04x".format(c.code)) else out.append(c)
            }
        }
        out.append('"')
    }

    /** Returns maps, lists, strings, Long, Double, Boolean or null. Throws on bad input. */
    fun read(text: String): Any? {
        val p = Parser(text)
        val v = p.value()
        p.space()
        require(p.i == text.length) { "Unexpected text after JSON" }
        return v
    }

    private class Parser(val s: String) {
        var i = 0

        fun space() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        private fun expect(c: Char) {
            space()
            require(i < s.length && s[i] == c) { "Expected '$c' at $i" }
            i++
        }

        private fun peek(c: Char): Boolean {
            space()
            if (i < s.length && s[i] == c) {
                i++
                return true
            }
            return false
        }

        fun value(): Any? {
            space()
            require(i < s.length) { "Unexpected end of JSON" }
            return when (s[i]) {
                '{' -> {
                    i++
                    val map = LinkedHashMap<String, Any?>()
                    if (!peek('}')) {
                        do {
                            space()
                            val key = string()
                            expect(':')
                            map[key] = value()
                        } while (peek(','))
                        expect('}')
                    }
                    map
                }
                '[' -> {
                    i++
                    val list = ArrayList<Any?>()
                    if (!peek(']')) {
                        do list.add(value()) while (peek(','))
                        expect(']')
                    }
                    list
                }
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        private fun literal(word: String, v: Any?): Any? {
            require(s.startsWith(word, i)) { "Bad value at $i" }
            i += word.length
            return v
        }

        private fun number(): Any {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val n = s.substring(start, i)
            return n.toLongOrNull() ?: n.toDouble()
        }

        private fun string(): String {
            require(i < s.length && s[i] == '"') { "Expected a string at $i" }
            i++
            val out = StringBuilder()
            while (true) {
                require(i < s.length) { "Unclosed string" }
                val c = s[i++]
                if (c == '"') return out.toString()
                if (c != '\\') {
                    out.append(c)
                    continue
                }
                when (val e = s[i++]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000c')
                    'u' -> {
                        out.append(s.substring(i, i + 4).toInt(16).toChar())
                        i += 4
                    }
                    else -> out.append(e)
                }
            }
        }
    }
}
