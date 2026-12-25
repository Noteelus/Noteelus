package com.melanoxy.noteelus.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ComicReadingStateDao {
    @Query("SELECT * FROM comic_reading_state WHERE deletedAt IS NULL")
    fun observeActive(): Flow<List<ComicReadingStateEntity>>

    @Query("SELECT * FROM comic_reading_state")
    suspend fun getAll(): List<ComicReadingStateEntity>

    @Query("SELECT * FROM comic_reading_state WHERE storedName = :storedName LIMIT 1")
    suspend fun getByStoredName(storedName: String): ComicReadingStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ComicReadingStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ComicReadingStateEntity>)

    @Query("DELETE FROM comic_reading_state WHERE storedName = :storedName")
    suspend fun deleteByStoredName(storedName: String)
}
