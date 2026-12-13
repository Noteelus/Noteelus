package com.melanoxy.noteelus.data.agenda

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.ui.screens.agenda.AgendaDesktopContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaNoteSplitPane
import com.melanoxy.noteelus.ui.screens.agenda.AgendaSideNotePanel
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_side_note_close
import noteelus.composeapp.generated.resources.agenda_side_note_editor
import noteelus.composeapp.generated.resources.agenda_side_note_expand
import noteelus.composeapp.generated.resources.agenda_side_note_preview
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AgendaSideNoteTest {

    @Test
    fun sideNotePreferencesPersistAndClampSplitRatio() {
        val settings = InMemoryDeviceSettings()
        val prefs = AgendaPreferences(settings)

        assertFalse(prefs.sideNoteOpenFlow.value)
        assertFalse(prefs.sideNoteShowPreviewFlow.value)
        assertEquals(0.58f, prefs.sideNoteSplitRatioFlow.value)

        prefs.setSideNoteOpen(true)
        prefs.setSideNoteShowPreview(true)
        prefs.setSideNoteSplitRatio(0.95f)
        assertTrue(prefs.sideNoteOpenFlow.value)
        assertTrue(prefs.sideNoteShowPreviewFlow.value)
        assertEquals(MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO, prefs.sideNoteSplitRatioFlow.value)

        prefs.setSideNoteSplitRatio(0.10f)
        assertEquals(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, prefs.sideNoteSplitRatioFlow.value)

        val reloaded = AgendaPreferences(settings)
        assertTrue(reloaded.sideNoteOpenFlow.value)
        assertTrue(reloaded.sideNoteShowPreviewFlow.value)
        assertEquals(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, reloaded.sideNoteSplitRatioFlow.value)
    }

    @Test
    fun splitPaneAndSideNotePanelSwitchModesAndTriggerCallbacks() = runBlocking {
        val editorLabel = getString(Res.string.agenda_side_note_editor)
        val previewLabel = getString(Res.string.agenda_side_note_preview)
        val expandTooltip = getString(Res.string.agenda_side_note_expand)
        val closeTooltip = getString(Res.string.agenda_side_note_close)

        var expanded = false
        var closed = false

        TestScene {
            NoteeTheme {
                var isPreview by remember { mutableStateOf(false) }
                AgendaNoteSplitPane(
                    splitRatio = 0.58f,
                    onSplitRatioChange = {},
                    agendaContent = {
                        Box(Modifier.fillMaxSize()) {
                            Text("AGENDA_BODY")
                        }
                    },
                    noteContent = {
                        AgendaSideNotePanel(
                            isPreview = isPreview,
                            onSetPreview = { isPreview = it },
                            onExpandFullNote = { expanded = true },
                            onCloseSideNote = { closed = true },
                            editorContent = { Text("EDITOR_BODY") },
                            previewContent = { Text("PREVIEW_BODY") },
                        )
                    },
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_note_split_pane" })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_note_splitter" })
            assertTrue(scene.texts.any { it.first == "AGENDA_BODY" })
            assertTrue(scene.texts.any { it.first == "EDITOR_BODY" })
            assertFalse(scene.texts.any { it.first == "PREVIEW_BODY" })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == previewLabel } == true
            }
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == "PREVIEW_BODY" })
            assertFalse(scene.texts.any { it.first == "EDITOR_BODY" })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == editorLabel } == true
            }
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == "EDITOR_BODY" })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(expandTooltip) == true
            }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(closeTooltip) == true
            }
            scene.renderFrame()
            assertTrue(expanded)
            assertTrue(closed)
        }
    }

    @Test
    fun agendaHeaderNoteToggleCallsCallback() = runBlocking {
        var toggled = 0
        val today = AgendaDate(2026, 12, 13)
        val weekStart = today.weekStartMonday()
        val snapshot = AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = weekStart.isoWeekKey(),
            templates = emptyList(),
            magnetInstancesByDay = emptyMap(),
            dayTasksByDay = emptyMap(),
            weeklyTasks = emptyList(),
            rolloverOpenTasks = emptyList(),
            rolloverDismissed = false,
            weeklyGoal = "",
            pinnedNotes = emptyList(),
            eventsByDay = emptyMap(),
        )
        val noopCallbacks = AgendaUiCallbacks(
            onClose = {},
            onShiftWeek = {},
            onResetToday = {},
            onSelectDay = {},
            onSetDesktopViewMode = {},
            onToggleStripOpen = {},
            onSyncCalendar = {},
            onOpenCalendarSettings = {},
            onOpenNewEvent = {},
            onEditEvent = {},
            onOpenAddDayTask = {},
            onOpenAddWeeklyTask = {},
            onToggleTaskDone = {},
            onToggleTaskPriority = {},
            onLinkNoteToTask = {},
            onUnlinkNoteFromTask = {},
            onDeleteTask = {},
            onPlaceMagnet = { _, _ -> },
            onToggleMagnetDone = {},
            onEditMagnetDetail = {},
            onToggleMagnetRepeat = {},
            onPromoteMagnetToEvent = {},
            onDeleteMagnetInstance = {},
            onOpenMagnetManager = {},
            onEditWeeklyGoal = {},
            onRolloverPreviousWeek = {},
            onDismissRollover = {},
            onOpenPinNotePicker = {},
            onUnpinNote = {},
            onOpenNote = {},
        )

        TestScene {
            NoteeTheme {
                AgendaDesktopContent(
                    snapshot = snapshot,
                    today = today,
                    selectedDateIso = today.toIso(),
                    viewMode = AgendaDesktopViewMode.Columns,
                    stripOpen = true,
                    spaces = emptyList(),
                    activeSpace = null,
                    defaultAccent = AccentColor.Coral,
                    syncStatus = AgendaCalendarSyncStatus.Idle,
                    isCalendarConnected = false,
                    callbacks = noopCallbacks,
                    isSideNoteOpen = false,
                    onToggleSideNote = { toggled++ },
                )
            }
        }.use { scene ->
            scene.renderFrame()
            scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_side_note_toggle" }
            scene.renderFrame()
            assertEquals(1, toggled)
        }
    }
}
