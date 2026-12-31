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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicSemanticPerfTest {

    private class CountingSemanticVectorDao(
        private val delegate: SemanticVectorDao,
    ) : SemanticVectorDao {
        var getLiveByOwnerKindCalls = 0
        var getLiveForModelCalls = 0

        override suspend fun getAllLive(): List<SemanticVectorEntity> = delegate.getAllLive()
        override suspend fun getLiveForModel(modelId: String, modelVersion: String): List<SemanticVectorEntity> {
            getLiveForModelCalls++
            return delegate.getLiveForModel(modelId, modelVersion)
        }
        override suspend fun getAllPlainForSpaceIncludingDeleted(spaceUuid: String): List<SemanticVectorEntity> =
            delegate.getAllPlainForSpaceIncludingDeleted(spaceUuid)
        override suspend fun getAllForContainerIncludingDeleted(containerUuid: String): List<SemanticVectorEntity> =
            delegate.getAllForContainerIncludingDeleted(containerUuid)
        override suspend fun getLiveByOwnerKind(ownerKind: String): List<SemanticVectorEntity> {
            getLiveByOwnerKindCalls++
            return delegate.getLiveByOwnerKind(ownerKind)
        }
        override fun observeLiveCountByOwnerKindAndModality(ownerKind: String, modality: String): Flow<Int> =
            delegate.observeLiveCountByOwnerKindAndModality(ownerKind, modality)
        override suspend fun upsertAll(rows: List<SemanticVectorEntity>) = delegate.upsertAll(rows)
        override suspend fun markDeletedByOwner(ownerKind: String, ownerUuid: String, deletedAt: Long) =
            delegate.markDeletedByOwner(ownerKind, ownerUuid, deletedAt)
        override suspend fun markDeletedByItemKeys(keys: List<String>, deletedAt: Long) =
            delegate.markDeletedByItemKeys(keys, deletedAt)
        override suspend fun deleteForContainer(containerUuid: String) = delegate.deleteForContainer(containerUuid)
        override suspend fun deleteAll() = delegate.deleteAll()
        override suspend fun purgeTombstonesOlderThan(cutoffMs: Long) = delegate.purgeTombstonesOlderThan(cutoffMs)
        override fun observeStats(): Flow<SemanticIndexStats> = delegate.observeStats()
        override fun observeLiveCount(): Flow<Int> = delegate.observeLiveCount()
    }

    private fun buildQuantizedUnitVec(rng: Random, clusterCenter: FloatArray): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { d ->
            clusterCenter[d] + (rng.nextGaussian().toFloat() * 0.12f)
        }
        var sumSq = 0.0
        for (v in raw) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat().coerceAtLeast(1e-6f)
        for (d in raw.indices) raw[d] /= norm
        return SemanticVectorCodec.quantizeInt8(raw)
    }

    @Test
    fun benchmarks1200ComicSeriesSimilarityLookups() = runBlocking {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val rng = Random(2026L)
            val clusters = Array(20) {
                FloatArray(SEMANTIC_DEFAULT_DIMS) { rng.nextGaussian().toFloat() }
            }
            val seriesKeys = (0 until 1_200).map { "series|Serie_$it" }
            val entities = ArrayList<SemanticVectorEntity>(2_400)
            val entries = ArrayList<ComicVectorEntry>(2_400)

            for (i in 0 until 1_200) {
                val key = seriesKeys[i]
                val center = clusters[i % clusters.size]
                val textBytes = buildQuantizedUnitVec(rng, center)
                val imgBytes = buildQuantizedUnitVec(rng, clusters[(i + 3) % clusters.size])
                entities += SemanticVectorEntity(
                    itemKey = ComicSemanticEngine.itemKeyText(key),
                    ownerKind = SEMANTIC_OWNER_COMIC_SERIES,
                    ownerUuid = key,
                    modality = SEMANTIC_MODALITY_TEXT,
                    modelId = SEMANTIC_MODEL_ID,
                    modelVersion = "v1",
                    dims = SEMANTIC_DEFAULT_DIMS,
                    contentHash = "ht_$i",
                    vectorBytes = textBytes,
                    updatedAt = 1_000L,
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
                    vectorBytes = imgBytes,
                    updatedAt = 1_000L,
                )
                entries += ComicVectorEntry(key, SemanticModality.TEXT, textBytes)
                entries += ComicVectorEntry(key, SemanticModality.IMAGE, imgBytes)
            }
            db.semanticVectorDao().upsertAll(entities)

            val countingDao = CountingSemanticVectorDao(db.semanticVectorDao())
            val noteRepo = NoteRepositoryImp(
                db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(), scope,
                spaceDao = db.spaceDao(),
            )
            val settingsStore = SemanticSettingsStore(InMemoryDeviceSettings())
            val service = SyncedSemanticSearchService(
                vectorDao = countingDao,
                noteRepository = noteRepo,
                settingsStore = settingsStore,
                vault = null,
                scope = scope,
            )

            // Warmup 1 call
            val warm = service.findSimilarComicSeries(seriesKeys[0], ComicSemanticMode.STORY, limit = 12)
            assertTrue(warm.isNotEmpty(), "Expected similar series within synthetic clusters")

            // Benchmark 10 repeated STORY + VISUAL lookups via SyncedSemanticSearchService
            val daoBefore = countingDao.getLiveByOwnerKindCalls
            val startServiceNs = System.nanoTime()
            var totalHits = 0
            for (i in 0 until 10) {
                val target = seriesKeys[i * 50]
                val s = service.findSimilarComicSeries(target, ComicSemanticMode.STORY, limit = 12)
                val v = service.findSimilarComicSeries(target, ComicSemanticMode.VISUAL, limit = 12)
                totalHits += s.size + v.size
            }
            val serviceMs = (System.nanoTime() - startServiceNs) / 1_000_000.0
            val daoQueries = countingDao.getLiveByOwnerKindCalls - daoBefore
            assertTrue(totalHits > 0)

            // Benchmark direct ComicSemanticEngine calls (10 STORY + 10 VISUAL)
            val startEngineNs = System.nanoTime()
            var engineHits = 0
            for (i in 0 until 10) {
                val target = seriesKeys[i * 50]
                val s = ComicSemanticEngine.findSimilarSeriesFromEntries(target, entries, ComicSemanticMode.STORY, limit = 12)
                val v = ComicSemanticEngine.findSimilarSeriesFromEntries(target, entries, ComicSemanticMode.VISUAL, limit = 12)
                engineHits += s.size + v.size
            }
            val engineMs = (System.nanoTime() - startEngineNs) / 1_000_000.0
            assertTrue(engineHits > 0)

            println("[BENCH] semantic_1200_similar_ms=$serviceMs")
            println("[BENCH] semantic_1200_engine_similar_ms=$engineMs")
            println("[BENCH] semantic_1200_dao_queries=$daoQueries")

            // M2: Verify SemanticVectorMemoryCache + ComicSimilarityCorpus parity, invalidation, clearAndZero, and AppLock guard
            val cache = SemanticVectorMemoryCache(countingDao, vault = null)
            val storyCorpus = assertNotNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
            val visualCorpus = assertNotNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.IMAGE))
            for (mode in listOf(ComicSemanticMode.STORY, ComicSemanticMode.VISUAL, ComicSemanticMode.ALL)) {
                val fromCorpus = ComicSemanticEngine.findSimilarSeriesFromCorpora(seriesKeys[0], storyCorpus, visualCorpus, mode, limit = 12)
                val fromEntries = ComicSemanticEngine.findSimilarSeriesFromEntries(seriesKeys[0], entries, mode, limit = 12)
                assertEquals(fromEntries.size, fromCorpus.size, "Size mismatch for mode=$mode")
                for (i in fromEntries.indices) {
                    assertEquals(fromEntries[i].seriesKey, fromCorpus[i].seriesKey)
                    assertEquals(fromEntries[i].matchedModality, fromCorpus[i].matchedModality)
                    assertTrue(abs(fromEntries[i].score - fromCorpus[i].score) < 1e-5f)
                }
            }

            // Invalidation forces fresh DAO query on next corpus access
            val daoBeforeInv = countingDao.getLiveForModelCalls
            cache.invalidate()
            assertNotNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
            assertTrue(countingDao.getLiveForModelCalls > daoBeforeInv, "Expected DAO reload after invalidate()")

            // clearAndZero zeroes/evicts cached entries
            val daoBeforeClear = countingDao.getLiveForModelCalls
            cache.clearAndZero()
            assertNotNull(cache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
            assertTrue(countingDao.getLiveForModelCalls > daoBeforeClear, "Expected DAO reload after clearAndZero()")

            // AppLock locked-state protection returns null/emptyList and refuses cached vectors
            val appLock = AppLock(InMemoryLockStore(), driveAuth = null, scope = scope, iterations = 1_000)
            assertTrue(appLock.setPassword("secret-pass", lockNow = true))
            val lockedCache = SemanticVectorMemoryCache(countingDao, vault = null, appLock = appLock)
            assertNull(lockedCache.getComicSimilarityCorpus(modelVersion = "v1", modality = SemanticModality.TEXT))
            assertTrue(lockedCache.getComicEntries(modelVersion = "v1").isEmpty())
            assertTrue(lockedCache.getLiveForModel(SEMANTIC_MODEL_ID, "v1").isEmpty())
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
