package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.TestZipEntry
import com.melanoxy.noteelus.testing.core.readFixtureResource
import com.melanoxy.noteelus.testing.core.zipFromEntries
import com.melanoxy.noteelus.testing.core.zipResourceFolder
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ImportOdtTest {

    @Test
    fun madeOdtFixtureMatchesHandDerivedTextTitlePicturesAndLosses() {
        val zipBytes = zipResourceFolder("/import/made/odt", mimetypeFirstStored = true)
        val outcome = readImportedFile(zipBytes, "made.odt")
        val doc = assertIs<ImportedNote>(outcome).document

        assertEquals("Réunion de novembre", doc.title)
        assertEquals(1, doc.pictures.size)
        assertEquals("plan.png", doc.pictures[0].name)
        assertContentEquals(readFixtureResource("/import/made/odt/Pictures/plan.png"), doc.pictures[0].bytes)

        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            mapOf(
                ImportLoss.Colours to 1,
                ImportLoss.MergedCells to 1,
                ImportLoss.LinksNotKept to 1,
                ImportLoss.Footnotes to 1,
                ImportLoss.Comments to 1,
                ImportLoss.TrackedChanges to 1,
                ImportLoss.TextBoxes to 1,
                ImportLoss.Formulas to 1,
                ImportLoss.HeadersAndFooters to 2,
            ),
            rendered.losses,
        )

        val expectedText = listOf(
            "# Compte rendu de réunion",
            "# Ordre du jour",
            "Bonjour **à tous** et *bienvenue*, :u[souligné], ~~barré~~, :hl[surligné], :blue[bleu] puis violet. Deux espaces, une tabulation\net un saut de ligne.",
            "Voir [le site](https://example.com/site), l’ordre du jour ou info@example.org.",
            "- Point un\n  - Détail du point un\n- Point deux",
            "1. Première étape\n2. Deuxième étape",
            "## Budget",
            "| Poste | Montant | Note |\n| --- | ---: | --- |\n| Salle \\| traiteur | \\=120 | payé en deux fois |\n| Deux colonnes |  | à voir |\n| Vide ensuite |  |  |",
            "Un plan :",
            "![Plan de la salle](pic0.png)",
            "Une note, un commentaire et une modification.",
            "> « Une citation de la réunion. »",
            "```\nnpm install\nnpm run build\n```",
            "Du code en ligne : `x = 1`.",
            "---",
            "Avant la boîte, après la boîte.",
            "Un paragraphe dans une section.",
            "Fin de page",
        ).joinToString("\n\n")
        assertEquals(expectedText, rendered.text)
    }

    @Test
    fun odtEdgeCasesBinaryDataRemoteImageObjectPreviewHiddenTextAndPageBreak() {
        val png1x1 = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val b64 = Base64.getEncoder().encodeToString(png1x1)
        val contentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content
              xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
              xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
              xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
              xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
              xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
              xmlns:xlink="http://www.w3.org/1999/xlink"
              xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
              xmlns:math="http://www.w3.org/1998/Math/MathML">
              <office:font-face-decls>
                <style:font-face style:name="CustomMono" svg:font-family="CustomMono" style:font-family-generic="modern"/>
              </office:font-face-decls>
              <office:automatic-styles>
                <style:style style:name="Hidden" style:family="text"><style:text-properties text:display="none"/></style:style>
                <style:style style:name="MonoSpan" style:family="text"><style:text-properties style:font-name="CustomMono"/></style:style>
                <style:style style:name="BreakBefore" style:family="paragraph"><style:paragraph-properties fo:break-before="page"/></style:style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:p>Visible <text:span text:style-name="Hidden">caché</text:span><text:span text:style-name="MonoSpan">cmd</text:span></text:p>
                <text:p><draw:frame><draw:image><office:binary-data>$b64</office:binary-data></draw:image><svg:desc>Binaire</svg:desc></draw:frame></text:p>
                <text:p><draw:frame><draw:image xlink:href="https://example.org/pic.png"/><svg:title>Distant</svg:title></draw:frame></text:p>
                <text:p><draw:frame><draw:object><math:math/></draw:object><draw:image xlink:href="https://ignored-preview"/></draw:frame></text:p>
                <text:p><draw:g/></text:p>
                <text:p text:style-name="BreakBefore">Deuxième page</text:p>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent().encodeToByteArray()

        val bytes = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", contentXml),
            )
        )
        val doc = assertIs<ImportedNote>(readImportedFile(bytes, "edge.odt")).document
        assertEquals(1, doc.pictures.size)
        assertContentEquals(png1x1, doc.pictures[0].bytes)

        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            mapOf(
                ImportLoss.RemotePictures to 1,
                ImportLoss.Formulas to 1,
                ImportLoss.Drawings to 1,
                ImportLoss.PageLayout to 1,
            ),
            rendered.losses,
        )
        assertEquals(
            listOf(
                "Visible `cmd`",
                "![Binaire](pic0.png)",
                "[Distant](https://example.org/pic.png)",
                "Deuxième page",
            ).joinToString("\n\n"),
            rendered.text,
        )
    }

    @Test
    fun emptyOdtIsEmptyAndSpreadsheetOdtIsUnreadable() {
        val emptyContent = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
              <office:body><office:text><text:p>   </text:p></office:text></office:body>
            </office:document-content>
        """.trimIndent().encodeToByteArray()

        val emptyOdt = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", emptyContent),
            )
        )
        assertEquals(ImportRefusal.Empty, assertIs<ImportRefused>(readImportedFile(emptyOdt, "empty.odt")).why)

        val odsZip = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.spreadsheet".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", emptyContent),
            )
        )
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(odsZip, "calc.odt")).why)
    }

    @Test
    fun indentedParagraphsInInchesCentimetresOrPointsBecomeQuotesOnlyWhenSymmetricAndAtLeast400Twips() {
        val content = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
              xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
              xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
              xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
              <office:automatic-styles>
                <style:style style:name="QuoteCm" style:family="paragraph">
                  <style:paragraph-properties fo:margin-left="1.2cm" fo:margin-right="34pt"/>
                </style:style>
                <style:style style:name="ChildPlain" style:family="paragraph" style:parent-style-name="QuoteCm">
                  <style:paragraph-properties fo:margin-right="0in"/>
                </style:style>
                <style:style style:name="Asymmetric" style:family="paragraph">
                  <style:paragraph-properties fo:margin-left="1in" fo:margin-right="0.5in"/>
                </style:style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:p text:style-name="QuoteCm">En retrait des deux côtés.</text:p>
                <text:p text:style-name="ChildPlain">Revenu à zéro à droite.</text:p>
                <text:p text:style-name="Asymmetric">Marge gauche trop différente.</text:p>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent().encodeToByteArray()

        val odt = zipFromEntries(
            listOf(
                TestZipEntry("mimetype", "application/vnd.oasis.opendocument.text".encodeToByteArray(), stored = true),
                TestZipEntry("content.xml", content),
            )
        )
        val doc = assertIs<ImportedNote>(readImportedFile(odt, "indents.odt")).document
        assertEquals(
            "> En retrait des deux côtés.\n\nRevenu à zéro à droite.\n\nMarge gauche trop différente.",
            doc.text { "p$it.png" },
        )
    }
}
