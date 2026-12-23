package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.testing.core.TestZipEntry
import com.melanoxy.noteelus.testing.core.readFixtureResource
import com.melanoxy.noteelus.testing.core.zipFromEntries
import com.melanoxy.noteelus.testing.core.zipResourceFolder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ImportDocxTest {

    private val minimalDocxTypes = """
        <?xml version="1.0" encoding="UTF-8"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="xml" ContentType="application/xml"/>
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        </Types>
    """.trimIndent().encodeToByteArray()

    private val minimalRootRels = """
        <?xml version="1.0" encoding="UTF-8"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>
    """.trimIndent().encodeToByteArray()

    @Test
    fun madeDocxFixtureMatchesHandDerivedTextTitlePicturesAndLosses() {
        val zipBytes = zipResourceFolder("/import/made/docx")
        val outcome = readImportedFile(zipBytes, "made.docx")
        val doc = assertIs<ImportedNote>(outcome).document

        assertEquals("Réunion de novembre", doc.title)
        assertEquals(1, doc.pictures.size)
        assertEquals("image1.png", doc.pictures[0].name)
        assertContentEquals(readFixtureResource("/import/made/docx/word/media/image1.png"), doc.pictures[0].bytes)

        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            mapOf(
                ImportLoss.Colours to 1,
                ImportLoss.MergedCells to 1,
                ImportLoss.Footnotes to 1,
                ImportLoss.Comments to 1,
                ImportLoss.TrackedChanges to 2,
                ImportLoss.TextBoxes to 1,
                ImportLoss.Formulas to 1,
                ImportLoss.PageLayout to 1,
                ImportLoss.HeadersAndFooters to 2,
            ),
            rendered.losses,
        )

        val expectedText = listOf(
            "# Compte rendu de réunion",
            "# Ordre du jour",
            "Bonjour **à tous** et *bienvenue*, pas gras, :u[souligné], ~~barré~~, :hl[surligné], :red[rouge] et :green[vert] puis orange.",
            "Voir [le site](https://example.com/site) ou [ce champ](https://example.com/champ), et l’ordre du jour.",
            "- Point un\n  - Détail du point un\n- Point deux",
            "3. Première étape\n4. Deuxième étape",
            "- [x] Envoyer le compte rendu\n- [ ] Réserver la salle",
            "## Budget",
            "| Poste | Montant | État |\n| --- | ---: | :---: |\n| Salle \\| traiteur | \\=120 | payé en deux fois |\n| Deux colonnes |  | à voir |",
            "Un plan, deux fois dans le fichier mais une seule dans le texte :",
            "![Plan de la salle](pic0.png)",
            "Une note de bas de page, un commentaire sur ces mots et des modifications : texte ajouté.",
            "> « Une citation de la réunion. »",
            "```\nnpm install\nnpm run build\n```",
            "Du code en ligne : `x = 1`.",
            "---",
            "Avant la boîte, après la boîte.",
            "Fin de page",
            "Début de la page suivante\naprès un saut de ligne et une tabulation.",
        ).joinToString("\n\n")
        assertEquals(expectedText, rendered.text)
    }

    @Test
    fun docxEdgeCasesStylesCyclesSpecialInlineElementsAndLosses() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:v="urn:schemas-microsoft-com:vml"
                        xmlns:o="urn:schemas-microsoft-com:office:office"
                        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="CycleA"/></w:pPr>
                  <w:r><w:rPr><w:rStyle w:val="StrongChar"/></w:rPr><w:t>Precedence </w:t></w:r>
                  <w:r><w:t>cou</w:t><w:softHyphen/><w:t>pure </w:t><w:noBreakHyphen/><w:sym w:char="20AC"/><w:t> </w:t></w:r>
                  <w:fldSimple w:instr=' HYPERLINK "https://example.org/simple" '><w:r><w:t>simple</w:t></w:r></w:fldSimple>
                </w:p>
                <w:p><w:r><w:pict><v:rect o:hr="t"/></w:pict></w:r></w:p>
                <w:p>
                  <w:r><w:drawing><wp:inline><a:graphic><a:graphicData><a:blip r:link="rIdExt"/></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>
                  <w:r><w:drawing><wp:inline><wp:docPr id="1" name="Shape"/></wp:inline></w:drawing></w:r>
                  <w:r><w:object/></w:r>
                </w:p>
                <w:sectPr><w:cols w:num="2"/></w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent().encodeToByteArray()

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:styleId="CycleA"><w:basedOn w:val="CycleB"/></w:style>
              <w:style w:type="paragraph" w:styleId="CycleB"><w:basedOn w:val="CycleA"/><w:rPr><w:i/></w:rPr></w:style>
              <w:style w:type="character" w:styleId="StrongChar"><w:rPr><w:b/><w:i w:val="0"/></w:rPr></w:style>
            </w:styles>
        """.trimIndent().encodeToByteArray()

        val docRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdExt" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="https://example.org/x.png" TargetMode="External"/>
            </Relationships>
        """.trimIndent().encodeToByteArray()

        val bytes = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", minimalDocxTypes),
                TestZipEntry("_rels/.rels", minimalRootRels),
                TestZipEntry("word/document.xml", docXml),
                TestZipEntry("word/styles.xml", stylesXml),
                TestZipEntry("word/_rels/document.xml.rels", docRels),
            )
        )
        val doc = assertIs<ImportedNote>(readImportedFile(bytes, "edges.docx")).document
        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            "**Precedence** *coupure -€* [*simple*](https://example.org/simple)\n\n---",
            rendered.text,
        )
        assertEquals(
            mapOf(
                ImportLoss.PicturesNotKept to 1,
                ImportLoss.Drawings to 2,
                ImportLoss.PageLayout to 1,
            ),
            rendered.losses,
        )
    }

    @Test
    fun emptyDocxIsRefusedAsEmptyAndSpreadsheetmlAsUnreadable() {
        val emptyDocXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body><w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>secret</w:t></w:r></w:p></w:body>
            </w:document>
        """.trimIndent().encodeToByteArray()
        val emptyZip = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", minimalDocxTypes),
                TestZipEntry("_rels/.rels", minimalRootRels),
                TestZipEntry("word/document.xml", emptyDocXml),
            )
        )
        assertEquals(ImportRefusal.Empty, assertIs<ImportRefused>(readImportedFile(emptyZip, "empty.docx")).why)

        val xlsxTypes = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            </Types>
        """.trimIndent().encodeToByteArray()
        val xlsxLike = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", xlsxTypes),
                TestZipEntry("_rels/.rels", minimalRootRels),
                TestZipEntry("word/document.xml", emptyDocXml),
            )
        )
        assertEquals(ImportRefusal.Unreadable, assertIs<ImportRefused>(readImportedFile(xlsxLike, "sheet.docx")).why)
    }

    @Test
    fun docxOverThreeHundredPicturesAreCutShort() {
        val png1x1 = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val blips = (1..302).joinToString("") {
            """<w:p><w:r><w:drawing><wp:inline><a:graphic><a:graphicData><a:blip r:embed="rId1"/></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
        }
        val docXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <w:body>$blips</w:body>
            </w:document>
        """.trimIndent().encodeToByteArray()
        val rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/p.png"/>
            </Relationships>
        """.trimIndent().encodeToByteArray()
        val bytes = zipFromEntries(
            listOf(
                TestZipEntry("[Content_Types].xml", minimalDocxTypes),
                TestZipEntry("_rels/.rels", minimalRootRels),
                TestZipEntry("word/document.xml", docXml),
                TestZipEntry("word/_rels/document.xml.rels", rels),
                TestZipEntry("word/media/p.png", png1x1),
            )
        )
        val doc = assertIs<ImportedNote>(readDocx(ZipArchive.of(bytes), room = 64L shl 20, zipByteSize = bytes.size.toLong())).document
        assertEquals(300, doc.pictures.size)
        assertEquals(2, doc.losses[ImportLoss.CutShort])
    }
}
