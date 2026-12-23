package com.melanoxy.noteelus.core.notee.code.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// The spans the raw editor gets for each construct: what is coloured, and what stays plain
class NoteeEditorHighlightTest {

    private val colors = lightNoteeColors()
    private val theme = codeThemeOf(colors)
    private val syntax = theme.colors

    private fun spans(text: String) = highlightNotee(text, colors, theme)

    // The colour of the character at [at]: the last span that sets one
    private fun colourAt(text: String, at: Int): Color =
        spans(text).spanStyles.last { it.start <= at && at < it.end && it.item.color != Color.Unspecified }.item.color

    // The colour of [word] (its first occurrence at or after [after]), which must be one colour
    private fun colourOf(text: String, word: String, after: Int = 0): Color {
        val at = text.indexOf(word, after)
        assertTrue(at >= 0, "$word is in the text")
        val all = (at until at + word.length).map { colourAt(text, it) }.toSet()
        assertEquals(1, all.size, "$word is of one colour")
        return all.single()
    }

    @Test
    fun aFencedBlockHasABandItsKindInTheAccentAndItsTitleBold() {
        val text = "avant\n```graph-line Cours\nx: [1]\n```\naprès"
        val result = spans(text)
        val band = result.getStringAnnotations(EditorBandTag, 0, text.length).single()
        assertEquals(text.indexOf("```graph"), band.start)
        assertEquals(text.indexOf("\naprès"), band.end)
        assertEquals(colors.textMuted, colourAt(text, text.indexOf("```graph")))
        assertEquals(colors.textMuted, colourAt(text, text.lastIndexOf("```")))
        assertEquals(colors.accent, colourOf(text, "graph-line"))
        assertEquals(colors.text, colourOf(text, "Cours"))
        val title = result.spanStyles.last { it.start == text.indexOf("Cours") }
        assertEquals(FontWeight.Bold, title.item.fontWeight)
    }

    @Test
    fun aFenceNobodyClosesIsNoBand() {
        assertTrue(spans("```graph-line\nx: [1]").getStringAnnotations(EditorBandTag, 0, 30).isEmpty())
    }

    @Test
    fun aGraphTellsItsKeysItsNamesAndItsNumbers() {
        val text = "```graph-bar T\nx: meteo.hourly.time\ny : [8, 12.5, -3]\nY: courses.total\ny2: 4\n```"
        assertEquals(syntax.attrName, colourOf(text, "x:"))
        assertEquals(syntax.attrName, colourOf(text, "y :"))
        assertEquals(syntax.attrName, colourOf(text, "Y:"))
        assertEquals(syntax.declaration, colourOf(text, "meteo.hourly.time"))
        assertEquals(syntax.declaration, colourOf(text, "courses.total"))
        assertEquals(syntax.attrValue, colourOf(text, "8"))
        assertEquals(syntax.attrValue, colourOf(text, "12.5"))
        assertEquals(syntax.attrValue, colourOf(text, "-3"))
        // A digit inside a name is no number
        assertNotEquals(syntax.attrValue, colourOf(text, "y2"))
    }

    @Test
    fun anApiTellsItsMethodAddressHeadersAndKeys() {
        val text = "```api meteo\nGET https://api.x.org/v1/{{k}}?q=\${ville}\nAuthorization: Bearer {{github}}\n```"
        assertEquals(syntax.keyword, colourOf(text, "GET"))
        assertEquals(syntax.source, colourOf(text, "https://api.x.org/v1/"))
        assertEquals(syntax.type, colourOf(text, "{{k}}"))
        assertEquals(syntax.declaration, colourOf(text, "\${ville}"))
        assertEquals(syntax.attrName, colourOf(text, "Authorization:"))
        assertEquals(syntax.type, colourOf(text, "{{github}}"))
        assertEquals(syntax.plain, colourOf(text, "Bearer"))
    }

    @Test
    fun aCodeBlockOfALanguageHasTheBandAndPlainCode() {
        val text = "```kotlin\nval x = 1\n```"
        assertEquals(colors.accent, colourOf(text, "kotlin"))
        assertEquals(syntax.plain, colourOf(text, "val x = 1"))
        assertEquals(1, spans(text).getStringAnnotations(EditorBandTag, 0, text.length).size)
    }

    @Test
    fun aVarLineTellsDirectiveLabelNameAndValue() {
        val text = "::var-edit-num[Budget]{budget=80 unit=\"€\" min=3}"
        assertEquals(syntax.type, colourOf(text, "::var-edit-num"))
        assertEquals(syntax.plain, colourOf(text, "Budget"))
        assertEquals(syntax.declaration, colourOf(text, "budget"))
        assertEquals(syntax.attrValue, colourOf(text, "80"))
        assertEquals(syntax.attrName, colourOf(text, "unit"))
        assertEquals(syntax.string, colourOf(text, "\"€\""))
        assertEquals(syntax.attrValue, colourOf(text, "3", text.indexOf("min=")))
    }

    @Test
    fun aNoteLineGreysItsUuid() {
        val uuid = "0a1b2c3d-4e5f-6789-abcd-ef0123456789"
        val text = "::note[Annuel]{annuel=$uuid}"
        assertEquals(syntax.declaration, colourOf(text, "annuel", text.indexOf("{")))
        assertEquals(colors.textMuted, colourOf(text, uuid))
        assertEquals(syntax.plain, colourOf(text, "Annuel"))
    }

    @Test
    fun aTableCaptionItsPipesAndItsDelimiterRow() {
        val text = "Table : Courses (€) {sort=total}\n| Quoi | Prix 12 |\n|---|:-:|\n| lait | 3 |"
        assertEquals(syntax.type, colourOf(text, "Table :"))
        assertEquals(syntax.tag, colourOf(text, "|", text.indexOf("\n|") + 1))
        assertEquals(syntax.plain, colourOf(text, "12"))
        assertEquals(colors.textMuted, colourOf(text, "|---|:-:|"))
    }

    @Test
    fun aCalloutMarkerAndADetailsLine() {
        val text = "> [!WARNING]+ Attention\n> du texte\n:::details[Plus]{open}\n:::"
        assertEquals(syntax.tag, colourOf(text, ">"))
        assertEquals(syntax.keyword, colourOf(text, "[!WARNING]+"))
        assertEquals(syntax.type, colourOf(text, ":::details"))
        assertEquals(syntax.plain, colourOf(text, "Plus"))
        assertEquals(syntax.attrName, colourOf(text, "open"))
        assertEquals(syntax.type, colourOf(text, ":::", text.lastIndexOf(":::")))
    }

    @Test
    fun valuesAreColouredAsTheyWereAndInlineCodeIsLeftAlone() {
        val text = "a \$prix et \${a + 2} puis `\$non`"
        assertEquals(syntax.declaration, colourOf(text, "\$prix"))
        assertEquals(syntax.declaration, colourOf(text, "a", text.indexOf("{")))
        assertEquals(syntax.plain, colourOf(text, "\$non"))
    }

    // The three faults of the owner's screenshot
    @Test
    fun aGraphBlockIsNotPlainText() {
        val text = "```graph-line\nx: [1, 2]\ny: [3, 4]\n```"
        assertNotEquals(syntax.plain, colourOf(text, "x:"))
        assertEquals(1, spans(text).getStringAnnotations(EditorBandTag, 0, text.length).size)
    }

    @Test
    fun theDigitsOfAnAttachmentsNameAreNotPickedOut() {
        val text = "![reçu](0a1b2c3d-4e5f-6789-abcd-ef0123456789.jpg)"
        assertEquals(colors.textMuted, colourOf(text, "0a1b2c3d-4e5f-6789-abcd-ef0123456789.jpg"))
    }

    @Test
    fun anAddressOnALongWrappedLineIsColouredAsTheFirstOne() {
        val text = "voir https://exemple.org/a et, bien plus loin dans une très longue ligne qui passe à la ligne, " +
            "aussi https://exemple.org/b/c?d=1 fin."
        assertEquals(syntax.source, colourOf(text, "https://exemple.org/a"))
        assertEquals(syntax.source, colourOf(text, "https://exemple.org/b/c?d=1"))
        assertEquals(syntax.plain, colourOf(text, "fin."))
    }

    @Test
    fun aNumberInProseIsNoNumber() {
        val text = "il y a 12 pommes à 3,50 € en 2026"
        for (n in listOf("12", "3,50", "2026")) assertEquals(syntax.plain, colourOf(text, n))
    }

    @Test
    fun mapBlockHighlightsHeaderAttrsYamlKeysValuesAndMarkdownInline() {
        val text = """
            Texte **gras**, *italique*, ~~barré~~ et [guide](https://japan.travel).
            ```map-3d Japon 2026 {style=dots color=coral}
            - Tokyo
              date: 2026-04-02
              mode: flight
              coords: 35.6762, 139.6503
              pays: JP
              ![Shibuya](0a1b2c3d-4e5f-6789-abcd-ef0123456789.jpg)
            ```
        """.trimIndent()

        // Calm Markdown inline markers are muted; label/url use url tint
        assertEquals(colors.textMuted, colourOf(text, "**"))
        assertEquals(syntax.plain, colourOf(text, "gras"))
        assertEquals(colors.textMuted, colourOf(text, "~~"))
        assertEquals(syntax.source, colourOf(text, "guide"))
        assertEquals(syntax.source, colourOf(text, "https://japan.travel"))

        // Fence header separates bold title and colored {attrs}
        assertEquals(colors.accent, colourOf(text, "map-3d"))
        assertEquals(colors.text, colourOf(text, "Japon 2026"))
        assertEquals(syntax.attrName, colourOf(text, "style"))
        assertEquals(syntax.attrName, colourOf(text, "color"))

        // Light YAML map step fields
        assertEquals(syntax.tag, colourOf(text, "-", text.indexOf("- Tokyo")))
        assertEquals(colors.text, colourOf(text, "Tokyo"))
        assertEquals(syntax.attrName, colourOf(text, "date:"))
        assertEquals(syntax.attrValue, colourOf(text, "2026-04-02"))
        assertEquals(syntax.attrName, colourOf(text, "mode:"))
        assertEquals(syntax.keyword, colourOf(text, "flight"))
        assertEquals(syntax.attrName, colourOf(text, "coords:"))
        assertEquals(colors.textMuted, colourOf(text, "35.6762, 139.6503"))
        assertEquals(syntax.attrName, colourOf(text, "pays:"))
        assertEquals(syntax.string, colourOf(text, "JP"))
        assertEquals(colors.textMuted, colourOf(text, "0a1b2c3d-4e5f-6789-abcd-ef0123456789.jpg"))
    }
}
