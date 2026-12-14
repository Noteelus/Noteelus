package com.melanoxy.noteelus.data.semantic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SemanticTextChunkerTest {

    @Test
    fun officialGemmaQueryAndDocumentPrefixes() {
        assertEquals("task: search result | query: achat villa", SemanticTextChunker.formatQuery("  achat villa  "))
        assertEquals("title: none | text: hello", SemanticTextChunker.formatDocument("", " hello "))
        assertEquals("title: Roadmap | text: q1 milestones", SemanticTextChunker.formatDocument(" Roadmap ", " q1 milestones "))
    }

    @Test
    fun cleanNoteeTextStripsInternalEmbedUuidsKeepsLegendsAndSkipsGeojson() {
        val raw = """
            Bonjour l'équipe
            ![Schéma système](f47ac10b-58cc-4372-a567-0e02b2c3d479.png)
            ![](123e4567-e89b-12d3-a456-426614174000.pdf)
            ```geojson
            {"type":"FeatureCollection","features":[]}
            ```
            :::webclip[Article sur Kotlin]{url=https://kotlinlang.org}
            :::
            Budget final : 4200 €
        """.trimIndent()

        val cleaned = SemanticTextChunker.cleanNoteeText(raw)
        val joined = cleaned.joinToString("\n") { it.second }

        assertTrue("Bonjour l'équipe" in joined)
        assertTrue("Schéma système" in joined)
        assertFalse("f47ac10b-58cc" in joined)
        assertFalse("123e4567-e89b" in joined)
        assertFalse("FeatureCollection" in joined)
        assertTrue("Article sur Kotlin" in joined)
        assertTrue("Budget final : 4200 €" in joined)
    }

    @Test
    fun chunkNotePreservesLineNumbersAndOverlap() {
        val lines = (1..40).map { i -> "Ligne $i : texte suffisamment détaillé sur les notes locales et la synchronisation." }
        val raw = lines.joinToString("\n")
        val chunks = SemanticTextChunker.chunkNote("Titre", raw, maxChars = 400, overlapChars = 100, maxChunks = 10)
        assertTrue(chunks.size >= 3)
        assertEquals(1, chunks.first().lineNumber)
        assertTrue(chunks[1].lineNumber > 1)
        assertTrue(chunks[1].lineNumber <= chunks.size * 6)
        assertTrue(chunks.all { it.snippet.isNotBlank() && it.snippet.length <= 140 })
    }
}
