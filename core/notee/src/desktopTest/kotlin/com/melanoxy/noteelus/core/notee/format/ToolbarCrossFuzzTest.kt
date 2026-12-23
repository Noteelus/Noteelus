package com.melanoxy.noteelus.core.notee.format

import kotlin.random.Random
import kotlin.test.Test

// The style buttons and Clear formatting were written apart, one by Gemini and one on the Notee
// reader. On clean notes, whatever a style or line button adds, Clear formatting must take out,
// giving the note back exactly: each side checks the other
class ToolbarCrossFuzzTest {

    private val styles: List<Pair<String, (TextAndSelection) -> TextAndSelection>> = listOf(
        "bold" to TextAndSelection::toggleBold,
        "italic" to TextAndSelection::toggleItalic,
        "strike" to TextAndSelection::toggleStrikethrough,
        "underline" to TextAndSelection::toggleUnderline,
        "highlight" to TextAndSelection::toggleHighlight,
        "red" to { t -> t.toggleTextColor(TextColor.Red) },
        "heading1" to { t -> t.setHeading(1) },
        "heading3" to { t -> t.setHeading(3) },
        "quote" to TextAndSelection::toggleQuote,
    )

    @Test
    fun clearFormattingTakesOutWhatEveryStyleButtonAdds() {
        val random = Random(20261104)
        val crashes = mutableListOf<String>()
        val notRestored = mutableListOf<String>()
        repeat(20_000) {
            val text = FuzzNotes.note(random)
            // Clean: no character that could already be a mark, a line mark or a block of its own
            if (text.any { it in "*~[]:`#>-|=\\{}()" }) return@repeat
            val selection = FuzzNotes.selection(text, random)
            // A button on no word writes an empty pair, which is not formatting; only real content counts
            if (text.substring(selection.min, selection.max).none { it.isLetterOrDigit() }) return@repeat
            for ((name, press) in styles) {
                val styled = press(TextAndSelection(text, selection))
                // Clear formatting on every line the style touched
                val everything = TextAndSelection(styled.text, androidx.compose.ui.text.TextRange(0, styled.text.length))
                val cleared = try { everything.clearFormatting() } catch (e: Throwable) {
                    crashes += "$name ${show(styled)} -> ${e::class.simpleName}: ${e.message}"; continue
                }
                if (!FuzzNotes.inBounds(cleared)) { crashes += "$name ${show(everything)} -> out of bounds"; continue }
                if (cleared.text != text) notRestored += "$name ${show(TextAndSelection(text, selection))} -> ${show(styled)} -> ${show(cleared)}"
            }
        }
        report(crashes, notRestored)
    }
}
