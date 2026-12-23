package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportJsonTest {

    @Test
    fun validJsonPrettyPrintsInsideJsonCodeBlock() {
        val raw = """{"name":"Noteelus","tags":["md","json"],"count":2}"""
        val outcome = readImportedFile(raw.encodeToByteArray(), "config.json")
        val note = assertIs<ImportedNote>(outcome)
        val rendered = note.document.render { null }

        assertTrue(rendered.losses.isEmpty())
        val expected = """
            ```json
            {
              "name": "Noteelus",
              "tags": [
                "md",
                "json"
              ],
              "count": 2
            }
            ```
        """.trimIndent()
        assertEquals(expected, rendered.text)

        val blocks = parseNoteeBlocks(rendered.text)
        val codeBlock = assertIs<NoteeBlock.Code>(blocks.single())
        assertEquals("json", codeBlock.language)
    }

    @Test
    fun arraysAndPrimitivesPrettyPrintCleanly() {
        val arrayOutcome = assertIs<ImportedNote>(readImportedFile("[1,2,3]".encodeToByteArray(), "list.json"))
        assertEquals("```json\n[\n  1,\n  2,\n  3\n]\n```", arrayOutcome.document.text { null })

        val primitiveOutcome = assertIs<ImportedNote>(readImportedFile("\"hello\"".encodeToByteArray(), "str.json"))
        assertEquals("```json\n\"hello\"\n```", primitiveOutcome.document.text { null })
    }

    @Test
    fun invalidOrCommentedJsonFallsBackToRawJsonCodeBlock() {
        val jsonc = "{\n  // comment\n  \"a\": 1,\n}"
        val outcome = assertIs<ImportedNote>(readImportedFile(jsonc.encodeToByteArray(), "settings.json"))
        val rendered = outcome.document.text { null }
        assertEquals("```json\n$jsonc\n```", rendered)
        val codeBlock = assertIs<NoteeBlock.Code>(parseNoteeBlocks(rendered).single())
        assertEquals("json", codeBlock.language)
    }

    @Test
    fun jsonContainingTripleBackticksUsesLongerFence() {
        val raw = """{"snippet":"```kotlin\nprintln(1)\n```"}"""
        val outcome = assertIs<ImportedNote>(readImportedFile(raw.encodeToByteArray(), "backticks.json"))
        val rendered = outcome.document.text { null }
        assertTrue(rendered.startsWith("````json\n"))
        assertTrue(rendered.endsWith("\n````"))
        val codeBlock = assertIs<NoteeBlock.Code>(parseNoteeBlocks(rendered).single())
        assertEquals("json", codeBlock.language)
    }

    @Test
    fun jsonContainingHtmlSnippetIsNotMisclassifiedAsHtml() {
        val raw = """{"html":"<!doctype html><html><body><p>Hello</p></body></html>"}"""
        val outcome = assertIs<ImportedNote>(readImportedFile(raw.encodeToByteArray(), "payload.json"))
        val rendered = outcome.document.text { null }
        assertTrue(rendered.startsWith("```json\n"))
        val codeBlock = assertIs<NoteeBlock.Code>(parseNoteeBlocks(rendered).single())
        assertEquals("json", codeBlock.language)
    }

    @Test
    fun emptyOrBlankJsonIsRefused() {
        val emptyOutcome = readImportedFile(ByteArray(0), "empty.json")
        assertEquals(ImportRefusal.Empty, assertIs<ImportRefused>(emptyOutcome).why)

        val blankOutcome = readImportedFile("   \n\t  ".encodeToByteArray(), "blank.json")
        assertEquals(ImportRefusal.Empty, assertIs<ImportRefused>(blankOutcome).why)
    }

    @Test
    fun oversizedJsonIsRefused() {
        val huge = "\"" + "a".repeat(MAX_NOTE_BYTES) + "\""
        val outcome = readJsonDocument(huge, room = Long.MAX_VALUE)
        assertEquals(ImportRefusal.TooBig, assertIs<ImportRefused>(outcome).why)
    }
}
