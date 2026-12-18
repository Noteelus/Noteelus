package com.melanoxy.noteelus.ui.screens.notesMap

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlin.math.abs

object NotesMapFilterKeys {
    const val VIEW_MODE = "notesMap.viewMode"
    const val SELECTED_SPACE_ID = "notesMap.selectedSpaceId"
    const val SIMILARITY_THRESHOLD = "notesMap.similarityThreshold"
    const val SHOW_SEMANTIC_EDGES = "notesMap.showSemanticEdges"
    const val SHOW_EXPLICIT_LINKS = "notesMap.showExplicitLinks"
    const val SHOW_MEDIA_NODES = "notesMap.showMediaNodes"
    const val SHOW_UNINDEXED_NOTES = "notesMap.showUnindexedNotes"
}

const val NOTES_MAP_MIN_THRESHOLD = 0.45f
const val NOTES_MAP_MAX_THRESHOLD = 0.85f
private const val NO_SPACE_ID = -1L

/**
 * Persists durable Notes Map display filters in [DeviceSettings] without touching the Room schema.
 * Ephemeral UI state (`searchQuery`, open popovers) intentionally stays session-local.
 */
class NotesMapFilterPreferences(
    private val settings: DeviceSettings,
) {
    private data class PersistedSnapshot(
        val viewMode: NotesMapViewMode,
        val selectedSpaceId: Long?,
        val similarityThreshold: Float,
        val showSemanticEdges: Boolean,
        val showExplicitLinks: Boolean,
        val showMediaNodes: Boolean,
        val showUnindexedNotes: Boolean,
    )

    private var lastPersisted: PersistedSnapshot? = null

    fun load(): NotesMapFilterState {
        val defaults = NotesMapFilterState()
        val viewMode = settings.string(NotesMapFilterKeys.VIEW_MODE)
            ?.let { raw -> NotesMapViewMode.entries.firstOrNull { it.name == raw } }
            ?: defaults.viewMode
        val selectedSpaceId = settings.long(NotesMapFilterKeys.SELECTED_SPACE_ID)
            ?.takeIf { it > 0L }
        val threshold = settings.float(NotesMapFilterKeys.SIMILARITY_THRESHOLD)
            ?.takeIf { it.isFinite() }
            ?.coerceIn(NOTES_MAP_MIN_THRESHOLD, NOTES_MAP_MAX_THRESHOLD)
            ?: defaults.similarityThreshold
        val showSemanticEdges = settings.boolean(NotesMapFilterKeys.SHOW_SEMANTIC_EDGES)
            ?: defaults.showSemanticEdges
        val showExplicitLinks = settings.boolean(NotesMapFilterKeys.SHOW_EXPLICIT_LINKS)
            ?: defaults.showExplicitLinks
        val showMediaNodes = settings.boolean(NotesMapFilterKeys.SHOW_MEDIA_NODES)
            ?: defaults.showMediaNodes
        val showUnindexedNotes = settings.boolean(NotesMapFilterKeys.SHOW_UNINDEXED_NOTES)
            ?: defaults.showUnindexedNotes

        val snapshot = PersistedSnapshot(
            viewMode = viewMode,
            selectedSpaceId = selectedSpaceId,
            similarityThreshold = threshold,
            showSemanticEdges = showSemanticEdges,
            showExplicitLinks = showExplicitLinks,
            showMediaNodes = showMediaNodes,
            showUnindexedNotes = showUnindexedNotes,
        )
        lastPersisted = snapshot

        return NotesMapFilterState(
            viewMode = snapshot.viewMode,
            selectedSpaceId = snapshot.selectedSpaceId,
            similarityThreshold = snapshot.similarityThreshold,
            showSemanticEdges = snapshot.showSemanticEdges,
            showExplicitLinks = snapshot.showExplicitLinks,
            showMediaNodes = snapshot.showMediaNodes,
            showUnindexedNotes = snapshot.showUnindexedNotes,
        )
    }

    fun save(state: NotesMapFilterState) {
        val defaults = NotesMapFilterState()
        val sanitizedThreshold = state.similarityThreshold
            .takeIf { it.isFinite() }
            ?.coerceIn(NOTES_MAP_MIN_THRESHOLD, NOTES_MAP_MAX_THRESHOLD)
            ?: defaults.similarityThreshold
        val next = PersistedSnapshot(
            viewMode = state.viewMode,
            selectedSpaceId = state.selectedSpaceId?.takeIf { it > 0L },
            similarityThreshold = sanitizedThreshold,
            showSemanticEdges = state.showSemanticEdges,
            showExplicitLinks = state.showExplicitLinks,
            showMediaNodes = state.showMediaNodes,
            showUnindexedNotes = state.showUnindexedNotes,
        )
        val prev = lastPersisted
        if (prev == next) return

        settings.batch {
            if (prev == null || prev.viewMode != next.viewMode) {
                setString(NotesMapFilterKeys.VIEW_MODE, next.viewMode.name)
            }
            if (prev == null || prev.selectedSpaceId != next.selectedSpaceId) {
                setLong(NotesMapFilterKeys.SELECTED_SPACE_ID, next.selectedSpaceId ?: NO_SPACE_ID)
            }
            if (prev == null || prev.similarityThreshold != next.similarityThreshold) {
                setFloat(NotesMapFilterKeys.SIMILARITY_THRESHOLD, next.similarityThreshold)
            }
            if (prev == null || prev.showSemanticEdges != next.showSemanticEdges) {
                setBoolean(NotesMapFilterKeys.SHOW_SEMANTIC_EDGES, next.showSemanticEdges)
            }
            if (prev == null || prev.showExplicitLinks != next.showExplicitLinks) {
                setBoolean(NotesMapFilterKeys.SHOW_EXPLICIT_LINKS, next.showExplicitLinks)
            }
            if (prev == null || prev.showMediaNodes != next.showMediaNodes) {
                setBoolean(NotesMapFilterKeys.SHOW_MEDIA_NODES, next.showMediaNodes)
            }
            if (prev == null || prev.showUnindexedNotes != next.showUnindexedNotes) {
                setBoolean(NotesMapFilterKeys.SHOW_UNINDEXED_NOTES, next.showUnindexedNotes)
            }
        }
        lastPersisted = next
    }
}

/**
 * Returns true when any display filter inside the Filters popover differs from its default value.
 */
fun NotesMapFilterState.hasNonDefaultDisplayFilters(): Boolean {
    val defaults = NotesMapFilterState()
    return !showSemanticEdges ||
        !showExplicitLinks ||
        !showMediaNodes ||
        !showUnindexedNotes ||
        abs(similarityThreshold - defaults.similarityThreshold) >= 0.005f
}
