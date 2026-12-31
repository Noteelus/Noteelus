package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.database.dao.SemanticIndexStats
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicSemanticChallengerTest {

    private fun unitVec(raw: FloatArray): ByteArray {
        var sumSq = 0.0
        for (v in raw) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat().coerceAtLeast(1e-6f)
        val normVec = FloatArray(raw.size) { i -> raw[i] / norm }
        return SemanticVectorCodec.quantizeInt8(normVec)
    }

    private fun anisotropicVec(rng: Random, base: FloatArray, jitter: Float = 0.1f): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { d ->
            base[d] + rng.nextGaussian().toFloat() * jitter
        }
        return unitVec(raw)
    }

    @Test
    fun corpusParityForZeroOneTwoFourAndAnisotropicFivePlusVectors() = runBlocking {
        val rng = Random(99L)
        val sharedCone = FloatArray(SEMANTIC_DEFAULT_DIMS) { d -> if (d == 0) 5f else 0.2f }
        val altCone = FloatArray(SEMANTIC_DEFAULT_DIMS) { d -> if (d == 0) 4f else if (d == 1) 2f else 0.1f }

        for (n in listOf(0, 1, 2, 4, 5, 12)) {
            val db = inMemoryNoteeDatabase()
            try {
                val entries = ArrayList<ComicVectorEntry>(n * 2)
                val entities = ArrayList<SemanticVectorEntity>(n * 2)
                for (i in 0 until n) {
                    val key = "series|S_$i"
                    val tVec = anisotropicVec(rng, if (i % 2 == 0) sharedCone else altCone)
                    val vVec = anisotropicVec(rng, if (i % 3 == 0) altCone else sharedCone)
                    entries += ComicVectorEntry(key, SemanticModality.TEXT, tVec)
                    entries += ComicVectorEntry(key, SemanticModality.IMAGE, vVec)
                    entities += SemanticVectorEntity(
                        itemKey = ComicSemanticEngine.itemKeyText(key),
                        ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                        ownerUuid = key,
                        modality = SEMANTIC_MODALITY_TEXT,
                        modelId = SEMANTIC_MODEL_ID,
                        modelVersion = "v1",
                        dims = SEMANTIC_DEFAULT_DIMS,
                        contentHash = "ht_$i",
                        vectorBytes = tVec,
                        updatedAt = 100L,
                    )
                    entities += SemanticVectorEntity(
                        itemKey = ComicSemanticEngine.itemKeyVisual(key),
                        ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                        ownerUuid = key,
                        modality = SEMANTIC_MODALITY_IMAGE,
                        modelId = SEMANTIC_MODEL_ID,
                        modelVersion = "v1",
                        dims = SEMANTIC_DEFAULT_DIMS,
                        contentHash = "hi_$i",
                        vectorBytes = vVec,
                        updatedAt = 100L,
                    )
                }
                if (entities.isNotEmpty()) {
                    db.semanticVectorDao().upsertAll(entities)
                }

                val cache = SemanticVectorMemoryCache(db.semanticVectorDao(), vault = null)
                val storyCorpus = cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
                val visualCorpus = cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.IMAGE)

                if (n == 0) {
                    assertNull(storyCorpus)
                    assertNull(visualCorpus)
                } else {
                    assertNotNull(storyCorpus)
                    assertNotNull(visualCorpus)
                    if (n < SemanticRanking.ANISOTROPY_MIN_NODES) {
                        assertNull(storyCorpus.centeredVectors, "Expected no anisotropy centering for N=$n")
                    } else {
                        assertNotNull(storyCorpus.centeredVectors, "Expected anisotropy centering for N=$n anisotropic cone")
                    }
                }

                val targetKey = "series|S_0"
                for (mode in ComicSemanticMode.entries) {
                    val direct = ComicSemanticEngine.findSimilarSeriesFromEntries(targetKey, entries, mode, limit = 10)
                    val fromCorpora = ComicSemanticEngine.findSimilarSeriesFromCorpora(targetKey, storyCorpus, visualCorpus, mode, limit = 10)
                    if (n <= 1) {
                        assertTrue(direct.isEmpty(), "Expected empty results for N=$n mode=$mode")
                        assertTrue(fromCorpora.isEmpty(), "Expected empty corpus results for N=$n mode=$mode")
                    } else {
                        assertEquals(direct.size, fromCorpora.size, "Size mismatch at N=$n mode=$mode")
                        for (i in direct.indices) {
                            assertEquals(direct[i].seriesKey, fromCorpora[i].seriesKey)
                            assertEquals(direct[i].matchedModality, fromCorpora[i].matchedModality)
                            assertTrue(abs(direct[i].score - fromCorpora[i].score) < 1e-5f, "Score mismatch at N=$n mode=$mode")
                        }
                    }
                }
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun appLockLockedMidSessionImmediatelyEvictsCachedVectorsInCacheAndSyncedService(): Unit = runBlocking {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val rng = Random(7L)
            val cone = FloatArray(SEMANTIC_DEFAULT_DIMS) { 1f }
            val entities = (0 until 6).map { i ->
                val key = "series|Lock_$i"
                SemanticVectorEntity(
                    itemKey = ComicSemanticEngine.itemKeyText(key),
                    ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                    ownerUuid = key,
                    modality = SEMANTIC_MODALITY_TEXT,
                    modelId = SEMANTIC_MODEL_ID,
                    modelVersion = "v1",
                    dims = SEMANTIC_DEFAULT_DIMS,
                    contentHash = "h_$i",
                    vectorBytes = anisotropicVec(rng, cone),
                    updatedAt = 100L,
                )
            }
            db.semanticVectorDao().upsertAll(entities)

            val appLock = AppLock(InMemoryLockStore(), driveAuth = null, scope = scope, iterations = 1_000)
            assertTrue(appLock.setPassword("pass1234", lockNow = false))

            val cache = SemanticVectorMemoryCache(db.semanticVectorDao(), vault = null, appLock = appLock)
            val corpusOpen = cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
            assertNotNull(corpusOpen)
            assertEquals(6, corpusOpen.keys.size)

            // Lock mid-session without explicitly calling clearAndZero()
            appLock.lock()
            assertNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
            assertTrue(cache.getComicEntries(modelVersion = "v1").isEmpty())
            assertTrue(cache.getLiveForModel(SEMANTIC_MODEL_ID, "v1").isEmpty())

            // Unlock again -> cache reloads cleanly
            appLock.unlock("pass1234")
            assertTrue(!appLock.state.value.isLocked)
            assertNotNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun invalidateRaceDuringSuspendedDaoLoadNeverLeavesStaleCorpusCached() = runBlocking {
        val db = inMemoryNoteeDatabase()
        try {
            val rng = Random(42L)
            val cone = FloatArray(SEMANTIC_DEFAULT_DIMS) { d -> if (d == 0) 4f else 0.1f }

            fun makeEntity(idx: Int) = SemanticVectorEntity(
                itemKey = ComicSemanticEngine.itemKeyText("series|R_$idx"),
                ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                ownerUuid = "series|R_$idx",
                modality = SEMANTIC_MODALITY_TEXT,
                modelId = SEMANTIC_MODEL_ID,
                modelVersion = "v1",
                dims = SEMANTIC_DEFAULT_DIMS,
                contentHash = "h_$idx",
                vectorBytes = anisotropicVec(rng, cone),
                updatedAt = 100L + idx,
            )

            db.semanticVectorDao().upsertAll((0 until 5).map(::makeEntity))

            val firstQueryEntered = CompletableDeferred<Unit>()
            val allowFirstQueryFinish = CompletableDeferred<Unit>()
            var pauseFirstQuery = true

            val delegate = db.semanticVectorDao()
            val pausingDao = object : SemanticVectorDao by delegate {
                override suspend fun getLiveForModel(modelId: String, modelVersion: String): List<SemanticVectorEntity> {
                    val rows = delegate.getLiveForModel(modelId, modelVersion)
                    if (pauseFirstQuery) {
                        pauseFirstQuery = false
                        firstQueryEntered.complete(Unit)
                        allowFirstQueryFinish.await()
                    }
                    return rows
                }
            }

            val cache = SemanticVectorMemoryCache(pausingDao, vault = null)

            coroutineScope {
                val reader = async(Dispatchers.Default) {
                    cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
                }
                firstQueryEntered.await()

                // Writer upserts a new series and calls invalidate() while reader is suspended in DAO query
                delegate.upsertAll(listOf(makeEntity(5)))
                cache.invalidate()
                allowFirstQueryFinish.complete(Unit)

                reader.await()
            }

            // Subsequent lookup MUST observe all 6 series, never the stale 5-series corpus
            val freshCorpus = cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
            assertNotNull(freshCorpus)
            assertEquals(6, freshCorpus.keys.size, "Stale corpus remained cached across invalidate() race")

            // High-concurrency invalidate() + read storm
            coroutineScope {
                val tasks = (0 until 8).map { worker ->
                    async(Dispatchers.Default) {
                        repeat(30) { step ->
                            if (worker == 0 && step % 3 == 0) {
                                delegate.upsertAll(listOf(makeEntity(100 + step)))
                                cache.invalidate()
                            } else {
                                cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
                            }
                            yield()
                        }
                    }
                }
                tasks.awaitAll()
            }
            val finalCorpus = cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT)
            assertNotNull(finalCorpus)
            assertEquals(16, finalCorpus.keys.size)
        } finally {
            db.close()
        }
    }
}
