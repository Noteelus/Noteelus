package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// The Clear formatting button: the marks that change the look of the lines it touches go, what they
// hold stays, and so does everything else
class ClearFormattingTest {

    // The text with its selection written in it: ‸ is the cursor, ⟦ and ⟧ are the ends of a selection
    private fun selected(marked: String): TextAndSelection {
        val text = marked.filter { it != '‸' && it != '⟦' && it != '⟧' }
        val cursor = marked.indexOf('‸')
        if (cursor >= 0) return TextAndSelection(text, TextRange(cursor))
        val start = marked.indexOf('⟦')
        return TextAndSelection(text, TextRange(start, marked.indexOf('⟧') - 1))
    }

    private fun written(value: TextAndSelection): String = buildString {
        append(value.text)
        if (value.selection.collapsed) {
            insert(value.selection.start, '‸')
        } else {
            insert(value.selection.max, '⟧')
            insert(value.selection.min, '⟦')
        }
    }

    private fun assertClears(marked: String, expected: String) {
        assertEquals(expected, written(selected(marked).clearFormatting()), "In '$marked'")
    }

    // The text cleared with all of it selected
    private fun clearedWhole(text: String) = TextAndSelection(text, TextRange(0, text.length)).clearFormatting().text

    private fun assertClearsWhole(text: String, expected: String) {
        assertEquals(expected, clearedWhole(text), "In '$text'")
    }

    private fun assertKeeps(vararg texts: String) {
        texts.forEach { assertClearsWhole(it, it) }
    }

    // ---- WHAT GOES ----

    @Test
    fun eachMarkOfAStyleGoesAndWhatItHoldsStays() {
        assertClearsWhole(
            "**gras** *italique* ~~barré~~ :u[souligné] :red[rouge] :green[vert] :blue[bleu] :hl[surligné]",
            "gras italique barré souligné rouge vert bleu surligné"
        )
    }

    @Test
    fun marksInsideMarksAllGo() {
        assertClearsWhole("***x***", "x")
        assertClearsWhole("*a **b*** c", "a b c")
        assertClearsWhole("*a **b** c*", "a b c")
        assertClearsWhole("~~**x**~~", "x")
        assertClearsWhole(":red[**x**]", "x")
        assertClearsWhole("**:red[x]**", "x")
        assertClearsWhole(":red[:blue[x]] et :hl[:u[*y*]]", "x et y")
    }

    // The attributes after the ] are hidden with the colour: left alone, they would show
    @Test
    fun theAttributesOfAColourGoWithIt() {
        assertClearsWhole(":red[x]{.big} y", "x y")
        assertClearsWhole(":red[x]{a, b} c", "x{a, b} c")
    }

    @Test
    fun theMarkOfATitleGoesWithOneSpaceAndTheOthersStay() {
        assertClearsWhole("# Titre", "Titre")
        assertClearsWhole("## Sous-titre", "Sous-titre")
        assertClearsWhole("### Titre", "Titre")
        assertClearsWhole("###### Six", "Six")
        // The Heading button writes "# " in front of an indent; Clear formatting gives the indent back
        assertClearsWhole("#   Loin", "  Loin")
        assertClearsWhole("#", "")
        assertClearsWhole("# **Gras** et *italique* ", "Gras et italique ")
    }

    @Test
    fun theMarkOfAQuoteGoesWithOneSpace() {
        assertClearsWhole("> Citation", "Citation")
        assertClearsWhole(">collé", "collé")
        assertClearsWhole(">  deux", " deux")
        assertClearsWhole("> **a**\n> *b*", "a\nb")
    }

    @Test
    fun theMarkOfACalloutGoesAndItsTitleStays() {
        assertClearsWhole("> [!tip] Prendre **les** sacs\n> Il en faut *deux*.", "Prendre les sacs\nIl en faut deux.")
        assertClearsWhole("> [!NOTE]\n> Texte", "\nTexte")
        assertClearsWhole("> [!NOTE]  \n> Texte", "\nTexte")
        assertClearsWhole("> [!warning]- Plié", "Plié")
    }

    // Inside a title or a quote these were text: once their mark goes, the line reads as what they say
    @Test
    fun aLineWhoseMarkGoesIsReadForWhatItHolds() {
        assertClearsWhole("# 1. Introduction", "1. Introduction")
        assertClearsWhole("> # x", "# x")
    }

    // ---- WHAT STAYS ----

    @Test
    fun aStarThatIsNoMarkStays() {
        assertKeeps("2*3*4", "Fraises (*) et cerises (*)", "a * b * c", "name_of_variable", "****x****", "~x~", "~~~ Fin ~~~")
    }

    // As on GitHub, the pane shows the two stars of a glob as italic: they go
    @Test
    fun aStarThePaneShowsAsAMarkGoes() {
        assertClearsWhole("src/*.kt et test/*.kt", "src/.kt et test/.kt")
    }

    @Test
    fun marksInsideCodeStay() {
        assertKeeps("`**x**`", "``a ` **b**``", "```\n**x**\n```", "```kotlin\nval x = 2 * 3 * **y**\n```")
        assertClearsWhole("**a `*b*` c**", "a `*b*` c")
    }

    @Test
    fun escapedMarksStay() {
        assertKeeps("\\*x\\*", "\\**x**", "\\~~x~~", "\\:red[x]", "\\# Titre", "\\> Citation")
        assertClearsWhole("**a\\*b**", "a\\*b")
    }

    @Test
    fun marksThatAreNotClosedStay() {
        assertKeeps("**gras", "*x", "~~x", ":red[rouge", ":red rouge]", "**x\n**", "Note:red[x]")
        assertClearsWhole("**a **b** c", "**a b c")
    }

    @Test
    fun aColourDeeperThanEightLabelsStays() {
        assertClearsWhole(":red[".repeat(9) + "x" + "]".repeat(9), ":red[x]")
    }

    @Test
    fun aDirectiveNotee1DoesNotKnowStaysAndTheMarksInItGo() {
        assertKeeps(":foo[x]", ":foo[x]{a=1}")
        assertClearsWhole(":foo[**x**]", ":foo[x]")
    }

    @Test
    fun aLinkStaysAndTheMarksOfItsLabelGo() {
        assertKeeps("[voir](https://ex.com)", "https://ex.com/a*b*c", "[x](https://ex.com){t=1}")
        assertClearsWhole("[**voir**](https://ex.com){t=1}", "[voir](https://ex.com){t=1}")
        assertClearsWhole("[:red[x]](https://a.b)", "[x](https://a.b)")
    }

    @Test
    fun aListKeepsItsMarksAndItsBoxes() {
        assertClearsWhole(
            "- **pain**\n* *lait*\n1. ~~œufs~~\n2) :red[sel]\n- [ ] **beurre**\n- [x] ~~farine~~\n  - **sous-item**\n    **suite**",
            "- pain\n* lait\n1. œufs\n2) sel\n- [ ] beurre\n- [x] farine\n  - sous-item\n    suite"
        )
    }

    @Test
    fun aFieldATableADividerAndAnArrowStayAsTyped() {
        assertKeeps(
            "::var[**Budget**]{budget=80}",
            "::var-edit-str[*Nom*]{nom=\"**x**\"}",
            "::foo[**x**]",
            "| **a** | b |\n|---|---|\n| *c* | d |",
            "***",
            "---",
            "a -> b",
        )
    }

    @Test
    fun aTextWithNothingToClearComesBackAsItWas() {
        val plain = TextAndSelection("plain * text", TextRange(3))

        assertEquals(plain, plain.clearFormatting())
        assertClears("**a**\n‸\n**b**", "**a**\n‸\n**b**")
        assertClears("‸", "‸")
    }

    // ---- THE LINES IT TOUCHES ----

    @Test
    fun onlyTheLinesTheSelectionTouchesChange() {
        assertClears("**a**\n**b‸**\n**c**", "**a**\nb‸\n**c**")
        assertClears("**a⟦a**\n**b⟧b**\n**c**", "a⟦a\nb⟧b\n**c**")
        assertClears("# T⟦\n\n> q\n- *i*⟧\n**p**", "T⟦\n\nq\n- i⟧\n**p**")
        assertClears("> a\n> *b*‸\n> c", "> a\nb‸\n> c")
        assertClears("# Titre\n**a‸**\n## Sous-titre", "# Titre\na‸\n## Sous-titre")
    }

    @Test
    fun theCursorAtAnEdgeOfALineTouchesThatLine() {
        assertClears("**a**\n‸**b**", "**a**\n‸b")
        assertClears("**a**‸\n**b**", "a‸\n**b**")
    }

    // As the lines selected to their end, line break in: the line the selection ends at the start of
    // is not touched
    @Test
    fun aSelectionThatEndsAtTheStartOfALineDoesNotTouchIt() {
        assertClears("⟦**a**\n⟧**b**", "⟦a\n⟧**b**")
        assertClears("⟦**a**\r\n⟧**b**", "⟦a\r\n⟧**b**")
    }

    // ---- THE SELECTION ----

    @Test
    fun theSelectionStillCoversTheSameText() {
        assertClears("⟦**gras**⟧ x", "⟦gras⟧ x")
        assertClears("**⟦gras⟧** x", "⟦gras⟧ x")
        assertClears("**gr⟦as** et *te⟧xte*", "gr⟦as et te⟧xte")
        assertClears("*‸*gras**", "‸gras")
        assertClears("**gras*‸*", "gras‸")
        assertClears("# ‸Titre", "‸Titre")
        assertClears("#‸ Titre", "‸Titre")
    }

    @Test
    fun aSelectionMadeBackwardsStaysBackwards() {
        val cleared = TextAndSelection("x **gras** y", TextRange(10, 2)).clearFormatting()

        assertEquals(TextAndSelection("x gras y", TextRange(6, 2)), cleared)
    }

    // ---- LINE BREAKS ----

    @Test
    fun lineBreaksStayAsTheyAre() {
        assertClearsWhole("# T\r\n> **q**\r\n- *i*\r\n\r\n**p**\rfin *x*", "T\r\nq\r\n- i\r\n\r\np\rfin x")
        assertClearsWhole("> [!tip] T\r\n> **a**\r\n> *b*\r\n", "T\r\na\r\nb\r\n")
        assertClearsWhole("﻿# Titre\n", "﻿Titre\n")
    }

    @Test
    fun aCursorInsideALineBreakTouchesTheLineItEnds() {
        assertEquals(
            TextAndSelection("a\r\n**b**", TextRange(2)),
            TextAndSelection("**a**\r\n**b**", TextRange(6)).clearFormatting()
        )
    }

    // ---- LONG NOTES ----

    // Clears the text on a thread of its own with a small stack, as a phone's, so that a clearing too
    // slow or too deep fails the test instead of hanging it or ending it
    private fun clearedWithinASecond(text: String): String {
        var result: Result<String>? = null
        val worker = Thread(null, { result = runCatching { clearedWhole(text) } }, "clear", 256L * 1024)
        worker.isDaemon = true
        worker.start()
        worker.join(1_000)
        assertFalse(worker.isAlive, "Still clearing ${text.length} characters after a second")
        return result!!.getOrThrow()
    }

    @Test
    fun aLongNoteIsClearedQuicklyWithoutOverflowing() {
        val text = buildString {
            append("*a ".repeat(16_000) + "b* ".repeat(16_000) + "\n")
            append(":red[".repeat(8) + "x" + "]".repeat(8) + "\n")
            repeat(5_000) { append("> **q**\n") }
            repeat(5_000) { append("- [ ] *i*\n") }
            append("**p** ".repeat(5_000))
        }

        val cleared = clearedWithinASecond(text)

        assertFalse(cleared.contains('*') || cleared.contains(":red[") || cleared.contains('>'), "Every mark is cleared")
        assertEquals(text.count { it == '\n' }, cleared.count { it == '\n' })
    }

}
