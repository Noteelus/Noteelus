package com.melanoxy.noteelus.data.search.semantic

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

    @Test
    fun cleanNoteeTextStripsDirectivesTablesGraphsMapsApisAndInlineMarkup() {
        val raw = """
            ::notee{v=1}
            # Titre principal
            > Citation importante
            - [x] **Urgent** :red[appeler] [Mairie](https://mairie.fr/contact?x=1) ${'$'}budget ${'$'}{sum(a)}
            ::var[Budget]{budget=80 min=0 max=500}
            ::note[Réservations]{ref=550e8400-e29b-41d4-a716-446655440000}
            :::details[Détails]{open}
            Table: Dépenses
            | Poste | Montant {bg=yellow} |
            |---|---|
            | Transport | 120 € |
            | Total | =sum(depenses.montant) |
            :::
            ```graph-pie Dépenses{height=260}
            x: ["Loyer", "Courses"]
            y: t.prix
            ```
            ```map Japon{style=wireframe}
            - Kyoto | 35.0116, 135.7681 | JP | 2026-04-07 | land | Fushimi Inari | ![Torii](f47ac10b-58cc-4372-a567-0e02b2c3d479.jpg)
            - Okinawa
              date: 2026-04-09
              mode: flight
              ![Plage](123e4567-e89b-12d3-a456-426614174000.png)
            ```
            ```api meteo
            GET https://api.open-meteo.com/v1/forecast
            Authorization: Bearer {{key}}
            ```
        """.trimIndent()

        val cleaned = SemanticTextChunker.cleanNoteeText(raw)
        val joined = cleaned.joinToString("\n") { it.second }

        val kept = listOf(
            "Titre principal", "Citation importante", "Urgent", "appeler", "Mairie",
            "Budget", "80", "Réservations", "Détails", "Transport", "120 €", "Total",
            "Dépenses", "Loyer", "Courses", "Japon", "Kyoto", "Fushimi Inari",
            "Torii", "Okinawa", "Plage", "meteo",
        )
        for (expected in kept) {
            assertTrue(expected in joined, "Expected '$expected' in cleaned output:\n$joined")
        }

        val stripped = listOf(
            "::notee", "::var", "::note", "550e8400", ":::details", "bg=yellow",
            "|---|", "=sum", "graph-pie", "wireframe", "35.0116", "f47ac10b",
            "123e4567", "open-meteo", "Bearer", "{{key}}", "**", ":red[",
            "${'$'}budget", "${'$'}{sum", "mairie.fr/contact", "height=260",
        )
        for (noise in stripped) {
            assertFalse(noise in joined, "Did not expect '$noise' in cleaned output:\n$joined")
        }
    }

    @Test
    fun cleanNoteeTextSkipsSyntaxExampleFencesAndCapsLargeCodeBlocks() {
        val codeLines = (1..25).joinToString("\n") { i -> "val item$i = computeValue($i)" }
        val raw = """
            ```notee Aide mémoire syntaxe
            ::var[Exemple]{min=0 max=100}
            :::details[Section]{open}
            :::
            ```
            ```markdown Aperçu formatage
            **gras** et :red[rouge]
            ```
            ```kotlin Calcul principal
            __CODE_LINES__
            ```
        """.trimIndent().replace("__CODE_LINES__", codeLines)

        val cleaned = SemanticTextChunker.cleanNoteeText(raw)
        val joined = cleaned.joinToString("\n") { it.second }

        assertTrue("Aide mémoire syntaxe" in joined)
        assertTrue("Aperçu formatage" in joined)
        assertTrue("Calcul principal" in joined)
        assertFalse("::var[Exemple]" in joined)
        assertFalse(":red[rouge]" in joined)
        assertTrue("item1" in joined)
        assertFalse("item20" in joined, "Large code fences should be capped cleanly")
    }
}
