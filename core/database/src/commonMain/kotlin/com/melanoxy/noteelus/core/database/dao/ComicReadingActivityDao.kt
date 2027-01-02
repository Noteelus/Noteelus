package com.melanoxy.noteelus.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ComicReadingActivityDao {
    @Query("SELECT * FROM comic_reading_activity ORDER BY dateIso DESC")
    fun observeAll(): Flow<List<ComicReadingActivityEntity>>

    @Query("SELECT * FROM comic_reading_activity")
    suspend fun getAll(): List<ComicReadingActivityEntity>

    @Query("SELECT * FROM comic_reading_activity WHERE dateIso = :dateIso AND deviceId = :deviceId LIMIT 1")
    suspend fun getForDayAndDevice(dateIso: String, deviceId: String): ComicReadingActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ComicReadingActivityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ComicReadingActivityEntity>)
}
