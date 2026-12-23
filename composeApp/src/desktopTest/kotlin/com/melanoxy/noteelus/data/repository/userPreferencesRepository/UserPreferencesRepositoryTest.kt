package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.core.common.Platform
import com.melanoxy.noteelus.core.common.PlatformCategory
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.PaneFont
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptDesktopLayout
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptLayoutMode
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.WindowBounds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
        assertEquals(LayoutMode.Rendered, preferences.keptLayoutMode) // the desktop opens on the pane alone
        assertEquals(DesktopLayout(), preferences.keptDesktopLayout)
        assertEquals(false, preferences.noteeIsAlwaysOnTop)
        assertEquals(1.0f, preferences.textScale)
    }

    // The mode in the column of the old setting, whose 0 and 1 were Avancé and Minimal; the split,
    // the panels and the window in a column no version wrote. Neither needs a new schema
    @Test
    fun theLayoutIsWrittenAndReadBackInTheColumnsTheSchemaHad() = runTest {
        val layout = DesktopLayout(
            splitPosition = 0.62f,
            isExplorerOpen = true,
            isPaneFolded = true,
            window = WindowBounds(-1800, 20, 1400, 900),
        )
        repository.setLayout(LayoutMode.Minimal, layout)

        assertEquals(LayoutMode.Minimal, preferences().keptLayoutMode)
        assertEquals(layout.copy(isExplorerOpen = false), preferences().keptDesktopLayout)
        assertEquals(1, rawColumn("isEditorStartInMinimalistMode")?.toInt())
        assertEquals(layout.encode(), rawColumn("uniqueId"))
        // The one window is the line's window0, as Avancé's was; explorer is never persisted as open
        assertEquals("split=620;explorer=0;folded=1;window0=-1800,20,1400,900", rawColumn("uniqueId"))

        repository.setLayout(LayoutMode.Advanced, layout)
        assertEquals(0, rawColumn("isEditorStartInMinimalistMode")?.toInt())
        assertEquals(1, rowCount())
    }

    // A line written by hand, cut or from a later version: what can be read is, the rest is the default
    @Test
    fun anUnreadableLayoutFallsBackToTheDefaults() {
        assertEquals(DesktopLayout(), DesktopLayout.decode(null, LayoutMode.Rendered))
        assertEquals(DesktopLayout(), DesktopLayout.decode("nonsense;;=;split=abc;window0=1,2", LayoutMode.Advanced))
        assertEquals(DesktopLayout(isExplorerOpen = false), DesktopLayout.decode("explorer=1;split=9999;future=7", LayoutMode.Minimal))
        assertEquals(LayoutMode.Rendered, LayoutMode.ofStored(42))
        assertEquals(LayoutMode.Rendered, LayoutMode.ofStored(-1))
        // Cut in the middle of a window: what was whole before it is read
        assertEquals(
            DesktopLayout(splitPosition = 0.62f, isExplorerOpen = false, window = WindowBounds(1, 2, 3, 4)),
            DesktopLayout.decode("split=620;explorer=1;folded=0;window0=1,2,3,4;window1=30,40,5", LayoutMode.Advanced),
        )
        // The window cut is not one: another layout's whole one stands in
        assertEquals(
            DesktopLayout(splitPosition = 0.62f, isExplorerOpen = false, window = WindowBounds(1, 2, 3, 4)),
            DesktopLayout.decode("split=620;explorer=1;folded=0;window0=1,2,3,4;window1=30,40,5", LayoutMode.Minimal),
        )
        // Numbers no Int holds, a mode that does not exist, a split at an end or not a number
        for (opening in LayoutMode.entries) {
            assertEquals(DesktopLayout(), DesktopLayout.decode("window0=99999999999,1,2,3;window7=1,2,3,4;split=1000", opening))
            assertEquals(DesktopLayout(), DesktopLayout.decode("split=NaN;explorer=true;folded=yes;window2=1,2,3,4,5", opening))
            assertEquals(DesktopLayout(), DesktopLayout.decode("\u0000\n=;===;window1==,,,", opening))
        }
    }

    @Test
    fun editorFoldedLayoutRoundTripsAndYieldsToPaneFold() = runTest {
        val folded = DesktopLayout(splitPosition = 0.45f, isExplorerOpen = false, isEditorFolded = true)
        val encoded = folded.encode()
        assertTrue(encoded.contains("editorFolded=1"))
        assertEquals(folded, DesktopLayout.decode(encoded, LayoutMode.Advanced))

        val both = DesktopLayout(splitPosition = 0.45f, isPaneFolded = true, isEditorFolded = true)
        assertEquals(
            DesktopLayout(splitPosition = 0.45f, isPaneFolded = true, isEditorFolded = false),
            DesktopLayout.decode(both.encode(), LayoutMode.Advanced),
        )
        assertEquals(
            DesktopLayout(isPaneFolded = true, isEditorFolded = false),
            DesktopLayout.decode("editorFolded=1;folded=1", LayoutMode.Advanced),
        )
    }

    private suspend fun rawColumn(name: String): String? {
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT $name FROM userPreferences ORDER BY id LIMIT 1") {
                it.step()
                if (it.isNull(0)) null else it.getText(0)
            }
        }
    }

    @Test
    fun eachSettingIsWrittenAndReadBack() = runTest {
        repository.setSortMode(SortMode.Date)
        repository.setReopenLastNoteAtLaunch(false)
        repository.setLastOpenNoteId(42)
        repository.setEditorShowLineNumber(false)
        repository.setAlwaysOnTop(true)
        repository.setTextScale(1.25f)

        val preferences = preferences()
        assertEquals(SortMode.Date, preferences.sortMode)
        assertEquals(false, preferences.reopenLastNoteAtLaunch)
        assertEquals(42L, preferences.lastOpenNoteId)
        assertEquals(false, preferences.isEditorShowLineNumber)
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

    @Test
    fun theVersion2SettingsStartAsTheAppWasAndAreReadBack() = runTest {
        val fresh = preferences()
        assertEquals(ThemeMode.Light, fresh.themeMode)
        assertEquals(DarkBackground.Graphite, fresh.darkBackground)
        assertEquals(AccentColor.Coral, fresh.accentColor)
        assertEquals(AppLanguage.System, fresh.language)
        assertEquals(false, fresh.trashAutoEmpty)
        assertEquals(EditorFont.Mono, fresh.editorFont)
        assertEquals(PaneFont.Inter, repository.paneFontFlow.value)
        assertEquals(1.0f, fresh.editorLineSpacing)
        assertEquals(true, fresh.scrollSync)
        assertEquals(false, fresh.autoBackupEnabled)
        assertEquals("", fresh.explorerOpenFolderIds)

        repository.setThemeMode(ThemeMode.Dark)
        repository.setDarkBackground(DarkBackground.Moka)
        repository.setAccentColor(AccentColor.Violet)
        repository.setLanguage(AppLanguage.English)
        repository.setTrashAutoEmpty(true)
        repository.setEditorFont(EditorFont.SpaceMono)
        repository.setPaneFont(PaneFont.Literata)
        repository.setEditorLineSpacing(1.5f)
        repository.setScrollSync(false)
        repository.setAutoBackup(true, "/Users/me/Backups")
        repository.setLastAutoBackupMillis(1234L)
        repository.setExplorerFavouritesOnly(true)
        repository.setExplorerOpenFolderIds(setOf(7L, 2L))

        val written = preferences()
        assertEquals(ThemeMode.Dark, written.themeMode)
        assertEquals(DarkBackground.Moka, written.darkBackground)
        assertEquals(AccentColor.Violet, written.accentColor)
        assertEquals(AppLanguage.English, written.language)
        assertEquals(true, written.trashAutoEmpty)
        assertEquals(EditorFont.SpaceMono, written.editorFont)
        assertEquals(PaneFont.Literata, repository.paneFontFlow.value)
        assertEquals(1.5f, written.editorLineSpacing)
        assertEquals(false, written.scrollSync)
        assertEquals(true, written.autoBackupEnabled)
        assertEquals("/Users/me/Backups", written.autoBackupFolder)
        assertEquals(1234L, written.lastAutoBackupMillis)
        assertEquals(true, written.explorerFavouritesOnly)
        assertEquals("2,7", written.explorerOpenFolderIds)

        repository.setEditorFont(EditorFont.CascadiaCode)
        repository.setPaneFont(PaneFont.Nunito)
        assertEquals(EditorFont.CascadiaCode, preferences().editorFont)
        assertEquals(PaneFont.Nunito, repository.paneFontFlow.value)
        // Legacy "Inter" / "IbmPlexMono" / "PtMono" values stored in Room DB fall back safely to JetBrains Mono
        assertEquals(EditorFont.Mono, EditorFont.fromWire("Inter"))
        assertEquals(EditorFont.Mono, EditorFont.fromWire("IbmPlexMono"))
        assertEquals(EditorFont.Mono, EditorFont.fromWire("PtMono"))
        assertEquals(EditorFont.Mono, EditorFont.fromWire(null))
        assertEquals(EditorFont.Mono, EditorFont.fromWire("UnknownFont"))
        assertEquals(PaneFont.Inter, PaneFont.fromWire("UnknownFont"))
    }

    @Test
    fun theLineSpacingStaysInItsRangeAndNaNChangesNothing() = runTest {
        repository.setEditorLineSpacing(9f)
        assertEquals(2.0f, preferences().editorLineSpacing)
        repository.setEditorLineSpacing(0.2f)
        assertEquals(1.0f, preferences().editorLineSpacing)
        repository.setEditorLineSpacing(Float.NaN)
        assertEquals(1.0f, preferences().editorLineSpacing)
    }

    @Test
    fun turningTheBackupOffKeepsItsFolder() = runTest {
        repository.setAutoBackup(true, "/backups")
        repository.setAutoBackup(false, null)
        assertEquals(false, preferences().autoBackupEnabled)
        assertEquals("/backups", preferences().autoBackupFolder)
    }
}
