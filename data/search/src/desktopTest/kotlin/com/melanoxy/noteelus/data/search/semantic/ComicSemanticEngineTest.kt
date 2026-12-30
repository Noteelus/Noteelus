package com.melanoxy.noteelus.data.search.semantic

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicSemanticEngineTest {

    private fun unitVec(vararg values: Float): FloatArray {
        val norm = sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(values.size) { i -> values[i] / norm }
    }

    private fun quantized(vararg values: Float): ByteArray =
        SemanticVectorCodec.quantizeInt8(unitVec(*values))

    @Test
    fun parseComicLikeQuery_detectsFrenchAndEnglishPatterns() {
        val catalog = mapOf(
            "series|Djinn" to "Djinn",
            "series|Mages" to "Mages",
            "series|Blacksad" to "Blacksad",
            "series|Elfes" to "Elfes",
            "series|Le Chateau des Animaux" to "Le Château des Animaux",
        )

        val generalFr = ComicSemanticEngine.parseComicLikeQuery("comme Djinn", catalog)
        assertNotNull(generalFr)
        assertEquals("series|Djinn", generalFr.targetSeriesKey)
        assertEquals(ComicSemanticMode.ALL, generalFr.mode)

        val visualFr = ComicSemanticEngine.parseComicLikeQuery("style de dessin comme Mages ?", catalog)
        assertNotNull(visualFr)
        assertEquals("series|Mages", visualFr.targetSeriesKey)
        assertEquals(ComicSemanticMode.VISUAL, visualFr.mode)

        val storyFr = ComicSemanticEngine.parseComicLikeQuery("histoire similaire à Blacksad", catalog)
        assertNotNull(storyFr)
        assertEquals("series|Blacksad", storyFr.targetSeriesKey)
        assertEquals(ComicSemanticMode.STORY, storyFr.mode)

        val accentFolded = ComicSemanticEngine.parseComicLikeQuery("proche de chateau des animaux", catalog)
        assertNotNull(accentFolded)
        assertEquals("series|Le Chateau des Animaux", accentFolded.targetSeriesKey)
        assertEquals(ComicSemanticMode.ALL, accentFolded.mode)

        val generalEn = ComicSemanticEngine.parseComicLikeQuery("like Elfes", catalog)
        assertNotNull(generalEn)
        assertEquals("series|Elfes", generalEn.targetSeriesKey)
        assertEquals(ComicSemanticMode.ALL, generalEn.mode)

        assertNull(ComicSemanticEngine.parseComicLikeQuery("Blacksad", catalog))
        assertNull(ComicSemanticEngine.parseComicLikeQuery("comme SerieInexistante", catalog))
    }

    @Test
    fun combineWeightedVisualVectors_normalizesAndWeightsInteriors() {
        val cover = unitVec(1f, 0f, 0f, 0f)
        val coverOnly = ComicSemanticEngine.combineWeightedVisualVectors(cover, emptyList())
        assertEquals(1f, coverOnly[0], 1e-4f)
        assertEquals(0f, coverOnly[1], 1e-4f)

        val interior1 = unitVec(0f, 1f, 0f, 0f)
        val interior2 = unitVec(0f, 1f, 0f, 0f)
        val combined = ComicSemanticEngine.combineWeightedVisualVectors(cover, listOf(interior1, interior2))
        val norm = sqrt(combined.sumOf { (it * it).toDouble() }).toFloat()
        assertTrue(abs(norm - 1f) < 1e-4f, "Expected unit norm, got $norm")
        assertTrue(combined[1] > combined[0], "Interiors (0.55) should outweigh cover (0.45)")
    }

    @Test
    fun scoreQueryAgainstComicEntries_filtersByModeAndBoostsDualMatch() {
        val queryVec = unitVec(1f, 0f, 0f, 0f)
        val entries = listOf(
            ComicVectorEntry("story_only", SemanticModality.TEXT, quantized(0.89f, 0.45f, 0f, 0f)),
            ComicVectorEntry("visual_only", SemanticModality.IMAGE, quantized(0.88f, 0.47f, 0f, 0f)),
            ComicVectorEntry("both", SemanticModality.TEXT, quantized(0.87f, 0.49f, 0f, 0f)),
            ComicVectorEntry("both", SemanticModality.IMAGE, quantized(0.87f, 0.49f, 0f, 0f)),
            ComicVectorEntry("unrelated", SemanticModality.TEXT, quantized(0f, 1f, 0f, 0f)),
        )

        val storyHits = ComicSemanticEngine.scoreQueryAgainstComicEntries(queryVec, entries, ComicSemanticMode.STORY)
        assertTrue("story_only" in storyHits)
        assertTrue("both" in storyHits)
        assertTrue("visual_only" !in storyHits)
        assertTrue("unrelated" !in storyHits)

        val visualHits = ComicSemanticEngine.scoreQueryAgainstComicEntries(queryVec, entries, ComicSemanticMode.VISUAL)
        assertTrue("visual_only" in visualHits)
        assertTrue("both" in visualHits)
        assertTrue("story_only" !in visualHits)

        val allHits = ComicSemanticEngine.scoreQueryAgainstComicEntries(queryVec, entries, ComicSemanticMode.ALL)
        assertEquals("both", allHits.keys.first(), "Dual-modality match should rank highest via boost")
        assertEquals(SemanticModality.IMAGE, allHits["visual_only"]?.primaryModality)
    }

    @Test
    fun findSimilarSeriesFromEntries_excludesSelfAndMergesAllMode() {
        val entries = listOf(
            ComicVectorEntry("a", SemanticModality.TEXT, quantized(1f, 0f, 0f, 0f)),
            ComicVectorEntry("b", SemanticModality.TEXT, quantized(0.95f, 0.31f, 0f, 0f)),
            ComicVectorEntry("c", SemanticModality.TEXT, quantized(0f, 1f, 0f, 0f)),
            ComicVectorEntry("a", SemanticModality.IMAGE, quantized(0f, 0f, 1f, 0f)),
            ComicVectorEntry("c", SemanticModality.IMAGE, quantized(0f, 0f, 0.96f, 0.28f)),
            ComicVectorEntry("b", SemanticModality.IMAGE, quantized(0f, 0f, 0f, 1f)),
        )

        val story = ComicSemanticEngine.findSimilarSeriesFromEntries("a", entries, ComicSemanticMode.STORY, limit = 5)
        assertEquals(listOf("b"), story.map { it.seriesKey })

        val visual = ComicSemanticEngine.findSimilarSeriesFromEntries("a", entries, ComicSemanticMode.VISUAL, limit = 5)
        assertEquals(listOf("c"), visual.map { it.seriesKey })

        val all = ComicSemanticEngine.findSimilarSeriesFromEntries("a", entries, ComicSemanticMode.ALL, limit = 5)
        assertTrue(all.none { it.seriesKey == "a" })
        assertTrue(all.map { it.seriesKey }.containsAll(listOf("b", "c")))
    }
}
