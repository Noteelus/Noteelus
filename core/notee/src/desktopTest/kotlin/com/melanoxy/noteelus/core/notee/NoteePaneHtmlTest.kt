package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteePaneHtmlTest {

    @Test
    fun rendersAllInlineStylesAndEvaluatedValuesToValidNestedHtml() {
        val note = "Bonjour **gras *italique***, :u[souligné], ~~barré~~, :hl[fluo], :red[rouge], :c-12ab34[perso], `code`, [Noteelus](https://noteelus.github.io), \$budget €, -> fin"
        val valueOf: (String) -> NoteeShownValue = { src ->
            if (src == "budget") NoteeShownValue("80", isChip = false) else NoteeShownValue("#NOM?", isChip = true)
        }
        val html = noteePaneSelectionHtml(note, 0, note.length, valueOf)
        assertNotNull(html)
        assertTrue(html.contains("<!--StartFragment-->"))
        assertTrue(html.contains("<!--EndFragment-->"))
        assertTrue(html.contains("<strong>gras <em>italique</em></strong>"))
        assertTrue(html.contains("<u>souligné</u>"))
        assertTrue(html.contains("<s>barré</s>"))
        assertTrue(html.contains("<mark style=\"background-color: #FFF499; color: inherit;\">fluo</mark>"))
        assertTrue(html.contains("<span style=\"color: #EA312C;\">rouge</span>"))
        assertTrue(html.contains("<span style=\"color: #12AB34;\">perso</span>"))
        assertTrue(html.contains("<code style="))
        assertTrue(html.contains(">code</code>"))
        assertTrue(html.contains("<a href=\"https://noteelus.github.io\" style=\"color: #5A90CC; text-decoration: underline;\">Noteelus</a>"))
        assertTrue(html.contains("80 €"))
        assertTrue(html.contains("→ fin"))
        assertFalse(html.contains("\$budget"))
    }

    @Test
    fun rendersBlocksHeadingsListsCalloutsCodeTablesAndDividers() {
        val note = buildString {
            append("# Titre **un**\n\n")
            append("- [x] Fait\n")
            append("  - Sous-élément\n")
            append("- [ ] À faire\n\n")
            append("1. Premier\n")
            append("2. Deuxième\n\n")
            append("> [!tip] Astuce\n")
            append("> Prendre **les sacs**\n\n")
            append("```kotlin\nval x = 1 < 2\n```\n\n")
            append("| Nom | Prix |\n")
            append("|:---|---:|\n")
            append("| Café {bg=green} | 3 € |\n\n")
            append("---")
        }
        val html = noteePaneSelectionHtml(note, 0, note.length)
        assertNotNull(html)
        assertTrue(html.contains("<h1"))
        assertTrue(html.contains("Titre <strong>un</strong></h1>"))
        assertTrue(html.contains("&#9745; Fait"))
        assertTrue(html.contains("&#9744; À faire"))
        assertTrue(html.contains("<ol"))
        assertTrue(html.contains("Premier</li>"))
        assertTrue(html.contains("border-left: 4px solid #74C579"))
        assertTrue(html.contains("Astuce"))
        assertTrue(html.contains("Prendre <strong>les sacs</strong>"))
        assertTrue(html.contains("<pre style="))
        assertTrue(html.contains("val x = 1 &lt; 2</code></pre>"))
        assertTrue(html.contains("<table"))
        assertTrue(html.contains("text-align: right;"))
        assertTrue(html.contains("background-color: #E9F6EA;")) // #74C579 blended at 16% over #FFFFFF
        assertTrue(html.contains("<hr style="))
    }

    @Test
    fun partialSingleBlockSliceOmitsBlockWrapperWhileFullSliceKeepsIt() {
        val title = "# Mon **grand** titre"
        val partialHtml = noteePaneTextSliceHtml(title, NoteePaneText.Title, 4, 9)
        assertNotNull(partialHtml)
        assertFalse(partialHtml.contains("<h1"))
        assertTrue(partialHtml.contains("<!--StartFragment--><strong>grand</strong><!--EndFragment-->"))

        val fullHtml = noteePaneTextSliceHtml(title, NoteePaneText.Title, 0, "Mon grand titre".length)
        assertNotNull(fullHtml)
        assertTrue(fullHtml.contains("<h1"))
        assertTrue(fullHtml.contains("Mon <strong>grand</strong> titre</h1>"))
    }

    @Test
    fun inlineRawSlicePreservesMarksLinksColorsAndVariables() {
        assertEquals("**tout**", noteeInlineRawSlice("**bonjour tout le monde**", 8, 12))
        assertEquals(":red[urgence]", noteeInlineRawSlice("Note :red[grande urgence] ici", 12, 19))
        assertEquals(
            "[lien](https://example.com)",
            noteeInlineRawSlice("Voir [mon lien](https://example.com) svp", 9, 13),
        )
        assertEquals(
            "**gras *italique***",
            noteeInlineRawSlice("Début **gras *italique*** fin", 6, 19),
        )
        assertEquals(
            "**\$budget €**",
            noteeInlineRawSlice("Total **\$budget €** ok", 6, 10) { NoteeShownValue("80", isChip = false) },
        )
        assertNull(noteePaneTextRawSlice("```\n**bold**\n```", NoteePaneText.Code, 0, 8))

        // Full-block Title and Quote copies preserve their block prefix; partial copies stay inline.
        assertEquals("# Mon titre", noteePaneTextRawSlice("# Mon titre", NoteePaneText.Title, 0, 9))
        assertEquals("## Sous-titre", noteePaneTextRawSlice("## Sous-titre", NoteePaneText.Title, 0, 10))
        assertEquals("titre", noteePaneTextRawSlice("# Mon titre", NoteePaneText.Title, 4, 9))
        assertEquals("> Citation", noteePaneTextRawSlice("> Citation", NoteePaneText.Quote, 0, 8))
    }

    @Test
    fun rawInlinePastePreservesStylesAndRefusesMultiBlockInTitle() {
        val (edit, caret) = assertNotNull(
            noteeRawInlinePasteEdit("Bonjour monde", 8, 8, "**super** "),
        )
        val result = "Bonjour monde".replaceRange(edit.start, edit.end, edit.text)
        assertEquals("Bonjour **super** monde", result)
        assertEquals(14, caret)

        // Pasting bold text inside an existing bold word keeps both clean and shows the exact text
        val (boldEdit, _) = assertNotNull(
            noteeRawInlinePasteEdit("**Bonjour monde**", 8, 8, "*très* "),
        )
        val boldResult = "**Bonjour monde**".replaceRange(boldEdit.start, boldEdit.end, boldEdit.text)
        val parsed = parseNoteeInline(boldResult)
        assertEquals("Bonjour *très* monde".replace("*", ""), parsed.text)
        assertTrue(parsed.spans.any { it is NoteeSpan.Italic })

        // Pasting a heading + paragraph inside a single-line Title is refused so the caller can split/insert blocks
        val refused = noteePaneRawPasteEditOf(
            note = "# Titre",
            start = 0,
            block = "# Titre",
            kind = NoteePaneText.Title,
            shownFrom = 5,
            shownTo = 5,
            rawInserted = "# Autre\n\nParagraphe",
        )
        assertNull(refused)
    }

    @Test
    fun rawInlinePasteAtStyleBoundaryLandsOutsidePrecedingStyle() {
        val (hlEdit, _) = assertNotNull(
            noteeRawInlinePasteEdit(":hl[29/12/2026]", 10, 10, "*Lyon*"),
        )
        assertEquals(
            ":hl[29/12/2026]*Lyon*",
            ":hl[29/12/2026]".replaceRange(hlEdit.start, hlEdit.end, hlEdit.text),
        )

        val (hl2Edit, _) = assertNotNull(
            noteeRawInlinePasteEdit(":hl[29/12/2026]", 10, 10, ":hl[26/12]"),
        )
        assertEquals(
            ":hl[29/12/2026]:hl[26/12]",
            ":hl[29/12/2026]".replaceRange(hl2Edit.start, hl2Edit.end, hl2Edit.text),
        )

        val (boldHlEdit, _) = assertNotNull(
            noteeRawInlinePasteEdit("**17:22**", 5, 5, ":hl[26/12]"),
        )
        assertEquals(
            "**17:22**:hl[26/12]",
            "**17:22**".replaceRange(boldHlEdit.start, boldHlEdit.end, boldHlEdit.text),
        )

        val (boldSpacedEdit, _) = assertNotNull(
            noteeRawInlinePasteEdit("**17:22**", 5, 5, " *Lyon*"),
        )
        assertEquals(
            "**17:22** *Lyon*",
            "**17:22**".replaceRange(boldSpacedEdit.start, boldSpacedEdit.end, boldSpacedEdit.text),
        )
    }
}
