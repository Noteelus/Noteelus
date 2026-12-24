package com.melanoxy.noteelus.feature.agenda

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.FolderBranch
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.database.model.SpaceBranch
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaPinnedNoteView
import com.melanoxy.noteelus.data.agenda.AgendaResolvedNoteInfo
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_new_note
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaNoteTabsTest {

    private val weekStart = AgendaDate(2026, 12, 14)

    private fun taskView(
        uuid: String,
        title: String,
        linkedNoteUuid: String? = null,
        linkedNoteId: Long? = null,
        linkedNoteTitle: String? = null,
        linkedNoteIcon: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
        resolvedSubtaskNotesByUuid: Map<String, AgendaResolvedNoteInfo> = emptyMap(),
    ): AgendaTaskView = AgendaTaskView(
        task = AgendaTaskEntity(
            uuid = uuid,
            spaceId = 1L,
            title = title,
            linkedNoteUuid = linkedNoteUuid,
            subtasksJson = AgendaSubtaskCodec.encode(subtasks),
        ),
        linkedNoteId = linkedNoteId,
        linkedNoteTitle = linkedNoteTitle,
        linkedNoteIcon = linkedNoteIcon,
        resolvedSubtaskNotesByUuid = resolvedSubtaskNotesByUuid,
    )

    private fun sampleSnapshot(rolloverDismissed: Boolean = false): AgendaWeekSnapshot {
        val monIso = weekStart.toIso()
        val tueIso = weekStart.plusDays(1).toIso()
        return AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = weekStart.isoWeekKey(),
            templates = emptyList(),
            magnetInstancesByDay = emptyMap(),
            eventsByDay = mapOf(
                monIso to listOf(
                    AgendaCalendarEventView(
                        event = AgendaCalendarEventCacheEntity(
                            accountEmail = "",
                            calendarId = "local",
                            eventId = "ev1",
                            spaceId = 1L,
                            title = "Plombier",
                            startEpochMs = 0L,
                            endEpochMs = 3_600_000L,
                        ),
                        linkedNoteId = 10L,
                        linkedNoteTitle = "Dégats des eaux",
                        linkedNoteUuid = "u-10",
                        linkedNoteIcon = "droplet",
                    ),
                ),
            ),
            dayNotesByDay = mapOf(
                monIso to listOf(
                    AgendaPinnedNoteView(
                        pinned = AgendaPinnedNoteEntity(uuid = "dn-1", spaceId = 1L, noteUuid = "u-20", dateIso = monIso),
                        noteId = 20L,
                        title = "Facture eau",
                        isLockedOrMissing = false,
                    ),
                    AgendaPinnedNoteView(
                        pinned = AgendaPinnedNoteEntity(uuid = "dn-locked", spaceId = 1L, noteUuid = "u-locked", dateIso = monIso),
                        noteId = 99L,
                        title = "Chiffrée",
                        isLockedOrMissing = true,
                    ),
                ),
            ),
            dayTasksByDay = mapOf(
                tueIso to listOf(
                    taskView(
                        uuid = "dt-1",
                        title = "Mairie",
                        linkedNoteUuid = "u-30",
                        linkedNoteId = 30L,
                        linkedNoteTitle = "Renouvellement carte d'identité",
                        subtasks = listOf(
                            AgendaSubtask(id = "s1", title = "Photos", linkedNoteUuid = "u-31"),
                        ),
                        resolvedSubtaskNotesByUuid = mapOf(
                            "u-31" to AgendaResolvedNoteInfo(noteId = 31L, title = "Cabine photo"),
                        ),
                    ),
                    // Duplicate of note 10L from Monday event should be deduplicated
                    taskView(
                        uuid = "dt-dup",
                        title = "Relance",
                        linkedNoteUuid = "u-10",
                        linkedNoteId = 10L,
                        linkedNoteTitle = "Dégats des eaux",
                    ),
                ),
            ),
            daySubtasksByDay = mapOf(
                tueIso to listOf(
                    AgendaScheduledSubtaskView(
                        parentTaskUuid = "bt-1",
                        parentTaskTitle = "Voyage",
                        parentTaskPriority = false,
                        parentTaskBoardStatus = "TODO",
                        subtaskView = AgendaSubtaskView(
                            subtask = AgendaSubtask(id = "s2", title = "Billets", dueDateIso = tueIso, linkedNoteUuid = "u-40"),
                            linkedNoteId = 40L,
                            linkedNoteTitle = "Tickets train",
                        ),
                    ),
                ),
            ),
            boardTodoTasks = listOf(
                taskView("bt-todo", "Board todo", linkedNoteUuid = "u-50", linkedNoteId = 50L, linkedNoteTitle = "Note Todo"),
            ),
            boardWaitingTasks = listOf(
                taskView("bt-wait", "Board wait", linkedNoteUuid = "u-51", linkedNoteId = 51L, linkedNoteTitle = "Note Attente"),
            ),
            boardExpiredTasks = listOf(
                taskView("bt-exp", "Board exp", linkedNoteUuid = "u-52", linkedNoteId = 52L, linkedNoteTitle = "Note Expirée"),
            ),
            boardDoneTasks = listOf(
                taskView("bt-done", "Board done", linkedNoteUuid = "u-53", linkedNoteId = 53L, linkedNoteTitle = "Note Faite"),
            ),
            boardArchivedTasks = listOf(
                taskView("bt-arch", "Board arch", linkedNoteUuid = "u-90", linkedNoteId = 90L, linkedNoteTitle = "Note Archivée"),
            ),
            weeklyTasks = listOf(
                taskView("wt-1", "Weekly", linkedNoteUuid = "u-60", linkedNoteId = 60L, linkedNoteTitle = "Note Hebdo"),
            ),
            rolloverOpenTasks = listOf(
                taskView("ro-1", "Rollover", linkedNoteUuid = "u-70", linkedNoteId = 70L, linkedNoteTitle = "Note Report"),
            ),
            rolloverDismissed = rolloverDismissed,
            weeklyGoal = "",
            pinnedNotes = listOf(
                AgendaPinnedNoteView(
                    pinned = AgendaPinnedNoteEntity(uuid = "pin-1", spaceId = 2L, noteUuid = "u-80"),
                    noteId = 80L,
                    title = "Dashboard semaine",
                    isLockedOrMissing = false,
                    noteIcon = "star",
                ),
                // Duplicate of 20L
                AgendaPinnedNoteView(
                    pinned = AgendaPinnedNoteEntity(uuid = "pin-dup", spaceId = 1L, noteUuid = "u-20"),
                    noteId = 20L,
                    title = "Facture eau",
                    isLockedOrMissing = false,
                ),
                // Locked pinned note should be skipped
                AgendaPinnedNoteView(
                    pinned = AgendaPinnedNoteEntity(uuid = "pin-locked", spaceId = 1L, noteUuid = "u-locked-2"),
                    noteId = 98L,
                    title = "Verrouillée",
                    isLockedOrMissing = true,
                ),
            ),
        )
    }

    @Test
    fun collectAgendaTabNotesAggregatesAllSourcesDeduplicatesAndExcludesArchivedAndLocked() {
        val seeds = collectAgendaTabNotes(sampleSnapshot(rolloverDismissed = false))
        assertEquals(
            listOf(10L, 20L, 30L, 31L, 40L, 50L, 51L, 52L, 53L, 60L, 70L, 80L),
            seeds.map { it.noteId },
        )
        assertEquals("Dégats des eaux", seeds.first().title)
        assertEquals("droplet", seeds.first().icon)
        assertFalse(seeds.any { it.noteId == 90L }, "Archived board task note must be excluded")
        assertFalse(seeds.any { it.noteId == 99L || it.noteId == 98L }, "Locked/missing notes must be excluded")

        val withoutRollover = collectAgendaTabNotes(sampleSnapshot(rolloverDismissed = true))
        assertEquals(
            listOf(10L, 20L, 30L, 31L, 40L, 50L, 51L, 52L, 53L, 60L, 80L),
            withoutRollover.map { it.noteId },
        )
    }

    @Test
    fun buildAgendaNoteTabItemsDetachesFromFolderSiblingsAndResolvesAcrossSpaces() {
        val folderA = FolderEntity(id = 1L, name = "Maison", spaceId = 1L)
        val folderB = FolderEntity(id = 2L, name = "Travail", spaceId = 2L)
        val folderOther = FolderEntity(id = 3L, name = "Archives", spaceId = 1L)

        // Note 10 is in folderA alongside classic sibling 999 (which must NEVER appear in agenda tabs)
        val note10 = NoteEntity(id = 10L, uuid = "u-10", folderId = 1L, title = "Dégats des eaux (live)", content = "", isFavorite = true, icon = "wrench")
        val classicSibling = NoteEntity(id = 999L, uuid = "u-999", folderId = 1L, title = "Frère classique", content = "")
        // Note 80 lives in another Space
        val note80 = NoteEntity(id = 80L, uuid = "u-80", folderId = 2L, title = "Dashboard travail", content = "", isFavorite = false, icon = "briefcase")
        // Note 555 is outside agenda, sitting next to sibling 556 in folderOther
        val outsideNote = NoteEntity(id = 555L, uuid = "u-555", folderId = 3L, title = "Note hors agenda", content = "", isFavorite = true, icon = "book")
        val outsideSibling = NoteEntity(id = 556L, uuid = "u-556", folderId = 3L, title = "Frère hors agenda", content = "")

        val spacesTree = SpacesTree(
            activeSpaceId = 1L,
            spaces = listOf(
                SpaceBranch(
                    space = SpaceEntity(id = 1L, name = "Perso"),
                    tree = NotesTree(
                        folders = listOf(
                            FolderBranch(folder = folderA, notes = listOf(note10, classicSibling)),
                            FolderBranch(folder = folderOther, notes = listOf(outsideNote, outsideSibling)),
                        ),
                    ),
                ),
                SpaceBranch(
                    space = SpaceEntity(id = 2L, name = "Pro"),
                    tree = NotesTree(
                        folders = listOf(
                            FolderBranch(folder = folderB, notes = listOf(note80)),
                        ),
                    ),
                ),
            ),
        )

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
            pinnedNotes = listOf(
                AgendaPinnedNoteView(
                    pinned = AgendaPinnedNoteEntity(uuid = "p-10", spaceId = 1L, noteUuid = "u-10"),
                    noteId = 10L,
                    title = "Stale title",
                    isLockedOrMissing = false,
                ),
                AgendaPinnedNoteView(
                    pinned = AgendaPinnedNoteEntity(uuid = "p-80", spaceId = 2L, noteUuid = "u-80"),
                    noteId = 80L,
                    title = "Dashboard",
                    isLockedOrMissing = false,
                ),
            ),
            eventsByDay = emptyMap(),
        )

        // When an agenda note (10L) is open: only agenda notes appear, classic sibling 999L is excluded
        val agendaSelectedTabs = buildAgendaNoteTabItems(
            snapshot = snapshot,
            selectedNoteId = 10L,
            spacesTree = spacesTree,
            fallbackSelectedTab = NoteTabStateItem(0, 999L, "Frère classique", selected = false),
            readOnlyNoteIds = setOf(80L),
        )
        assertEquals(listOf(10L, 80L), agendaSelectedTabs.map { it.noteId })
        assertEquals(listOf(0, 1), agendaSelectedTabs.map { it.index })
        assertEquals("Dégats des eaux (live)", agendaSelectedTabs[0].title)
        assertTrue(agendaSelectedTabs[0].selected)
        assertTrue(agendaSelectedTabs[0].isFavorite)
        assertEquals("wrench", agendaSelectedTabs[0].icon)
        assertFalse(agendaSelectedTabs[0].isReadOnly)

        assertEquals("Dashboard travail", agendaSelectedTabs[1].title)
        assertFalse(agendaSelectedTabs[1].selected)
        assertEquals("briefcase", agendaSelectedTabs[1].icon)
        assertTrue(agendaSelectedTabs[1].isReadOnly)

        // When an outside note (555L) is open: only that single open note is prepended at index 0, never its sibling 556L
        val outsideOpenTabs = buildAgendaNoteTabItems(
            snapshot = snapshot,
            selectedNoteId = 555L,
            spacesTree = spacesTree,
            fallbackSelectedTab = NoteTabStateItem(0, 555L, "Note hors agenda", selected = true),
            readOnlyNoteIds = emptySet(),
        )
        assertEquals(listOf(555L, 10L, 80L), outsideOpenTabs.map { it.noteId })
        assertEquals(listOf(0, 1, 2), outsideOpenTabs.map { it.index })
        assertTrue(outsideOpenTabs[0].selected)
        assertFalse(outsideOpenTabs[1].selected)
        assertFalse(outsideOpenTabs.any { it.noteId == 556L })
    }

    @Test
    fun agendaTabBarSelectsClickedAgendaNoteAndHidesNewNoteButton() = runBlocking {
        val newNoteLabel = getString(Res.string.action_item_new_note)
        val tabsFlow = MutableStateFlow(
            listOf(
                NoteTabStateItem(index = 0, noteId = 10L, title = "Dégats des eaux", selected = true),
                NoteTabStateItem(index = 1, noteId = 80L, title = "Tickets train", selected = false),
            ),
        )
        val clickedIds = mutableListOf<Long>()

        TestScene {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                NoteeTabContent(
                    noteeTabUiState = NoteeTabUiState(
                        tabListStateFlow = tabsFlow,
                        onTabClick = { index ->
                            val target = tabsFlow.value[index].noteId
                            clickedIds += target
                            tabsFlow.value = tabsFlow.value.map { it.copy(selected = it.noteId == target) }
                        },
                        onAdditionalTabAction = {},
                    ),
                    withDriveWarning = false,
                    showAdditionalOptions = false,
                    showNewNoteButton = false,
                )
            }
        }.use { scene ->
            fun isTab(title: String) = { node: SemanticsNode ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } == true
            }
            fun isNewNote(node: SemanticsNode) =
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(newNoteLabel) == true

            repeat(5) { scene.renderFrame() }
            val secondTab = scene.boundsOf(isTab("Tickets train"))
            assertTrue(secondTab != null && !secondTab.isEmpty)

            // Hovering past the last tab must NOT reveal the "+" new-note button in Agenda mode
            scene.hoverAt(secondTab.right + 20f, secondTab.center.y)
            repeat(5) { scene.renderFrame() }
            assertNull(scene.boundsOf(::isNewNote))

            // Clicking the second tab navigates directly to that agenda note
            scene.clickAt(secondTab.center.x, secondTab.center.y)
            repeat(5) { scene.renderFrame() }
            assertEquals(listOf(80L), clickedIds)
            assertTrue(tabsFlow.value[1].selected)
        }
    }
}
