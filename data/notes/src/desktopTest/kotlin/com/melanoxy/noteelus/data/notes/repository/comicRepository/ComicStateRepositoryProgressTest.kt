package com.melanoxy.noteelus.data.notes.repository.comicRepository

import com.melanoxy.noteelus.core.database.dao.ComicReadingActivityDao
import com.melanoxy.noteelus.core.database.dao.ComicReadingStateDao
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComicStateRepositoryProgressTest {

    private class FakeComicReadingStateDao : ComicReadingStateDao {
        private val rows = MutableStateFlow<Map<String, ComicReadingStateEntity>>(emptyMap())

        override fun observeActive(): Flow<List<ComicReadingStateEntity>> =
            rows.map { map -> map.values.filter { it.deletedAt == null } }

        override suspend fun getAll(): List<ComicReadingStateEntity> = rows.value.values.toList()

        override suspend fun getByStoredName(storedName: String): ComicReadingStateEntity? = rows.value[storedName]

        override suspend fun upsert(entity: ComicReadingStateEntity) {
            rows.value = rows.value + (entity.storedName to entity)
        }

        override suspend fun upsertAll(entities: List<ComicReadingStateEntity>) {
            val next = rows.value.toMutableMap()
            for (entity in entities) next[entity.storedName] = entity
            rows.value = next
        }

        override suspend fun deleteByStoredName(storedName: String) {
            rows.value = rows.value - storedName
        }
    }

    private class FakeComicReadingActivityDao : ComicReadingActivityDao {
        private val rows = MutableStateFlow<Map<Pair<String, String>, ComicReadingActivityEntity>>(emptyMap())

        override fun observeAll(): Flow<List<ComicReadingActivityEntity>> =
            rows.map { map -> map.values.sortedByDescending { it.dateIso } }

        override suspend fun getAll(): List<ComicReadingActivityEntity> = rows.value.values.toList()

        override suspend fun getForDayAndDevice(dateIso: String, deviceId: String): ComicReadingActivityEntity? =
            rows.value[dateIso to deviceId]

        override suspend fun upsert(entity: ComicReadingActivityEntity) {
            rows.value = rows.value + ((entity.dateIso to entity.deviceId) to entity)
        }

        override suspend fun upsertAll(entities: List<ComicReadingActivityEntity>) {
            val next = rows.value.toMutableMap()
            for (entity in entities) next[entity.dateIso to entity.deviceId] = entity
            rows.value = next
        }
    }

    @Test
    fun returningReadComicToFirstPageKeepsReadStatusUntilExplicitlyUnmarked() = runTest {
        val dao = FakeComicReadingStateDao()
        val repo = ComicStateRepository(dao = dao, scope = backgroundScope)

        repo.markRead(storedName = "comic_a", isRead = true, pageCount = 56)
        assertTrue(dao.getByStoredName("comic_a")?.isRead == true)

        // Turning back to page 1 (index 0) must keep isRead = true
        repo.updateProgress(
            storedName = "comic_a",
            currentPage = 0,
            pageCount = 56,
            isRead = false,
            bookmarks = emptyList(),
        )
        val afterPage1 = dao.getByStoredName("comic_a")!!
        assertEquals(0, afterPage1.currentPage)
        assertTrue(afterPage1.isRead)

        // Explicit un-mark clears isRead
        repo.markRead(storedName = "comic_a", isRead = false, pageCount = 56)
        assertFalse(dao.getByStoredName("comic_a")?.isRead == true)
    }

    @Test
    fun recordsDailyActivityWithJumpClampingAndSkipsSealedComics() = runTest {
        val dao = FakeComicReadingStateDao()
        val activityDao = FakeComicReadingActivityDao()
        val fixedClock = object : kotlin.time.Clock {
            override fun now(): kotlin.time.Instant = kotlin.time.Instant.fromEpochMilliseconds(1_798_880_000_000L) // 2027-01-02
        }
        val repo = ComicStateRepository(
            dao = dao,
            scope = backgroundScope,
            clock = fixedClock,
            activityDao = activityDao,
            localDeviceId = "mac-1",
        )

        // Forward 3 pages -> +3 pages
        repo.updateProgress("plain_a", currentPage = 3, pageCount = 48, isRead = false, bookmarks = emptyList())
        // Big jump (+30 pages) -> clamped to +1 page
        repo.updateProgress("plain_a", currentPage = 33, pageCount = 48, isRead = false, bookmarks = emptyList())
        // Backward page turn -> +0 pages
        repo.updateProgress("plain_a", currentPage = 10, pageCount = 48, isRead = false, bookmarks = emptyList())
        // Finish comic -> +1 volume
        repo.markRead("plain_a", isRead = true, pageCount = 48)
        // Re-mark already read -> +0 volume
        repo.markRead("plain_a", isRead = true, pageCount = 48)
        // Sealed comic must never leak activity into plaintext SQLite
        repo.updateProgress("sealed_a", currentPage = 5, pageCount = 40, isRead = true, bookmarks = emptyList(), sealedContainerUuid = "vault-1")

        val rows = activityDao.getAll()
        assertEquals(1, rows.size)
        assertEquals("mac-1", rows[0].deviceId)
        assertEquals(4, rows[0].pagesRead)
        assertEquals(1, rows[0].volumesFinished)
    }

    @Test
    fun mergesMultiDeviceReadingActivityUsingMaxPerDeviceBucket() {
        val local = listOf(
            ComicReadingActivityDto("2027-01-02", "mac", pagesRead = 20, volumesFinished = 1, updatedAt = 100L),
            ComicReadingActivityDto("2027-01-02", "ipad", pagesRead = 5, volumesFinished = 0, updatedAt = 50L),
        )
        val remote = listOf(
            ComicReadingActivityDto("2027-01-02", "mac", pagesRead = 12, volumesFinished = 0, updatedAt = 90L),
            ComicReadingActivityDto("2027-01-02", "ipad", pagesRead = 18, volumesFinished = 1, updatedAt = 120L),
            ComicReadingActivityDto("2027-01-01", "phone", pagesRead = 9, volumesFinished = 0, updatedAt = 80L),
            ComicReadingActivityDto("bad-date", "phone", pagesRead = 99, volumesFinished = 9, updatedAt = 99L),
        )
        val merged = mergeComicReadingActivityDtos(local, remote)
        assertEquals(3, merged.size)
        assertEquals(ComicReadingActivityDto("2027-01-01", "phone", 9, 0, 80L), merged[0])
        assertEquals(ComicReadingActivityDto("2027-01-02", "ipad", 18, 1, 120L), merged[1])
        assertEquals(ComicReadingActivityDto("2027-01-02", "mac", 20, 1, 100L), merged[2])
    }
}
