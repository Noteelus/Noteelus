package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NoteeHtmlImportTest {

    @Test
    fun convertsSingleHeadingWithDualInlineAndBlockPayload() {
        val html = "<html><body><!--StartFragment--><h1>Billet <strong>retour</strong></h1><!--EndFragment--></body></html>"
        val payload = htmlToNoteeClipboardPayload(html, "Billet retour")
        assertNotNull(payload)
        assertEquals("# Billet **retour**", payload.blockRaw)
        assertEquals("Billet **retour**", payload.inlineRaw)
    }

    @Test
    fun handlesGoogleDocsNormalWeightBoldWrapper() {
        val html = """
            <b style="font-weight:normal;" id="docs-internal-guid-123">
              <p><span style="font-weight:400;">Texte normal </span><span style="font-weight:700;">en gras</span><span style="font-style:italic;"> et italique</span></p>
            </b>
        """.trimIndent()
        val payload = htmlToNoteeClipboardPayload(html, "Texte normal en gras et italique")
        assertNotNull(payload)
        assertEquals("Texte normal **en gras** *et italique*", payload.inlineRaw)
        assertNull(payload.blockRaw)
    }

    @Test
    fun convertsLinksUnderlineStrikeCodeListsQuotesAndEntities() {
        val html = """
            <h2>Plan &amp; détails</h2>
            <blockquote>Note importante</blockquote>
            <ul>
              <li>Voir <a href="https://example.com">le site</a></li>
              <li>Texte <u>souligné</u>, <s>barré</s> et <code>code()</code></li>
            </ul>
        """.trimIndent()
        val payload = htmlToNoteeClipboardPayload(html, "Plan & détails\nNote importante\nVoir le site\nTexte souligné, barré et code()")
        assertNotNull(payload)
        val raw = payload.blockRaw
        assertNotNull(raw)
        assertEquals(
            """
                ## Plan & détails

                > Note importante

                - Voir [le site](https://example.com)
                - Texte :u[souligné], ~~barré~~ et `code()`
            """.trimIndent(),
            raw,
        )
    }

    @Test
    fun ignoresPlainHtmlAndNoteelusEmbeddedHtml() {
        assertNull(htmlToNoteeClipboardPayload("<p>Hello world</p>", "Hello world"))
        assertNull(
            htmlToNoteeClipboardPayload(
                "<b>Hello</b><!--noteelus-v1:aT0qKkhlbGxvKio=-->",
                "Hello",
            )
        )
    }
}
