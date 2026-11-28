package com.example.data.backup

/**
 * Lightweight, strict RFC 8259 JSON parser and serializer in pure Kotlin.
 * Works identically across Android runtime and JVM unit tests without android.jar org.json stubs.
 */
internal sealed interface JsonValue {
    data class Obj(val entries: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val raw: String) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

internal object JsonCodec {

    fun parseObject(input: String): JsonValue.Obj {
        val parser = Parser(input)
        val root = parser.parseRoot()
        return root as? JsonValue.Obj
            ?: throw IllegalArgumentException("Backup root must be a JSON object.")
    }

    fun serialize(value: JsonValue, indentSpaces: Int = 2): String {
        val sb = StringBuilder(1024)
        writeValue(sb, value, depth = 0, indentSpaces = indentSpaces)
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: JsonValue, depth: Int, indentSpaces: Int) {
        when (value) {
            is JsonValue.Null -> sb.append("null")
            is JsonValue.Bool -> sb.append(if (value.value) "true" else "false")
            is JsonValue.Num -> sb.append(value.raw)
            is JsonValue.Str -> writeEscapedString(sb, value.value)
            is JsonValue.Arr -> {
                if (value.items.isEmpty()) {
                    sb.append("[]")
                } else {
                    sb.append("[\n")
                    value.items.forEachIndexed { idx, item ->
                        appendIndent(sb, depth + 1, indentSpaces)
                        writeValue(sb, item, depth + 1, indentSpaces)
                        if (idx < value.items.lastIndex) sb.append(',')
                        sb.append('\n')
                    }
                    appendIndent(sb, depth, indentSpaces)
                    sb.append(']')
                }
            }
            is JsonValue.Obj -> {
                if (value.entries.isEmpty()) {
                    sb.append("{}")
                } else {
                    sb.append("{\n")
                    val iter = value.entries.entries.iterator()
                    while (iter.hasNext()) {
                        val (k, v) = iter.next()
                        appendIndent(sb, depth + 1, indentSpaces)
                        writeEscapedString(sb, k)
                        sb.append(": ")
                        writeValue(sb, v, depth + 1, indentSpaces)
                        if (iter.hasNext()) sb.append(',')
                        sb.append('\n')
                    }
                    appendIndent(sb, depth, indentSpaces)
                    sb.append('}')
                }
            }
        }
    }

    private fun appendIndent(sb: StringBuilder, depth: Int, indentSpaces: Int) {
        repeat(depth * indentSpaces) { sb.append(' ') }
    }

    private fun writeEscapedString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(java.util.Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val text: String) {
        private var pos = 0

        fun parseRoot(): JsonValue {
            skipWhitespace()
            val value = parseValue(depth = 0)
            skipWhitespace()
            if (pos != text.length) {
                throw IllegalArgumentException("Unexpected trailing characters in JSON at index $pos.")
            }
            return value
        }

        private fun parseValue(depth: Int): JsonValue {
            if (depth > 64) throw IllegalArgumentException("JSON nesting exceeds maximum depth.")
            skipWhitespace()
            if (pos >= text.length) throw IllegalArgumentException("Unexpected end of JSON input.")
            return when (val c = text[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.Str(parseString())
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$c' at index $pos.")
            }
        }

        private fun parseObject(depth: Int): JsonValue.Obj {
            pos++ // '{'
            skipWhitespace()
            val map = linkedMapOf<String, JsonValue>()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return JsonValue.Obj(map)
            }
            while (true) {
                skipWhitespace()
                if (pos >= text.length || text[pos] != '"') {
                    throw IllegalArgumentException("Expected object key string at index $pos.")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= text.length || text[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' after key '$key' at index $pos.")
                }
                pos++
                val value = parseValue(depth)
                map[key] = value
                skipWhitespace()
                if (pos >= text.length) throw IllegalArgumentException("Unterminated JSON object.")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' in object at index $pos.")
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.Arr {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<JsonValue>()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return JsonValue.Arr(list)
            }
            while (true) {
                list.add(parseValue(depth))
                skipWhitespace()
                if (pos >= text.length) throw IllegalArgumentException("Unterminated JSON array.")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(list)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in array at index $pos.")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val c = text[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= text.length) throw IllegalArgumentException("Unterminated escape sequence.")
                        when (val esc = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) {
                                    throw IllegalArgumentException("Incomplete unicode escape at index $pos.")
                                }
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape '\\u$hex'.")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'.")
                        }
                    }
                    else -> {
                        if (c.code < 0x20) {
                            throw IllegalArgumentException("Unescaped control character in JSON string.")
                        }
                        sb.append(c)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun parseBoolean(): JsonValue.Bool {
            return if (text.startsWith("true", pos)) {
                pos += 4
                JsonValue.Bool(true)
            } else if (text.startsWith("false", pos)) {
                pos += 5
                JsonValue.Bool(false)
            } else {
                throw IllegalArgumentException("Invalid boolean literal at index $pos.")
            }
        }

        private fun parseNull(): JsonValue.Null {
            if (text.startsWith("null", pos)) {
                pos += 4
                return JsonValue.Null
            }
            throw IllegalArgumentException("Invalid literal at index $pos.")
        }

        private fun parseNumber(): JsonValue.Num {
            val start = pos
            if (text[pos] == '-') pos++
            if (pos >= text.length || text[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at index $start.")
            }
            if (text[pos] == '0') {
                pos++
            } else {
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && text[pos] == '.') {
                pos++
                if (pos >= text.length || text[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fractional number at index $start.")
                }
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                if (pos >= text.length || text[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent in number at index $start.")
                }
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            return JsonValue.Num(text.substring(start, pos))
        }

        private fun skipWhitespace() {
            while (pos < text.length && text[pos] in charArrayOf(' ', '\t', '\n', '\r')) {
                pos++
            }
        }
    }
}
