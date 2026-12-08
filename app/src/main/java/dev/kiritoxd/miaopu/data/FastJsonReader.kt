package dev.kiritoxd.miaopu.data

import org.json.JSONException

/**
 * Lightweight, RFC 8259-compliant streaming JSON reader that operates directly on a [String]
 * without building intermediate [org.json.JSONObject] / [org.json.JSONArray] DOM trees.
 * Skipped fields perform zero heap allocations. Malformed inputs throw [JSONException].
 */
internal class FastJsonReader(private val src: String) {
    private val len = src.length
    private var pos = 0
    private val scratch = StringBuilder(64)

    fun skipWhitespace() {
        var p = pos
        val s = src
        val n = len
        while (p < n) {
            when (s[p]) {
                ' ', '\t', '\n', '\r' -> p++
                else -> break
            }
        }
        pos = p
    }

    fun peek(): Char {
        skipWhitespace()
        return if (pos < len) src[pos] else '\u0000'
    }

    inline fun readObject(onField: (key: String) -> Unit) {
        skipWhitespace()
        if (pos >= len || src[pos] != '{') {
            throw JSONException("Expected '{' at position $pos")
        }
        pos++
        skipWhitespace()
        if (pos < len && src[pos] == '}') {
            pos++
            return
        }
        while (true) {
            skipWhitespace()
            if (pos >= len || src[pos] != '"') {
                throw JSONException("Expected object key at position $pos")
            }
            val key = nextQuotedString()
            skipWhitespace()
            if (pos >= len || src[pos] != ':') {
                throw JSONException("Expected ':' after key '$key' at position $pos")
            }
            pos++
            onField(key)
            skipWhitespace()
            if (pos >= len) throw JSONException("Unterminated object at position $pos")
            when (src[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return
                }
                else -> throw JSONException("Expected ',' or '}' at position $pos")
            }
        }
    }

    inline fun readObjectOrNull(onField: (key: String) -> Unit): Boolean {
        val c = peek()
        if (c == '{') {
            readObject(onField)
            return true
        }
        skipValue()
        return false
    }

    inline fun readArray(onElement: () -> Unit) {
        skipWhitespace()
        if (pos >= len || src[pos] != '[') {
            throw JSONException("Expected '[' at position $pos")
        }
        pos++
        skipWhitespace()
        if (pos < len && src[pos] == ']') {
            pos++
            return
        }
        while (true) {
            onElement()
            skipWhitespace()
            if (pos >= len) throw JSONException("Unterminated array at position $pos")
            when (src[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return
                }
                else -> throw JSONException("Expected ',' or ']' at position $pos")
            }
        }
    }

    inline fun readArrayOrNull(onElement: () -> Unit): Boolean {
        val c = peek()
        if (c == '[') {
            readArray(onElement)
            return true
        }
        skipValue()
        return false
    }

    fun nextQuotedString(): String {
        skipWhitespace()
        if (pos >= len || src[pos] != '"') {
            throw JSONException("Expected '\"' at position $pos")
        }
        pos++
        val start = pos
        val s = src
        val n = len
        var p = pos
        while (p < n) {
            val ch = s[p]
            if (ch == '"') {
                pos = p + 1
                return s.substring(start, p)
            }
            if (ch == '\\') {
                return readEscapedString(start, p)
            }
            p++
        }
        throw JSONException("Unterminated string starting at position ${start - 1}")
    }

    private fun readEscapedString(start: Int, firstEscape: Int): String {
        val sb = scratch
        sb.setLength(0)
        sb.append(src, start, firstEscape)
        var p = firstEscape
        val s = src
        val n = len
        while (p < n) {
            val ch = s[p++]
            if (ch == '"') {
                pos = p
                return sb.toString()
            }
            if (ch == '\\') {
                if (p >= n) throw JSONException("Unterminated escape at position $p")
                when (val esc = s[p++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (p + 4 > n) throw JSONException("Invalid unicode escape at position $p")
                        val code = (hexDigit(s[p]) shl 12) or
                            (hexDigit(s[p + 1]) shl 8) or
                            (hexDigit(s[p + 2]) shl 4) or
                            hexDigit(s[p + 3])
                        if (code < 0) throw JSONException("Invalid unicode escape at position $p")
                        sb.append(code.toChar())
                        p += 4
                    }
                    else -> throw JSONException("Invalid escape '\\$esc' at position ${p - 1}")
                }
            } else {
                sb.append(ch)
            }
        }
        throw JSONException("Unterminated string starting at position ${start - 1}")
    }

    private fun hexDigit(c: Char): Int = when (c) {
        in '0'..'9' -> c.code - '0'.code
        in 'a'..'f' -> c.code - 'a'.code + 10
        in 'A'..'F' -> c.code - 'A'.code + 10
        else -> -1
    }

    /** Matches HupuJsonParser.stringOrNull: null/blank/"null" all become null; primitives stringify. */
    fun nextNonBlankStringOrNull(): String? {
        val c = peek()
        return when (c) {
            '"' -> nextQuotedString().takeUnless { it.isBlank() || it == "null" }
            'n' -> {
                consumeLiteral("null")
                null
            }
            't' -> {
                consumeLiteral("true")
                "true"
            }
            'f' -> {
                consumeLiteral("false")
                "false"
            }
            '-', in '0'..'9' -> nextNumberRaw()
            else -> {
                skipValue()
                null
            }
        }
    }

    /** Matches MatchDetailParser.text: null/blank become null (literal "null" string preserved if quoted). */
    fun nextTextOrNull(): String? {
        val c = peek()
        return when (c) {
            '"' -> nextQuotedString().takeIf(String::isNotBlank)
            'n' -> {
                consumeLiteral("null")
                null
            }
            't' -> {
                consumeLiteral("true")
                "true"
            }
            'f' -> {
                consumeLiteral("false")
                "false"
            }
            '-', in '0'..'9' -> nextNumberRaw()
            else -> {
                skipValue()
                null
            }
        }
    }

    /** Matches MatchLiveScore.text: trimmed non-empty string or null. */
    fun nextTrimmedStringOrNull(): String? = nextTextOrNull()?.trim()?.takeIf(String::isNotEmpty)

    /** Reads any scalar (string/number/boolean) as a String for dynamic attributes; null/complex -> null. */
    fun nextScalarStringOrNull(): String? {
        val c = peek()
        return when (c) {
            '"' -> nextQuotedString()
            'n' -> {
                consumeLiteral("null")
                null
            }
            't' -> {
                consumeLiteral("true")
                "true"
            }
            'f' -> {
                consumeLiteral("false")
                "false"
            }
            '-', in '0'..'9' -> nextNumberRaw()
            else -> {
                skipValue()
                null
            }
        }
    }

    fun nextLongOrNull(): Long? {
        val c = peek()
        return when (c) {
            '-', in '0'..'9' -> parseNumberAsLong()
            '"' -> {
                val raw = nextQuotedString()
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
            }
            'n' -> {
                consumeLiteral("null")
                null
            }
            else -> {
                skipValue()
                null
            }
        }
    }

    fun nextIntOrNull(): Int? = nextLongOrNull()?.toInt()

    fun nextInt(defaultValue: Int = 0): Int = nextIntOrNull() ?: defaultValue

    fun nextDoubleOrNull(): Double? {
        val c = peek()
        return when (c) {
            '-', in '0'..'9' -> nextNumberRaw().toDoubleOrNull()
            '"' -> nextQuotedString().toDoubleOrNull()
            'n' -> {
                consumeLiteral("null")
                null
            }
            else -> {
                skipValue()
                null
            }
        }
    }

    fun nextDouble(defaultValue: Double = 0.0): Double = nextDoubleOrNull() ?: defaultValue

    fun nextBooleanOrNull(): Boolean? {
        val c = peek()
        return when (c) {
            't' -> {
                consumeLiteral("true")
                true
            }
            'f' -> {
                consumeLiteral("false")
                false
            }
            'n' -> {
                consumeLiteral("null")
                null
            }
            '"' -> {
                val raw = nextQuotedString()
                when {
                    raw.equals("true", ignoreCase = true) -> true
                    raw.equals("false", ignoreCase = true) -> false
                    else -> null
                }
            }
            else -> {
                skipValue()
                null
            }
        }
    }

    fun nextBoolean(defaultValue: Boolean = false): Boolean = nextBooleanOrNull() ?: defaultValue

    private fun parseNumberAsLong(): Long? {
        val start = pos
        val s = src
        val n = len
        var p = start
        var negative = false
        if (s[p] == '-') {
            negative = true
            p++
            if (p >= n || s[p] !in '0'..'9') throw JSONException("Invalid number at position $start")
        }
        var acc = 0L
        var overflow = false
        var digits = 0
        while (p < n) {
            val ch = s[p]
            if (ch in '0'..'9') {
                val d = ch.code - '0'.code
                if (acc < -922337203685477580L || (acc == -922337203685477580L && d > 8)) {
                    overflow = true
                }
                acc = acc * 10L - d
                digits++
                p++
            } else {
                break
            }
        }
        if (digits == 0) throw JSONException("Invalid number at position $start")
        val hasFractionOrExp = p < n && (s[p] == '.' || s[p] == 'e' || s[p] == 'E')
        if (!hasFractionOrExp && !overflow) {
            pos = p
            return if (negative) acc else if (acc == Long.MIN_VALUE) null else -acc
        }
        pos = start
        val raw = nextNumberRaw()
        return raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
    }

    private fun nextNumberRaw(): String {
        val start = pos
        skipNumber()
        return src.substring(start, pos)
    }

    private fun skipNumber() {
        val start = pos
        val s = src
        val n = len
        var p = pos
        if (p < n && s[p] == '-') p++
        val intStart = p
        while (p < n && s[p] in '0'..'9') p++
        if (p == intStart) throw JSONException("Invalid number at position $start")
        if (p < n && s[p] == '.') {
            p++
            val fracStart = p
            while (p < n && s[p] in '0'..'9') p++
            if (p == fracStart) throw JSONException("Invalid fraction at position $start")
        }
        if (p < n && (s[p] == 'e' || s[p] == 'E')) {
            p++
            if (p < n && (s[p] == '+' || s[p] == '-')) p++
            val expStart = p
            while (p < n && s[p] in '0'..'9') p++
            if (p == expStart) throw JSONException("Invalid exponent at position $start")
        }
        pos = p
    }

    private fun skipQuotedString() {
        val start = pos
        pos++ // skip opening '"'
        val s = src
        val n = len
        var p = pos
        while (p < n) {
            val ch = s[p++]
            if (ch == '"') {
                pos = p
                return
            }
            if (ch == '\\') {
                if (p >= n) throw JSONException("Unterminated escape in string at $start")
                p++
            }
        }
        throw JSONException("Unterminated string at position $start")
    }

    private fun consumeLiteral(literal: String) {
        if (!src.regionMatches(pos, literal, 0, literal.length)) {
            throw JSONException("Expected '$literal' at position $pos")
        }
        pos += literal.length
    }

    fun skipValue() {
        val c = peek()
        when (c) {
            '"' -> skipQuotedString()
            '{' -> {
                pos++
                skipWhitespace()
                if (pos < len && src[pos] == '}') {
                    pos++
                    return
                }
                while (true) {
                    skipWhitespace()
                    if (pos >= len || src[pos] != '"') {
                        throw JSONException("Expected key while skipping object at $pos")
                    }
                    skipQuotedString()
                    skipWhitespace()
                    if (pos >= len || src[pos] != ':') {
                        throw JSONException("Expected ':' while skipping object at $pos")
                    }
                    pos++
                    skipValue()
                    skipWhitespace()
                    if (pos >= len) throw JSONException("Unterminated object at $pos")
                    when (src[pos]) {
                        ',' -> pos++
                        '}' -> {
                            pos++
                            return
                        }
                        else -> throw JSONException("Expected ',' or '}' at $pos")
                    }
                }
            }
            '[' -> {
                pos++
                skipWhitespace()
                if (pos < len && src[pos] == ']') {
                    pos++
                    return
                }
                while (true) {
                    skipValue()
                    skipWhitespace()
                    if (pos >= len) throw JSONException("Unterminated array at $pos")
                    when (src[pos]) {
                        ',' -> pos++
                        ']' -> {
                            pos++
                            return
                        }
                        else -> throw JSONException("Expected ',' or ']' at $pos")
                    }
                }
            }
            't' -> consumeLiteral("true")
            'f' -> consumeLiteral("false")
            'n' -> consumeLiteral("null")
            '-', in '0'..'9' -> skipNumber()
            else -> throw JSONException("Unexpected character '$c' at position $pos")
        }
    }
}
