package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportRtfTest {

    @Test
    fun madeRtfFixtureMatchesTextTitlePictureAndLosses() {
        val bytes = readFixtureResource("/import/made/word-made.rtf")
        val outcome = readImportedFile(bytes, "word-made.rtf")
        val doc = assertIs<ImportedNote>(outcome).document

        assertEquals("Réunion de novembre", doc.title)
        assertEquals(1, doc.pictures.size)
        assertTrue(doc.pictures[0].name.endsWith(".png"))
        val expectedPngHex =
            "89504e470d0a1a0a0000000d4948445200000018000000100802000000834628c2" +
                "0000001a49444154789c63d0a8384115c4306ad0a841a3068d1a441902003cb11c1fd3a5e93b" +
                "0000000049454e44ae426082"
        val expectedPng = expectedPngHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertContentEquals(expectedPng, doc.pictures[0].bytes)

        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            mapOf(
                ImportLoss.Colours to 1,
                ImportLoss.Footnotes to 1,
                ImportLoss.Comments to 1,
                ImportLoss.HeadersAndFooters to 2,
                ImportLoss.PageLayout to 1,
            ),
            rendered.losses,
        )

        val expectedText = listOf(
            "# Ordre du jour",
            "Bonjour **à tous** et *bienvenue*, :u[souligné], ~~barré~~, :hl[surligné], :red[rouge] et :green[vert] puis orange. Accents : café, € et l’apostrophe, 😀 emoji, — et ‘guillemets’.",
            "Voir [le site](https://example.com/rtf), et une ligne\ncassée, une tabulation.",
            "- Point un\n  - Détail du point un\n- Point deux",
            "1. Première étape\n2. Deuxième étape",
            "## Budget",
            "| Poste | Montant | État |\n| --- | ---: | :---: |\n| Salle \\| traiteur | \\=120 | payé |",
            "Un plan :",
            "![](pic0.png)",
            "Une note et un commentaire sur ces mots.",
            "> « Une citation de la réunion. »",
            "```\nnpm install\nnpm run build\n```",
            "Du code en ligne : `x = 1`.",
            "---",
            "Fin de page",
            "Début de la page suivante",
            "Un faux format : et la suite.",
        ).joinToString("\n\n")
        assertEquals(expectedText, rendered.text)
    }

    @Test
    fun rtfEdgeCasesUnicodeEscapesLiteralListsQuotesMergesNestedTablesAndPictures() {
        val pngHex = "89504e470d0a1a0a0000000d4948445200000001000000010802000000907753de"
        val rtf = """
            {\rtf1\ansi\ansicpg1252\deff0
            {\fonttbl{\f0 Normal;}{\f1\fmodern Courier New;}}
            {\colortbl;\red255\green255\blue255;\red0\green0\blue0;}
            \uc1
            \pard Accents : caf\u233?, \u8364? et l\u8217?apostrophe, \v secret \v0 visible.\par
            \pard\li720\tab*\tab Puce litt\'e9rale\par
            \pard\li1440 2)\tab Sous-num\'e9ro\par
            \pard\li600\ri600\i Citation Apple\i0\par
            \trowd\cellx2000\clmgf\cellx4000\clmrg\cellx6000
            \pard\intbl A\cell\pard\intbl{\nestcell \pard\intbl\itap2 Sous-tableau\nestcell}\nestrow\cell\cell\row
            {\*\shppict{\pict\pngblip{\*\picprop{\sp{\sn wzDescription}{\sv Mon alt}}} $pngHex}}
            {\*\shppict{\pict\wmetafile8 01020304}}
            }
        """.trimIndent().encodeToByteArray()

        val doc = assertIs<ImportedNote>(readImportedFile(rtf, "edges.rtf")).document
        assertEquals(1, doc.pictures.size)
        val rendered = doc.render { "pic$it.png" }
        assertEquals(
            mapOf(
                ImportLoss.MergedCells to 1,
                ImportLoss.NestedTables to 1,
                ImportLoss.PicturesNotKept to 1,
            ),
            rendered.losses,
        )
        assertEquals(
            listOf(
                "Accents : café, € et l’apostrophe, visible.",
                "- Puce littérale\n  2. Sous-numéro",
                "> Citation Apple",
                "| A | Sous-tableau |  |\n| --- | --- | --- |",
                "![Mon alt](pic0.png)",
            ).joinToString("\n\n"),
            rendered.text,
        )
    }

    @Test
    fun emptyRtfIsRefusedAsEmptyAndDeepGroupsAreCutShort() {
        val emptyRtf = """{\rtf1\ansi {\*\ignore invisible} \v cache\v0 \par}""".encodeToByteArray()
        assertEquals(ImportRefusal.Empty, assertIs<ImportRefused>(readImportedFile(emptyRtf, "empty.rtf")).why)

        val deepRtf = ("{\\rtf1" + "{".repeat(260) + "profond" + "}".repeat(260) + "}").encodeToByteArray()
        val doc = assertIs<ImportedNote>(readImportedFile(deepRtf, "deep.rtf")).document
        assertEquals("profond", doc.text { "p$it.png" })
        assertEquals(mapOf(ImportLoss.CutShort to 1), doc.render { "p$it.png" }.losses)
    }
}
