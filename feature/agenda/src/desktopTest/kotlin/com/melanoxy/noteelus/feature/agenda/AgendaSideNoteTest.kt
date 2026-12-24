package com.melanoxy.noteelus.feature.agenda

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
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO
import com.melanoxy.noteelus.data.agenda.MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_side_note_close
import com.melanoxy.noteelus.core.resources.agenda_side_note_editor
import com.melanoxy.noteelus.core.resources.agenda_side_note_preview
import com.melanoxy.noteelus.core.resources.tab_bar_to_advanced
import com.melanoxy.noteelus.core.resources.tab_bar_to_minimal
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
        val expandTooltip = getString(Res.string.tab_bar_to_minimal)
        val shrinkTooltip = getString(Res.string.tab_bar_to_advanced)
        val closeTooltip = getString(Res.string.agenda_side_note_close)

        var minimalToggled = 0
        var closed = false

        TestScene {
            NoteeTheme {
                var isPreview by remember { mutableStateOf(false) }
                var isMinimal by remember { mutableStateOf(false) }
                AgendaNoteSplitPane(
                    isSideNoteOpen = true,
                    onOpenSideNote = {},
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
                            isMinimal = isMinimal,
                            onSetPreview = { isPreview = it },
                            onToggleMinimalist = {
                                minimalToggled++
                                isMinimal = !isMinimal
                            },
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
            scene.renderFrame()
            assertEquals(1, minimalToggled)
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(shrinkTooltip) == true })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(closeTooltip) == true
            }
            scene.renderFrame()
            assertTrue(closed)
        }
    }

    @Test
    fun foldedSplitPaneShowsRightEdgeCaretAndUnfoldsOnClick() = runBlocking {
        var openCalls = 0
        TestScene {
            NoteeTheme {
                var isOpen by remember { mutableStateOf(false) }
                AgendaNoteSplitPane(
                    isSideNoteOpen = isOpen,
                    onOpenSideNote = {
                        openCalls++
                        isOpen = true
                    },
                    splitRatio = 0.58f,
                    onSplitRatioChange = {},
                    agendaContent = {
                        Box(Modifier.fillMaxSize()) {
                            Text("AGENDA_BODY")
                        }
                    },
                    noteContent = {
                        Box(Modifier.fillMaxSize()) {
                            Text("EDITOR_BODY")
                        }
                    },
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_side_note_unfold" })
            assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_note_splitter" })
            assertTrue(scene.texts.any { it.first == "AGENDA_BODY" })
            assertFalse(scene.texts.any { it.first == "EDITOR_BODY" })

            scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_side_note_unfold" }
            scene.renderFrame()

            assertEquals(1, openCalls)
            assertTrue(scene.texts.any { it.first == "EDITOR_BODY" })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_note_splitter" })
            assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_side_note_unfold" })
        }
    }

    @Test
    fun anAgendaTooNarrowStandsAloneAndSaysSo() = runBlocking {
        var fits: Boolean? = null
        TestScene(width = 700) {
            NoteeTheme {
                AgendaNoteSplitPane(
                    isSideNoteOpen = true,
                    onOpenSideNote = {},
                    splitRatio = 0.58f,
                    onSplitRatioChange = {},
                    agendaContent = { Text("AGENDA_BODY") },
                    noteContent = { Text("EDITOR_BODY") },
                    minWidthForSideNote = 720.dp,
                    onSideNoteFitsChange = { fits = it },
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertEquals(false, fits)
            assertTrue(scene.texts.any { it.first == "AGENDA_BODY" })
            assertFalse(scene.texts.any { it.first == "EDITOR_BODY" })
            assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_side_note_unfold" })
        }
    }

    @Test
    fun noteDestinationPreferencesAndDefaultResolutionWorkAcrossFoldersAndContainers() {
        val settings = InMemoryDeviceSettings()
        val prefs = AgendaPreferences(settings)

        assertNull(prefs.lastNoteSpaceId())
        assertNull(prefs.lastNotePlace())

        prefs.setLastNoteDestination(2L, NotePlace.Folder(42L))
        assertEquals(2L, prefs.lastNoteSpaceId())
        assertEquals(NotePlace.Folder(42L), prefs.lastNotePlace())

        prefs.setLastNoteDestination(3L, NotePlace.Container(77L))
        val reloaded = AgendaPreferences(settings)
        assertEquals(3L, reloaded.lastNoteSpaceId())
        assertEquals(NotePlace.Container(77L), reloaded.lastNotePlace())

        val inboxFolder = AgendaNoteDestination.ExistingPlace(1L, NotePlace.Folder(10L), "Inbox")
        val agendaFolder = AgendaNoteDestination.ExistingPlace(1L, NotePlace.Folder(11L), "Agenda")
        val workContainer = AgendaNoteDestination.ExistingPlace(1L, NotePlace.Container(20L), "Projects")
        val createAgendaInSpace2 = AgendaNoteDestination.CreateAgendaFolder(2L)
        val destinations = listOf(inboxFolder, agendaFolder, workContainer, createAgendaInSpace2)

        // 1. Remembers last selected place when matching Space & present
        assertEquals(
            workContainer,
            defaultAgendaNoteDestination(1L, destinations, lastSpaceId = 1L, lastPlace = NotePlace.Container(20L)),
        )
        // 2. Falls back to root "Agenda" folder when no valid remembered destination for this Space
        assertEquals(
            agendaFolder,
            defaultAgendaNoteDestination(1L, destinations, lastSpaceId = 2L, lastPlace = NotePlace.Folder(99L)),
        )
        // 3. Falls back to first existing place when no "Agenda" folder exists
        assertEquals(
            inboxFolder,
            defaultAgendaNoteDestination(1L, listOf(inboxFolder, workContainer), lastSpaceId = null, lastPlace = null),
        )
        // 4. Falls back to CreateAgendaFolder when the Space has no folders/containers yet
        assertEquals(
            createAgendaInSpace2,
            defaultAgendaNoteDestination(2L, destinations, lastSpaceId = null, lastPlace = null),
        )
    }
}
