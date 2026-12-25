package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoteToHtmlTest {

    @Test
    fun rendersInlineNoteeAndMarkdownStylesWithoutRawTokens() {
        val content = "Texte **gras**, *italique*, ***les deux***, ~~barré~~, :u[souligné], :hl[fluo], " +
            ":red[rouge], :green[vert], :blue[bleu], :c-12ab34[perso], `code`, " +
            "[Noteelus](https://noteelus.github.io), https://example.com, -> suite, \\*literal\\*."
        val html = noteToGoogleDocHtml("Styles", content)

        assertTrue(html.contains("<body>\n"))
        assertTrue(html.contains("<strong>gras</strong>"))
        assertTrue(html.contains("<em>italique</em>"))
        assertTrue(html.contains("<strong><em>les deux</em></strong>"))
        assertTrue(html.contains("<s>barré</s>"))
        assertTrue(html.contains("<u>souligné</u>"))
        assertTrue(html.contains("background-color: #FFF499"))
        assertFalse(html.contains("<mark>"))
        assertTrue(html.contains("color: #EA312C;\">rouge</span>"))
        assertTrue(html.contains("color: #74C579;\">vert</span>"))
        assertTrue(html.contains("color: #1985F6;\">bleu</span>"))
        assertTrue(html.contains("color: #12AB34;\">perso</span>"))
        assertTrue(html.contains(">code</code>"))
        assertTrue(html.contains("<a href=\"https://noteelus.github.io\""))
        assertTrue(html.contains("<a href=\"https://example.com\""))
        assertTrue(html.contains("→ suite"))
        assertTrue(html.contains("*literal*"))

        assertFalse(html.contains("**"))
        assertFalse(html.contains("~~"))
        assertFalse(html.contains(":u["))
        assertFalse(html.contains(":hl["))
        assertFalse(html.contains(":red["))
        assertFalse(html.contains(":green["))
        assertFalse(html.contains(":blue["))
        assertFalse(html.contains(":c-12ab34["))
    }

    @Test
    fun evaluatesDirectivesVariablesFormulasAndLinkedNotes() {
        val otherUuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
        val otherBlocks = parseNoteeBlocksUnprobed("::var-num[Bonus]{bonus=25}\n")
        val content = """
            ::notee{v=1}
            ::var-num[Budget]{budget=80}
            ::var-ro-num[Reste]{reste=${'$'}{budget - 30}}
            ::var-bool[Validé]{valide=true}
            ::var-hide[Secret]{secret=topsecret}
            ::note[Budget annexe]{annexe=$otherUuid}

            Il reste ${'$'}reste € (total ${'$'}{budget + annexe.bonus} €).
        """.trimIndent()

        val html = noteToGoogleDocHtml(
            title = "Projet",
            content = content,
            linkedOf = { link ->
                if (link.uuid == otherUuid) {
                    NoteeLinked.Found(
                        noteId = 99L,
                        title = "Note liée",
                        isTrashed = false,
                        values = noteeLinkedValuesOf(otherBlocks, link.name),
                    )
                } else {
                    NoteeLinked.Absent
                }
            },
        )

        assertFalse(html.contains("::notee"))
        assertFalse(html.contains("::var"))
        assertFalse(html.contains("::note"))
        assertFalse(html.contains(otherUuid))
        assertFalse(html.contains("topsecret"))
        assertFalse(html.contains("\$reste"))
        assertFalse(html.contains("\${budget"))

        assertTrue(html.contains("Budget"))
        assertTrue(html.contains("80"))
        assertTrue(html.contains("Reste"))
        assertTrue(html.contains("50"))
        assertTrue(html.contains("&#9745;"))
        assertTrue(html.contains("Note liée"))
        assertTrue(html.contains("Il reste 50 € (total 105 €)."))
    }

    @Test
    fun rendersTablesImmediatelyAfterParagraphWithFormulasCaptionColorsAndEmbeds() {
        val storedFile = "11111111-2222-3333-4444-555555555555.pdf"
        val content = """
            Intro juste avant le tableau.
            Table: Dépenses
            | Poste | Prix | Fait | Pièce |
            |:---|---:|:---:|:---|
            | Train {bg=green} | 40 | [x] | ![Billet]($storedFile) |
            | Hôtel | 60 | [ ] | |
            | Total | =sum(dépenses.prix) | | |
        """.trimIndent()

        val html = noteToGoogleDocHtml(
            title = "Voyage",
            content = content,
            attachmentDisplayNames = mapOf(storedFile to "billet_sncf.pdf"),
            attachmentUrls = mapOf(storedFile to "https://drive.google.com/file/d/abc123def456/view?usp=sharing"),
        )

        assertTrue(html.contains("Intro juste avant le tableau."))
        val captionIdx = html.indexOf("Dépenses")
        val tableIdx = html.indexOf("<table")
        assertTrue(captionIdx in 0 until tableIdx, "Caption must appear before table")
        assertFalse(html.contains("<caption"))
        assertTrue(html.contains("text-align: right;"))
        assertTrue(html.contains("background-color: #E9F6EA;")) // #74C579 at 16% over white
        assertTrue(html.contains(">100<"))
        assertFalse(html.contains("=sum("))
        assertTrue(html.contains("&#9745;"))
        assertTrue(html.contains("&#9744;"))
        assertTrue(html.contains("billet_sncf.pdf"))
        assertTrue(html.contains("https://drive.google.com/file/d/abc123def456/view?usp=sharing"))
        assertFalse(html.contains(storedFile))
        assertFalse(html.contains("{bg=green}"))
    }

    @Test
    fun rendersNestedMixedListsAndTaskLists() {
        val content = """
            - Parent
              3. Sous-un
              4. Sous-deux
            - [x] Terminé
            - [ ] À faire
        """.trimIndent()

        val html = noteToGoogleDocHtml("Listes", content)
        assertTrue(html.contains("<ul"))
        assertTrue(html.contains("<ol start=\"3\""))
        assertTrue(html.contains("list-style-type: none;"))
        assertTrue(html.contains("&#9745;"))
        assertTrue(html.contains("&#9744;"))
        assertTrue(html.contains("Terminé"))
        assertTrue(html.contains("À faire"))
        assertFalse(html.contains("[x]"))
        assertFalse(html.contains("[ ]"))
    }

    @Test
    fun rendersCalloutsAndBlockquotesAsGoogleDocsStyledTables() {
        val content = """
            > [!tip]+ Astuce **utile**
            > Prendre :hl[les billets].

            > Simple citation *avec style*.
        """.trimIndent()

        val html = noteToGoogleDocHtml("Citations", content)
        assertFalse(html.contains("[!tip]"))
        assertTrue(html.contains("border-left: 3.5pt solid #74C579;"))
        assertTrue(html.contains("Astuce <strong>utile</strong>"))
        assertTrue(html.contains("background-color: #FFF499;"))
        assertTrue(html.contains("border-left: 3pt solid #CBD2D9;"))
        assertTrue(html.contains("Simple citation <em>avec style</em>."))
        assertFalse(html.contains("<blockquote"))
    }

    @Test
    fun rendersDetailsAndWebClipContainersWithoutRawMarkers() {
        val content = """
            :::details[Détails **importants**]
            Contenu caché dans :red[une section].
            :::

            :::webclip[Article exemple]{url="https://example.org/post" domain="example.org" excerpt="Un résumé."}
            Note perso.
            :::
        """.trimIndent()

        val html = noteToGoogleDocHtml("Sections", content)
        assertFalse(html.contains(":::"))
        assertFalse(html.contains(":red["))
        assertTrue(html.contains("Détails <strong>importants</strong>"))
        assertTrue(html.contains("color: #EA312C;\">une section</span>"))
        assertTrue(html.contains("<a href=\"https://example.org/post\""))
        assertTrue(html.contains("Article exemple"))
        assertTrue(html.contains("example.org"))
        assertTrue(html.contains("Un résumé."))
        assertTrue(html.contains("Note perso."))
    }

    @Test
    fun rendersCodeMapGraphBoardAndOmitsApiFence() {
        val photoUuid = "22222222-3333-4444-5555-666666666666.jpg"
        val boardImgUuid = "33333333-4444-5555-6666-666666666666.png"
        val cardUuid = "44444444-5555-6666-7777-888888888888"
        val content = """
            ```kotlin
            val a = 1 < 2
            ```

            ```map-2d Japon {style=dots}
            - Kyoto
              date: 2026-04-07
              mode: land
              coords: 35.0116, 135.7681
              Fushimi Inari au lever du jour.
              ![Torii]($photoUuid)
            ```

            ```graph-pie Répartition
            x: ["Transport", "Hôtel"]
            y: [100, 300]
            ```

            ```board Idées {file=55555555-6666-7777-8888-999999999999.noteeboard}
            - [t1] Première idée
            - @note[Fiche]($cardUuid)
            - ![Croquis]($boardImgUuid)
            ```

            ```api meteo
            GET https://api.example.com/secret
            ```
        """.trimIndent()

        val html = noteToGoogleDocHtml(
            title = "Blocs",
            content = content,
            attachmentDisplayNames = mapOf(
                photoUuid to "torii.jpg",
                boardImgUuid to "croquis.png",
            ),
            attachmentUrls = mapOf(
                photoUuid to "https://drive.google.com/file/d/photo123456/view?usp=sharing",
                boardImgUuid to "https://drive.google.com/file/d/board123456/view?usp=sharing",
            ),
        )

        // Regular code block
        assertTrue(html.contains("KOTLIN"))
        assertTrue(html.contains("val a = 1 &lt; 2"))
        assertTrue(html.contains("<pre style="))

        // Map block
        assertTrue(html.contains("Japon"))
        assertTrue(html.contains("Kyoto"))
        assertTrue(html.contains("2026-04-07"))
        assertTrue(html.contains("Fushimi Inari au lever du jour."))
        assertTrue(html.contains("torii.jpg"))
        assertFalse(html.contains("coords:"))
        assertFalse(html.contains(photoUuid))

        // Graph block
        assertTrue(html.contains("Répartition"))
        assertTrue(html.contains("Transport"))
        assertTrue(html.contains("25%"))
        assertTrue(html.contains("75%"))
        assertFalse(html.contains("x: ["))
        assertFalse(html.contains("y: ["))

        // Board block
        assertTrue(html.contains("Idées"))
        assertTrue(html.contains("Première idée"))
        assertTrue(html.contains("Fiche"))
        assertTrue(html.contains("croquis.png"))
        assertFalse(html.contains("[t1]"))
        assertFalse(html.contains(cardUuid))
        assertFalse(html.contains(boardImgUuid))

        // API fence omitted
        assertFalse(html.contains("api.example.com/secret"))
    }

    @Test
    fun rendersInlineImagesGalleriesAndClickableAttachmentFallbacks() {
        val img1 = "11111111-aaaa-bbbb-cccc-000000000001.png"
        val img2 = "11111111-aaaa-bbbb-cccc-000000000002.png"
        val docFile = "11111111-aaaa-bbbb-cccc-000000000003.pdf"
        val content = """
            ![Vue]($img1){w=60% align=center}

            ![Un]($img1) ![Deux]($img2)

            ![Contrat]($docFile)
        """.trimIndent()

        val html = noteToGoogleDocHtml(
            title = "Médias",
            content = content,
            attachmentDisplayNames = mapOf(
                img1 to "vue.png",
                img2 to "detail.png",
                docFile to "contrat.pdf",
            ),
            attachmentUrls = mapOf(
                img1 to "https://drive.google.com/file/d/fileimg1000/view?usp=sharing",
                img2 to "https://drive.google.com/file/d/fileimg2000/view?usp=sharing",
                docFile to "https://drive.google.com/file/d/filedoc3000/view?usp=sharing",
            ),
            inlineImages = mapOf(
                img1 to GoogleDocInlineImage("image/png", "iVBORw0KGgo="),
                img2 to GoogleDocInlineImage("image/png", "iVBORw0KGgo="),
            ),
        )

        assertTrue(html.contains("text-align: center;"))
        assertTrue(html.contains("width: 60%;"))
        assertTrue(html.contains("src=\"data:image/png;base64,iVBORw0KGgo=\""))
        assertTrue(html.contains("width: 50%; vertical-align: top;"))
        assertTrue(html.contains("contrat.pdf"))
        assertTrue(html.contains("https://drive.google.com/file/d/filedoc3000/view?usp=sharing"))
        assertFalse(html.contains(img1))
        assertFalse(html.contains(img2))
        assertFalse(html.contains(docFile))
        assertFalse(html.contains("{w=60%"))
    }

    @Test
    fun deduplicatesTitleWhenFirstSignificantHeadingMatches() {
        val withMatching = noteToGoogleDocHtml(
            title = "Mon Titre",
            content = "::notee{v=1}\n\n# Mon **Titre**\n\nSuite.",
        )
        assertEquals(1, Regex("<h1\\b").findAll(withMatching).count())
        assertTrue(withMatching.contains("Mon <strong>Titre</strong></h1>"))

        val withoutMatching = noteToGoogleDocHtml(
            title = "Mon Titre",
            content = "# Autre titre\n\nSuite.",
        )
        assertEquals(2, Regex("<h1\\b").findAll(withoutMatching).count())
    }
}
