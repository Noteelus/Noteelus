package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.testing.core.extractNoteShownWordsStrict
import com.melanoxy.noteelus.testing.core.extractOracleWordsStrict
import com.melanoxy.noteelus.testing.core.readFixtureResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImportRealFilesTest {

    @Test
    fun allTwelveRealFilesMatchOracleWordsInOrder() {
        val bases = listOf("rapport", "courses", "lettre", "memo")
        val exts = listOf("docx", "odt", "rtf")
        for (base in bases) {
            for (ext in exts) {
                val name = "$base.$ext"
                val bytes = readFixtureResource("/import/$name")
                val oracle = readFixtureResource("/import/oracle/$name.txt").decodeToString()
                val outcome = readImportedFile(bytes, name)
                val doc = assertIs<ImportedNote>(outcome, "Expected ImportedNote for $name").document
                val noteText = doc.text { "pic$it.png" }
                assertEquals(
                    extractOracleWordsStrict(oracle),
                    extractNoteShownWordsStrict(noteText),
                    "Oracle word mismatch for $name\n--- noteText ---\n$noteText",
                )
            }
        }
    }

    @Test
    fun lettreRealFilesMatchExactNoteAndHaveNoLosses() {
        val expected = """
            Madame, Monsieur,

            Je vous écris au sujet du stationnement de la rue des Lilas, où plusieurs véhicules gênent chaque matin le passage des bus scolaires. Les enfants, les parents et les conducteurs perdent un temps précieux.

            Pourriez-vous étudier une solution ?
            Je reste disponible pour en discuter,
            cordialement.

            **Camille Martin**
            12, rue des Lilas
        """.trimIndent()

        for (ext in listOf("docx", "odt", "rtf")) {
            val doc = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/lettre.$ext"), "lettre.$ext")).document
            assertNull(doc.title, "lettre.$ext title")
            assertTrue(doc.pictures.isEmpty(), "lettre.$ext pictures")
            val rendered = doc.render { "pic$it.png" }
            assertEquals(emptyMap(), rendered.losses, "lettre.$ext losses")
            assertEquals(expected, rendered.text, "lettre.$ext text")
        }
    }

    @Test
    fun memoRealFilesMatchExactNoteAndLosses() {
        val expectedWithLink = listOf(
            "# Release notes",
            "## Highlights",
            "This release adds ***faster sync*** and a new :u[import] option. Read the [full changelog](https://example.com/changes).",
            "### Install",
            "```\n./install.sh --fast\necho \"done\"\n```",
            "Use the `--fast` flag.",
            "- Faster start\n- Fewer crashes",
            "Quote of the day.",
            "Second line of the quote.",
        ).joinToString("\n\n")

        val expectedDocx = listOf(
            "# Release notes",
            "## Highlights",
            "This release adds ***faster sync*** and a new :u[import] option. Read the :blue[:u[full changelog]].",
            "### Install",
            "```\n./install.sh --fast\necho \"done\"\n```",
            "Use the `--fast` flag.",
            "- Faster start\n- Fewer crashes",
            "Quote of the day.",
            "Second line of the quote.",
        ).joinToString("\n\n")

        for (ext in listOf("odt", "rtf")) {
            val doc = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/memo.$ext"), "memo.$ext")).document
            val rendered = doc.render { "pic$it.png" }
            assertEquals(expectedWithLink, rendered.text, "memo.$ext text")
            assertEquals("Release notes", doc.title, "memo.$ext title")
            assertTrue(doc.pictures.isEmpty(), "memo.$ext pictures")
            assertEquals(emptyMap(), rendered.losses, "memo.$ext losses")
        }

        val docx = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/memo.docx"), "memo.docx")).document
        assertEquals("Release notes", docx.title)
        assertTrue(docx.pictures.isEmpty())
        val docxRendered = docx.render { "pic$it.png" }
        assertEquals(emptyMap(), docxRendered.losses)
        assertEquals(expectedDocx, docxRendered.text)
    }

    @Test
    fun rapportAndCoursesRealFilesSatisfyStructuralAndFormattingFacts() {
        for (ext in listOf("odt", "rtf")) {
            val doc = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/rapport.$ext"), "rapport.$ext")).document
            assertEquals("Rapport de voyage", doc.title)
            val text = doc.text { "pic$it.png" }
            val blocks = parseNoteeBlocks(text).filterNot { it is NoteeBlock.Blank }
            val headings = blocks.filterIsInstance<NoteeBlock.Title>()
            assertEquals(listOf(1, 2, 3), headings.map { it.level })

            val tables = blocks.filterIsInstance<NoteeBlock.Table>()
            assertEquals(1, tables.size, "rapport.$ext table count")
            val table = tables.single()
            assertEquals(3, table.columns.size)
            assertEquals(3, table.rows.size) // 1 header + 3 body rows = 4 rows total.
            assertEquals(
                listOf(NoteeTableAlignment.None, NoteeTableAlignment.Right, NoteeTableAlignment.None),
                table.columns.map { it.alignment },
            )

            val listItems = blocks.filterIsInstance<NoteeBlock.ItemList>().flatMap { it.items }
            assertTrue(listItems.any { it.number == null && it.level == 0 })
            assertTrue(listItems.any { it.number == null && it.level == 1 })
            assertEquals(3, listItems.count { it.number != null })
            assertTrue(text.contains("[carte de la ville](https://example.com/lisbonne)"))
            assertTrue(text.contains(":hl[Un passage surligné]"))
            assertTrue(text.contains(":red[du texte rouge]"))
            assertTrue(text.contains(":blue[du texte bleu]"))
            if (ext == "odt") {
                assertTrue(text.contains("> « On ne visite pas Lisbonne, on y flâne. »"), "rapport.odt missing quote:\n$text")
            }
        }

        val rapportDocx = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/rapport.docx"), "rapport.docx")).document
        val rapportDocxText = rapportDocx.text { "pic$it.png" }
        val rapportDocxBlocks = parseNoteeBlocks(rapportDocxText).filterNot { it is NoteeBlock.Blank }
        assertEquals(listOf(1, 2, 3), rapportDocxBlocks.filterIsInstance<NoteeBlock.Title>().map { it.level })
        assertTrue(rapportDocxBlocks.none { it is NoteeBlock.Table })
        assertTrue(rapportDocxBlocks.any { it is NoteeBlock.Quote })
        val docxListItems = rapportDocxBlocks.filterIsInstance<NoteeBlock.ItemList>().flatMap { it.items }
        assertTrue(docxListItems.any { it.number == null && it.level == 1 })
        assertEquals(3, docxListItems.count { it.number != null })

        for (ext in listOf("docx", "odt", "rtf")) {
            val doc = assertIs<ImportedNote>(readImportedFile(readFixtureResource("/import/courses.$ext"), "courses.$ext")).document
            val rendered = doc.render { "pic$it.png" }
            assertTrue(rendered.text.contains("Penser à l’essentiel : 2\\*3 = 6 et un tarif de 5 \\$ le kilo, soit environ 10 \\| 12 euros."))
            if (ext != "docx") {
                val links = parseNoteeBlocks(rendered.text).flatMap { block ->
                    when (block) {
                        is NoteeBlock.Paragraph -> parseNoteeInline(rendered.text.substring(block.start, block.end)).spans
                        else -> emptyList()
                    }
                }.filterIsInstance<NoteeSpan.Link>()
                assertTrue(links.isEmpty())
                assertEquals(1, rendered.losses[ImportLoss.LinksNotKept], "courses.$ext LinksNotKept")
            }
        }
    }
}
