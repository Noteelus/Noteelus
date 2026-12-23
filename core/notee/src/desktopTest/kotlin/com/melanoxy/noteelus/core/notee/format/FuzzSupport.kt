package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.random.Random

// Random notes for the toolbar's fuzz tests: the characters that make marks, line endings of both
// kinds, an emoji and plain words, so the buttons meet what a real note can hold
internal object FuzzNotes {
    private val pieces = listOf(
        "a", "b", "word", "Été", " ", " ", "  ", "*", "**", "~~", "`", "```", "[", "]", "(", ")", "{", "}",
        ":", ":u[", ":red[", ":hl[", "\n", "\n", "\r\n", "> ", "# ", "## ", "- ", "- [ ] ", "- [x] ", "|", "---",
        "😀", "2*3*4", "\\*", "::var[", "=", "https://", ":::details[", ":::",
    )

    fun note(random: Random): String = buildString {
        repeat(random.nextInt(0, 14)) { append(pieces[random.nextInt(pieces.size)]) }
    }

    // A selection that never splits the emoji's surrogate pair
    fun selection(text: String, random: Random): TextRange {
        fun pick(): Int {
            var i = random.nextInt(0, text.length + 1)
            if (i in 1 until text.length && text[i - 1].isHighSurrogate()) i--
            return i
        }
        val a = pick()
        val b = if (random.nextInt(3) == 0) a else pick()
        return TextRange(a, b)
    }

    fun inBounds(result: TextAndSelection): Boolean =
        result.selection.min >= 0 && result.selection.max <= result.text.length
}
