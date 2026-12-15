package com.melanoxy.noteelus.ui.screens.notesMap

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesMapFilterPreferencesTest {

    private class CountingDeviceSettings : DeviceSettings {
        private val delegate = InMemoryDeviceSettings()
        val writeCounts = mutableMapOf<String, Int>()

        private fun bump(key: String) {
            writeCounts[key] = (writeCounts[key] ?: 0) + 1
        }

        override fun boolean(key: String): Boolean? = delegate.boolean(key)
        override fun setBoolean(key: String, value: Boolean) {
            bump(key)
            delegate.setBoolean(key, value)
        }

        override fun int(key: String): Int? = delegate.int(key)
        override fun setInt(key: String, value: Int) {
            bump(key)
            delegate.setInt(key, value)
        }

        override fun float(key: String): Float? = delegate.float(key)
        override fun setFloat(key: String, value: Float) {
            bump(key)
            delegate.setFloat(key, value)
        }

        override fun long(key: String): Long? = delegate.long(key)
        override fun setLong(key: String, value: Long) {
            bump(key)
            delegate.setLong(key, value)
        }

        override fun string(key: String): String? = delegate.string(key)
        override fun setString(key: String, value: String) {
            bump(key)
            delegate.setString(key, value)
        }
    }

    @Test
    fun loadReturnsDefaultsWhenDeviceSettingsIsEmpty() {
        val prefs = NotesMapFilterPreferences(InMemoryDeviceSettings())
        assertEquals(NotesMapFilterState(), prefs.load())
    }

    @Test
    fun saveAndLoadRoundTripAllPersistedFieldsAndIgnoreEphemeralState() {
        val settings = InMemoryDeviceSettings()
        val writer = NotesMapFilterPreferences(settings)

        val custom = NotesMapFilterState(
            viewMode = NotesMapViewMode.LOCAL,
            selectedSpaceId = 42L,
            similarityThreshold = 0.74f,
            showSemanticEdges = false,
            showExplicitLinks = false,
            showMediaNodes = false,
            showUnindexedNotes = false,
            searchQuery = "Lisbonne",
            showDiagnosticsPopover = true,
            showFiltersPopover = true,
        )
        writer.save(custom)

        val restored = NotesMapFilterPreferences(settings).load()
        assertEquals(NotesMapViewMode.LOCAL, restored.viewMode)
        assertEquals(42L, restored.selectedSpaceId)
        assertEquals(0.74f, restored.similarityThreshold, 0.0001f)
        assertFalse(restored.showSemanticEdges)
        assertFalse(restored.showExplicitLinks)
        assertFalse(restored.showMediaNodes)
        assertFalse(restored.showUnindexedNotes)
        assertEquals("", restored.searchQuery)
        assertFalse(restored.showDiagnosticsPopover)
        assertFalse(restored.showFiltersPopover)

        // Verify clearing selectedSpaceId back to null ("All spaces") persists across reload
        writer.save(restored.copy(selectedSpaceId = null))
        assertNull(NotesMapFilterPreferences(settings).load().selectedSpaceId)
    }

    @Test
    fun loadClampsOutOfRangeThresholdAndFallsBackOnUnknownViewMode() {
        val settings = InMemoryDeviceSettings().apply {
            setString(NotesMapFilterKeys.VIEW_MODE, "UNKNOWN_MODE")
            setLong(NotesMapFilterKeys.SELECTED_SPACE_ID, 0L)
            setFloat(NotesMapFilterKeys.SIMILARITY_THRESHOLD, 0.99f)
        }

        val loaded = NotesMapFilterPreferences(settings).load()
        assertEquals(NotesMapViewMode.GLOBAL, loaded.viewMode)
        assertNull(loaded.selectedSpaceId)
        assertEquals(NOTES_MAP_MAX_THRESHOLD, loaded.similarityThreshold, 0.0001f)

        settings.setFloat(NotesMapFilterKeys.SIMILARITY_THRESHOLD, 0.10f)
        assertEquals(NOTES_MAP_MIN_THRESHOLD, NotesMapFilterPreferences(settings).load().similarityThreshold, 0.0001f)
    }

    @Test
    fun saveWritesOnlyChangedKeys() {
        val settings = CountingDeviceSettings()
        val prefs = NotesMapFilterPreferences(settings)

        val initial = prefs.load()
        prefs.save(initial)
        assertTrue(settings.writeCounts.isEmpty(), "Expected 0 writes when saving unchanged defaults")

        val updated = initial.copy(showMediaNodes = false)
        prefs.save(updated)
        assertEquals(mapOf(NotesMapFilterKeys.SHOW_MEDIA_NODES to 1), settings.writeCounts)

        prefs.save(updated)
        assertEquals(mapOf(NotesMapFilterKeys.SHOW_MEDIA_NODES to 1), settings.writeCounts)
    }

    @Test
    fun hasNonDefaultDisplayFiltersDetectsToggleOrThresholdChanges() {
        val defaults = NotesMapFilterState()
        assertFalse(defaults.hasNonDefaultDisplayFilters())
        assertFalse(defaults.copy(viewMode = NotesMapViewMode.LOCAL, selectedSpaceId = 7L).hasNonDefaultDisplayFilters())

        assertTrue(defaults.copy(showSemanticEdges = false).hasNonDefaultDisplayFilters())
        assertTrue(defaults.copy(showExplicitLinks = false).hasNonDefaultDisplayFilters())
        assertTrue(defaults.copy(showMediaNodes = false).hasNonDefaultDisplayFilters())
        assertTrue(defaults.copy(showUnindexedNotes = false).hasNonDefaultDisplayFilters())
        assertTrue(defaults.copy(similarityThreshold = 0.70f).hasNonDefaultDisplayFilters())
    }
}
