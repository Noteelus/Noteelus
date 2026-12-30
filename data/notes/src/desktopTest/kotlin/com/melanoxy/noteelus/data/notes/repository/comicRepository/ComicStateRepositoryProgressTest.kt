package com.melanoxy.noteelus.data.notes.repository.comicRepository

import com.melanoxy.noteelus.core.database.dao.ComicReadingStateDao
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
}
