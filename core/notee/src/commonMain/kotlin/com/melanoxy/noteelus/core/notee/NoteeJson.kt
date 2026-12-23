package com.melanoxy.noteelus.core.notee

// The JSON answer of an api (4.13), read into the values of a formula. Reading never calls itself:
// a first scan counts the levels of [ and { in the text, then a loop with its own stack reads it,
// so that no answer, however nested, can overflow the stack

// What reading an answer gives: the value, or why there is none
sealed interface NoteeJsonResult {
    data class Value(val data: NoteeData) : NoteeJsonResult

    // More than 1 MB of text
    data object TooLarge : NoteeJsonResult

    // More than 64 levels of [ and {: the card « réponse trop imbriquée »
    data object TooDeep : NoteeJsonResult

    // Not JSON (RFC 8259), a number too big for a Double included
    data object Unreadable : NoteeJsonResult
}

private const val MAX_CHARS = 1_048_576
private const val MAX_LEVELS = 64

// Reads a JSON text. An object is a Record whose keys are compared exactly, and the last of two
// equal keys wins. A lone surrogate in a string is kept as the char it is
fun readNoteeJson(text: String): NoteeJsonResult {
    if (text.length > MAX_CHARS) return NoteeJsonResult.TooLarge
    if (isTooDeep(text)) return NoteeJsonResult.TooDeep
    return NoteeJsonReader(text).read()?.let { NoteeJsonResult.Value(it) } ?: NoteeJsonResult.Unreadable
}

// Counts the levels of [ and { outside strings, and stops at the first past 64
private fun isTooDeep(text: String): Boolean {
    var depth = 0
    var inString = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (inString) {
            if (c == '\\') i++ else if (c == '"') inString = false
        } else when (c) {
            '"' -> inString = true
            '[', '{' -> if (++depth > MAX_LEVELS) return true
            ']', '}' -> if (depth > 0) depth--
        }
        i++
    }
    return false
}

private class NoteeJsonReader(private val s: String) {
    private var at = 0

    // The lists and objects being filled, innermost last (one of the two is null in each level),
    // and the keys that the objects wait a value for
    private val lists = ArrayList<MutableList<NoteeData>?>()
    private val objects = ArrayList<MutableMap<String, NoteeData>?>()
    private val keys = ArrayList<String>()

    // The value of the whole text, or null when it is not JSON
    fun read(): NoteeData? {
        var value: NoteeData? = null
        while (true) {
            if (value == null) {
                skipSpaces()
                if (at >= s.length) return null
                when (s[at]) {
                    '[' -> {
                        at++
                        skipSpaces()
                        if (at < s.length && s[at] == ']') {
                            at++
                            value = NoteeData.Items(emptyList())
                        } else {
                            lists.add(ArrayList())
                            objects.add(null)
                        }
                    }
                    '{' -> {
                        at++
                        skipSpaces()
                        if (at < s.length && s[at] == '}') {
                            at++
                            value = NoteeData.Record(emptyMap(), ignoresCase = false)
                        } else {
                            lists.add(null)
                            objects.add(LinkedHashMap())
                            if (!readKey()) return null
                        }
                    }
                    else -> value = readScalar() ?: return null
                }
            } else {
                // A value is complete: it goes in the level that holds it, or it is the answer
                skipSpaces()
                if (lists.isEmpty()) return if (at == s.length) value else null
                if (at >= s.length) return null
                val list = lists.last()
                val c = s[at++]
                if (list != null) {
                    list += value
                    when (c) {
                        ',' -> value = null
                        ']' -> {
                            lists.removeAt(lists.lastIndex)
                            objects.removeAt(objects.lastIndex)
                            value = NoteeData.Items(list)
                        }
                        else -> return null
                    }
                } else {
                    val fields = objects.last()!!
                    fields[keys.removeAt(keys.lastIndex)] = value
                    when (c) {
                        ',' -> {
                            if (!readKey()) return null
                            value = null
                        }
                        '}' -> {
                            lists.removeAt(lists.lastIndex)
                            objects.removeAt(objects.lastIndex)
                            value = NoteeData.Record(fields, ignoresCase = false)
                        }
                        else -> return null
                    }
                }
            }
        }
    }

    private fun skipSpaces() {
        while (at < s.length && (s[at] == ' ' || s[at] == '\t' || s[at] == '\n' || s[at] == '\r')) at++
    }

    // A key and its colon, kept to be paired with the value after it
    private fun readKey(): Boolean {
        skipSpaces()
        if (at >= s.length || s[at] != '"') return false
        val key = readString() ?: return false
        skipSpaces()
        if (at >= s.length || s[at] != ':') return false
        at++
        keys.add(key)
        return true
    }

    private fun readScalar(): NoteeData? = when (val c = s[at]) {
        '"' -> readString()?.let { NoteeData.Text(it) }
        't' -> word("true", NoteeData.Bool(true))
        'f' -> word("false", NoteeData.Bool(false))
        'n' -> word("null", NoteeData.Empty)
        else -> if (c == '-' || c in '0'..'9') readNumber() else null
    }

    private fun word(word: String, value: NoteeData): NoteeData? {
        if (!s.startsWith(word, at)) return null
        at += word.length
        return value
    }

    // -?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?
    private fun readNumber(): NoteeData? {
        val start = at
        if (s[at] == '-') at++
        if (at >= s.length) return null
        if (s[at] == '0') at++ else if (s[at] in '1'..'9') skipDigits() else return null
        if (at < s.length && s[at] == '.') {
            at++
            if (!skipDigits()) return null
        }
        if (at < s.length && (s[at] == 'e' || s[at] == 'E')) {
            at++
            if (at < s.length && (s[at] == '+' || s[at] == '-')) at++
            if (!skipDigits()) return null
        }
        val number = s.substring(start, at).toDouble()
        return if (number.isFinite()) NoteeData.Number(number) else null
    }

    private fun skipDigits(): Boolean {
        val start = at
        while (at < s.length && s[at] in '0'..'9') at++
        return at > start
    }

    // The text of a string whose opening quote is at the cursor
    private fun readString(): String? {
        at++
        var out: StringBuilder? = null
        var from = at
        while (at < s.length) {
            val c = s[at]
            if (c == '"') {
                val text = if (out == null) s.substring(from, at) else out.append(s, from, at).toString()
                at++
                return text
            }
            if (c < ' ') return null
            if (c == '\\') {
                if (out == null) out = StringBuilder()
                out.append(s, from, at)
                at++
                if (at >= s.length) return null
                when (s[at]) {
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    '/' -> out.append('/')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'u' -> {
                        if (at + 4 >= s.length) return null
                        var code = 0
                        for (k in 1..4) {
                            val digit = hexValue(s[at + k]) ?: return null
                            code = code * 16 + digit
                        }
                        out.append(code.toChar())
                        at += 4
                    }
                    else -> return null
                }
                at++
                from = at
            } else at++
        }
        return null
    }
}

// The value of a hexadecimal digit, in ASCII only
private fun hexValue(c: Char): Int? = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> null
}
