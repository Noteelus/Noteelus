package com.melanoxy.noteelus.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guards all `commonMain`, `androidMain`, and `androidApp` regex patterns against Android ICU
 * (`PatternNative`) syntax errors that JVM `java.util.regex` silently accepts:
 *  - unescaped `]`, `}`, or non-quantifier `{` outside character classes `[...]`
 *  - unescaped `{` or `}` (outside `\p{...}` / `\P{...}`) inside character classes `[...]`
 */
class AndroidIcuRegexSafetyTest {

    private data class ExtractedPattern(
        val offset: Int,
        val rawLiteral: String,
        val isRaw: Boolean,
    )

    @Test
    fun allAndroidAndCommonRegexLiteralsAreSafeForAndroidIcu() {
        val roots = resolveSourceRoots()
        assertTrue(roots.all { it.isDirectory }, "Missing Android/common source roots: $roots")

        val ktFiles = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }.sortedBy { it.path }
        assertTrue(ktFiles.size >= 100, "Expected at least 100 Kotlin files to scan, found ${ktFiles.size}")

        val quantifierRe = Regex("""^\{\d+(?:,\d*)?\}""")
        val violations = mutableListOf<String>()

        for (file in ktFiles) {
            val content = file.readText()
            val matches = extractRegexLiterals(content)

            for ((offset, rawLiteral, isRaw) in matches) {
                val stripped = stripKotlinInterpolations(rawLiteral)
                val pattern = if (isRaw) stripped else decodeKotlinStringEscapes(stripped)
                val issue = findIcuSyntaxIssue(pattern, quantifierRe)
                if (issue != null) {
                    val line = content.take(offset).count { it == '\n' } + 1
                    violations += "${file.path}:$line: $issue — pattern=$pattern"
                }
            }
        }

        assertTrue(
            violations.isEmpty(),
            "Found Android ICU regex hazards:\n${violations.joinToString("\n")}",
        )
    }

    /**
     * Linearly scans Kotlin source for `Regex(...)`, `Pattern.compile(...)`, and `"..." .toRegex(`
     * without recursive `(?:[^"\\]|\\.)*` regex backtracking that can overflow JVM Pattern stacks on long files.
     */
    private fun extractRegexLiterals(content: String): List<ExtractedPattern> {
        val out = mutableListOf<ExtractedPattern>()
        val n = content.length
        var i = 0

        while (i < n) {
            // Skip line and block comments so commented-out examples don't confuse literal scanning
            if (i + 1 < n && content[i] == '/' && content[i + 1] == '/') {
                val nl = content.indexOf('\n', i + 2)
                i = if (nl == -1) n else nl + 1
                continue
            }
            if (i + 1 < n && content[i] == '/' && content[i + 1] == '*') {
                val end = content.indexOf("*/", i + 2)
                i = if (end == -1) n else end + 2
                continue
            }

            // Match Regex( or Pattern.compile(
            val callPrefix = when {
                content.startsWith("Regex(", i) && (i == 0 || !isIdentChar(content[i - 1])) -> "Regex("
                content.startsWith("Pattern.compile(", i) && (i == 0 || !isIdentChar(content[i - 1])) -> "Pattern.compile("
                else -> null
            }
            if (callPrefix != null) {
                var p = skipWhitespace(content, i + callPrefix.length)
                if (p < n && content[p] == '"') {
                    val lit = readStringLiteral(content, p)
                    if (lit != null) {
                        val after = skipWhitespace(content, lit.endOffset)
                        if (after < n && (content[after] == ',' || content[after] == ')')) {
                            out += ExtractedPattern(i, lit.body, lit.isRaw)
                        }
                        i = lit.endOffset
                        continue
                    }
                }
            }

            // Match "..." .toRegex( or """...""" .toRegex(
            if (content[i] == '"') {
                val lit = readStringLiteral(content, i)
                if (lit != null) {
                    val after = skipWhitespace(content, lit.endOffset)
                    if (content.startsWith(".toRegex(", after)) {
                        out += ExtractedPattern(i, lit.body, lit.isRaw)
                    }
                    i = lit.endOffset
                    continue
                }
            }

            i++
        }
        return out
    }

    private data class LiteralToken(val body: String, val endOffset: Int, val isRaw: Boolean)

    private fun readStringLiteral(content: String, start: Int): LiteralToken? {
        val n = content.length
        if (content.startsWith("\"\"\"", start)) {
            val close = content.indexOf("\"\"\"", start + 3)
            if (close == -1) return null
            // Handle trailing extra quotes in Kotlin raw strings like """foo""""
            var end = close + 3
            while (end < n && content[end] == '"') end++
            return LiteralToken(content.substring(start + 3, end - 3), end, isRaw = true)
        }
        var p = start + 1
        while (p < n) {
            when (content[p]) {
                '\\' -> p += 2
                '"' -> return LiteralToken(content.substring(start + 1, p), p + 1, isRaw = false)
                '\n' -> return null
                else -> p++
            }
        }
        return null
    }

    private fun skipWhitespace(s: String, start: Int): Int {
        var p = start
        while (p < s.length && s[p].isWhitespace()) p++
        return p
    }

    private fun isIdentChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    private fun resolveSourceRoots(): List<File> {
        val repoRoot = when {
            File("composeApp/src/commonMain/kotlin").isDirectory -> File(".")
            File("src/commonMain/kotlin").isDirectory -> File("..")
            else -> error("Cannot locate repository root from cwd=${File(".").absolutePath}")
        }
        return listOf(
            File(repoRoot, "composeApp/src/commonMain/kotlin"),
            File(repoRoot, "composeApp/src/androidMain/kotlin"),
            File(repoRoot, "androidApp/src"),
        )
    }

    private fun stripKotlinInterpolations(raw: String): String {
        if ("\${" !in raw) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '\\' && i + 1 < raw.length) {
                out.append(raw[i]).append(raw[i + 1])
                i += 2
                continue
            }
            if (raw[i] == '$' && i + 1 < raw.length && raw[i + 1] == '{') {
                var depth = 1
                i += 2
                while (i < raw.length && depth > 0) {
                    when (raw[i]) {
                        '{' -> depth++
                        '}' -> depth--
                    }
                    i++
                }
                out.append('X')
                continue
            }
            out.append(raw[i])
            i++
        }
        return out.toString()
    }

    private fun decodeKotlinStringEscapes(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c != '\\' || i + 1 >= raw.length) {
                out.append(c)
                i++
                continue
            }
            when (val next = raw[i + 1]) {
                '\\' -> out.append('\\')
                '"' -> out.append('"')
                '\'' -> out.append('\'')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                'b' -> out.append('\b')
                '$' -> out.append('$')
                'u' -> {
                    if (i + 5 < raw.length) {
                        val hex = raw.substring(i + 2, i + 6).toIntOrNull(16)
                        if (hex != null) {
                            out.append(hex.toChar())
                            i += 6
                            continue
                        }
                    }
                    out.append("\\u")
                }
                else -> out.append('\\').append(next)
            }
            i += 2
        }
        return out.toString()
    }

    private fun findIcuSyntaxIssue(pattern: String, quantifierRe: Regex): String? {
        var i = 0
        val n = pattern.length
        var charClassDepth = 0

        while (i < n) {
            val c = pattern[i]
            if (c == '\\') {
                if (charClassDepth > 0 && i + 2 < n && (pattern[i + 1] == 'p' || pattern[i + 1] == 'P') && pattern[i + 2] == '{') {
                    val closeIdx = pattern.indexOf('}', i + 3)
                    if (closeIdx != -1) {
                        i = closeIdx + 1
                        continue
                    }
                }
                i += 2
                continue
            }

            if (charClassDepth > 0) {
                when (c) {
                    ']' -> charClassDepth--
                    '{' -> return "unescaped '{' inside character class at index $i"
                    '}' -> return "unescaped '}' inside character class at index $i"
                }
                i++
                continue
            }

            when (c) {
                '[' -> {
                    charClassDepth++
                    i++
                    if (i < n && pattern[i] == '^') i++
                    if (i < n && pattern[i] == ']') i++
                }
                ']' -> return "unescaped ']' outside character class at index $i"
                '{' -> {
                    val qMatch = quantifierRe.find(pattern.substring(i))
                    if (qMatch != null) {
                        i += qMatch.value.length
                    } else {
                        return "unescaped '{' (not a quantifier) at index $i"
                    }
                }
                '}' -> return "unescaped '}' outside quantifier at index $i"
                else -> i++
            }
        }
        return null
    }
}
