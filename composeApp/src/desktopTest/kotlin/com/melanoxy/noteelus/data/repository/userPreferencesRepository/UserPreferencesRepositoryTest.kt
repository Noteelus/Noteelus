package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.Platform
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The settings of this device, in the preferences row the app already keeps
class UserPreferencesRepositoryTest {

    private val database = inMemoryNoteeDatabase()
    private val repository = UserPreferencesRepositoryImp(database.userPreferencesDao())

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    private suspend fun preferences(): UserPreferencesEntity = repository.userPreferencesFlow.first()

    private suspend fun rowCount(): Long {
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM userPreferences") {
                it.step()
                it.getLong(0)
            }
        }
    }

    @Test
    fun aFreshInstallReadsTheDefaults() = runTest {
        val preferences = preferences()

        assertEquals(SortMode.Manual, preferences.sortMode)
        assertEquals(true, preferences.reopenLastNoteAtLaunch) // the owner said yes
        assertEquals(null, preferences.lastOpenNoteId)
        assertEquals(true, preferences.isEditorShowLineNumber)
        assertEquals(false, preferences.isEditorStartInMinimalistMode)
        assertEquals(false, preferences.noteeIsAlwaysOnTop)
        assertEquals(1.0f, preferences.textScale)
    }

    @Test
    fun eachSettingIsWrittenAndReadBack() = runTest {
        repository.setSortMode(SortMode.Date)
        repository.setReopenLastNoteAtLaunch(false)
        repository.setLastOpenNoteId(42)
        repository.setEditorShowLineNumber(false)
        repository.setEditorStartInMinimalistMode(true)
        repository.setAlwaysOnTop(true)
        repository.setTextScale(1.25f)

        val preferences = preferences()
        assertEquals(SortMode.Date, preferences.sortMode)
        assertEquals(false, preferences.reopenLastNoteAtLaunch)
        assertEquals(42L, preferences.lastOpenNoteId)
        assertEquals(false, preferences.isEditorShowLineNumber)
        assertEquals(true, preferences.isEditorStartInMinimalistMode)
        assertEquals(true, preferences.noteeIsAlwaysOnTop)
        assertEquals(1.25f, preferences.textScale)

        repository.setLastOpenNoteId(null) // a draft is open
        assertEquals(null, preferences().lastOpenNoteId)
        assertEquals(SortMode.Date, preferences().sortMode)
    }

    // App writes the row at launch, a setting may come first. Neither undoes the other
    @Test
    fun aSettingWrittenBeforeTheRowIsKeptInOneRow() = runTest {
        repository.setSortMode(SortMode.Name)
        assertEquals(1, rowCount())
        assertEquals(SortMode.Name, preferences().sortMode)

        repository.setLastOpenNoteId(7)
        assertEquals(1, rowCount())
        assertEquals(SortMode.Name, preferences().sortMode)
        assertEquals(7L, preferences().lastOpenNoteId)
    }

    @Test
    fun aSettingKeepsTheRowAppWrote() = runTest {
        val platform = Platform("Mac", PlatformCategory.DESKTOP, PlatformOs.entries.first(), "15", "Mac", "Apple")
        database.userPreferencesDao().upsert(UserPreferencesEntity(platform = platform, appVersionCode = 12))

        repository.setEditorShowLineNumber(false)

        assertEquals(1, rowCount())
        assertEquals(platform, preferences().platform)
        assertEquals(12, preferences().appVersionCode)
        assertEquals(false, preferences().isEditorShowLineNumber)
    }

    @Test
    fun theTextScaleStaysWithinItsRange() = runTest {
        repository.setTextScale(0.5f)
        assertEquals(0.8f, preferences().textScale)

        repository.setTextScale(2f)
        assertEquals(1.6f, preferences().textScale)

        repository.setTextScale(Float.NEGATIVE_INFINITY)
        assertEquals(0.8f, preferences().textScale)

        repository.setTextScale(0.8f)
        assertEquals(0.8f, preferences().textScale)
        repository.setTextScale(1.6f)
        assertEquals(1.6f, preferences().textScale)
        assertEquals(0.8f..1.6f, TEXT_SCALE_RANGE)
    }

    // A slider never gives one, and the database would refuse it: SQLite stores NaN as NULL
    @Test
    fun aNaNLeavesTheTextScaleAsItWas() = runTest {
        repository.setTextScale(1.2f)

        repository.setTextScale(Float.NaN)

        assertEquals(1.2f, preferences().textScale)
    }
}
