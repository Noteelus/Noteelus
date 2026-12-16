package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaLinkableAttachment
import com.melanoxy.noteelus.data.agenda.AgendaLinkableEvent
import com.melanoxy.noteelus.data.agenda.AgendaLinkableNote
import com.melanoxy.noteelus.data.agenda.AgendaLinkableTask
import com.melanoxy.noteelus.data.agenda.AgendaLinkedNoteRef
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.AgendaResolvedAttachmentInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedNoteInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.agenda.DEFAULT_AGENDA_BOARD_HEIGHT_DP
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.semantic.AgendaSemanticScores
import com.melanoxy.noteelus.data.semantic.SemanticModality
import com.melanoxy.noteelus.ui.screens.agenda.AgendaAttachmentImportTarget
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardPanel
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardTaskChip
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardTaskDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaDesktopContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaNoteDestination
import com.melanoxy.noteelus.ui.screens.agenda.AgendaNotePickerDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaPickedLocalFile
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AgendaDragDropTest {

    private fun textEquals(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == expected } == true
    }

    private fun sampleSpaces() = listOf(
        SpaceEntity(id = 1L, name = "Personnel", accentColor = AccentColor.Coral),
    )

    private fun sampleSnapshot(): Pair<AgendaDate, AgendaWeekSnapshot> {
        val weekStart = AgendaDate(2026, 12, 7)
        val today = AgendaDate(2026, 12, 10)
        val templates = listOf(
            AgendaMagnetTemplateEntity("t-sport", 1L, "Sport", "run", "Green", 0),
            AgendaMagnetTemplateEntity("t-cart", 1L, "Courses", "cart", "Gold", 1),
        )
        return today to AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = weekStart.isoWeekKey(),
            templates = templates,
            magnetInstancesByDay = emptyMap(),
            dayTasksByDay = emptyMap(),
            weeklyTasks = emptyList(),
            rolloverOpenTasks = emptyList(),
            rolloverDismissed = false,
            weeklyGoal = "",
            pinnedNotes = emptyList(),
            eventsByDay = emptyMap(),
        )
    }

    private fun callbacks(
        onAttachDayNote: (String) -> Unit = {},
        onMoveBoardTaskStatus: (String, AgendaBoardStatus) -> Unit = { _, _ -> },
        onSetTaskDueDate: (String, String?) -> Unit = { _, _ -> },
        onToggleBoardSubtask: (String, String) -> Unit = { _, _ -> },
        onAddBoardSubtask: (String, String) -> Unit = { _, _ -> },
        onRenameBoardSubtask: (String, String, String) -> Unit = { _, _, _ -> },
        onDeleteBoardSubtask: (String, String) -> Unit = { _, _ -> },
        onReorderBoardSubtasks: (String, List<String>) -> Unit = { _, _ -> },
        onSetSubtaskDueDate: (String, String, String?) -> Unit = { _, _, _ -> },
        onLinkNoteToSubtask: (String, String) -> Unit = { _, _ -> },
        onUnlinkNoteFromSubtask: (String, String) -> Unit = { _, _ -> },
        onOpenNote: (Long) -> Unit = {},
        onPlace: (String, String) -> Unit,
    ) = AgendaUiCallbacks(
        onClose = {}, onShiftWeek = {}, onResetToday = {}, onSelectDay = {},
        onSetDesktopViewMode = {}, onToggleStripOpen = {},
        onSyncCalendar = {}, onOpenCalendarSettings = {}, onOpenNewEvent = {},
        onEditEvent = {}, onOpenAddDayTask = {}, onOpenAddWeeklyTask = {},
        onToggleTaskDone = {}, onToggleTaskPriority = {}, onLinkNoteToTask = {},
        onUnlinkNoteFromTask = {}, onDeleteTask = {}, onPlaceMagnet = onPlace,
        onToggleMagnetDone = {}, onEditMagnetDetail = {}, onToggleMagnetRepeat = {},
        onPromoteMagnetToEvent = {}, onDeleteMagnetInstance = {}, onOpenMagnetManager = {},
        onEditWeeklyGoal = {}, onRolloverPreviousWeek = {}, onDismissRollover = {},
        onOpenPinNotePicker = {}, onUnpinNote = {},
        onOpenAttachDayNote = onAttachDayNote,
        onOpenNote = onOpenNote,
        onMoveBoardTaskStatus = onMoveBoardTaskStatus,
        onSetTaskDueDate = onSetTaskDueDate,
        onToggleBoardSubtask = onToggleBoardSubtask,
        onAddBoardSubtask = onAddBoardSubtask,
        onRenameBoardSubtask = onRenameBoardSubtask,
        onDeleteBoardSubtask = onDeleteBoardSubtask,
        onReorderBoardSubtasks = onReorderBoardSubtasks,
        onSetSubtaskDueDate = onSetSubtaskDueDate,
        onLinkNoteToSubtask = onLinkNoteToSubtask,
        onUnlinkNoteFromSubtask = onUnlinkNoteFromSubtask,
    )

    @Test
    fun dragMagnetFromDockToDayCardPlacesMagnetInColumns() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val placed = mutableListOf<Pair<String, String>>()
            val spaces = sampleSpaces()
            val (today, snapshot) = sampleSnapshot()

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    // Simulate desktop sidebar (240dp) and top bar (48dp) offset in root coordinates.
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            callbacks = callbacks { tmplUuid, dateIso -> placed += tmplUuid to dateIso },
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val magnetBounds = assertNotNull(scene.boundsOf(textEquals("Sport")), "Sport magnet bounds")
                val thuCardBounds = assertNotNull(scene.boundsOf(textEquals("10")), "Thursday 10 card bounds")
                val dropTarget = thuCardBounds.center
                scene.drag(magnetBounds.center, dropTarget, steps = 16)
                scene.renderFrame()
                assertEquals(
                    listOf("t-sport" to "2026-12-10"),
                    placed,
                    "magnetBounds=$magnetBounds thuCardBounds=$thuCardBounds dropTarget=$dropTarget",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dragMagnetFromDockToDayRowPlacesMagnetInListView() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val placed = mutableListOf<Pair<String, String>>()
            val spaces = sampleSpaces()
            val (today, snapshot) = sampleSnapshot()

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.List,
                            stripOpen = false,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            callbacks = callbacks { tmplUuid, dateIso -> placed += tmplUuid to dateIso },
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val magnetBounds = assertNotNull(scene.boundsOf(textEquals("Courses")), "Courses magnet bounds")
                val friRowBounds = assertNotNull(scene.boundsOf(textEquals("11")), "Friday 11 row bounds")
                val dropTarget = friRowBounds.center
                scene.drag(magnetBounds.center, dropTarget, steps = 16)
                scene.renderFrame()
                assertEquals(
                    listOf("t-cart" to "2026-12-11"),
                    placed,
                    "magnetBounds=$magnetBounds friRowBounds=$friRowBounds dropTarget=$dropTarget",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun clickMagnetThenClickDayStillWorks() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val placed = mutableListOf<Pair<String, String>>()
            val spaces = sampleSpaces()
            val (today, snapshot) = sampleSnapshot()

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            callbacks = callbacks { tmplUuid, dateIso -> placed += tmplUuid to dateIso },
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val sportBounds = assertNotNull(scene.boundsOf(textEquals("Sport")), "Sport bounds")
                scene.clickAt(sportBounds.center.x, sportBounds.center.y)
                scene.renderFrame()
                val cancelBounds = scene.boundsOf(textEquals("Cancel"))
                val wedCardBounds = assertNotNull(scene.boundsOf(textEquals("9")), "Wednesday 9 card bounds")
                scene.clickAt(wedCardBounds.center.x, wedCardBounds.center.y)
                scene.renderFrame()
                assertEquals(
                    listOf("t-sport" to "2026-12-09"),
                    placed,
                    "sportBounds=$sportBounds cancelBannerAfterClick=$cancelBounds wedCardBounds=$wedCardBounds",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dragNoteMagnetFromDockToDayCardOpensDayNoteAttach() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val placed = mutableListOf<Pair<String, String>>()
            val attachedDays = mutableListOf<String>()
            val spaces = sampleSpaces()
            val (today, snapshot) = sampleSnapshot()

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            boardHeightDp = 220f,
                            callbacks = callbacks(
                                onPlace = { tmplUuid, dateIso -> placed += tmplUuid to dateIso },
                                onAttachDayNote = { dateIso -> attachedDays += dateIso },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val noteMagnetBounds = assertNotNull(scene.boundsOf(textEquals("Note")), "Note magnet bounds")
                val thuCardBounds = assertNotNull(scene.boundsOf(textEquals("10")), "Thursday 10 card bounds")
                scene.drag(noteMagnetBounds.center, thuCardBounds.center, steps = 16)
                scene.renderFrame()
                assertEquals(listOf("2026-12-10"), attachedDays)
                assertEquals(emptyList(), placed)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dragBoardTaskBetweenColumnsAndToDayCard() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val moved = mutableListOf<Pair<String, AgendaBoardStatus>>()
            val scheduled = mutableListOf<Pair<String, String?>>()
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val boardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-1",
                    spaceId = 1L,
                    title = "Draft invoice",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val snapshot = baseSnapshot.copy(boardTodoTasks = listOf(boardTask))

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            boardHeightDp = 220f,
                            callbacks = callbacks(
                                onMoveBoardTaskStatus = { uuid, status -> moved += uuid to status },
                                onSetTaskDueDate = { uuid, dueIso -> scheduled += uuid to dueIso },
                                onPlace = { _, _ -> },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val taskBounds = assertNotNull(scene.boundsOf(textEquals("Draft invoice")), "Board task bounds")
                val waitingBounds = assertNotNull(scene.boundsOf(textEquals("Waiting")), "Waiting column bounds")
                scene.drag(taskBounds.center, Offset(waitingBounds.center.x, waitingBounds.center.y + 40f), steps = 16)
                scene.renderFrame()
                assertEquals(listOf("bt-1" to AgendaBoardStatus.WAITING), moved)

                val thuCardBounds = assertNotNull(scene.boundsOf(textEquals("10")), "Thursday 10 card bounds")
                scene.drag(taskBounds.center, thuCardBounds.center, steps = 16)
                scene.renderFrame()
                assertEquals(listOf<Pair<String, String?>>("bt-1" to "2026-12-10"), scheduled)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun draggingBoardResizeHandleUpdatesAndPersistsHeightAcrossRestart() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val deviceSettings = InMemoryDeviceSettings()
            val prefs = AgendaPreferences(deviceSettings)
            val (today, snapshot) = sampleSnapshot()

            TestScene(width = 1000, height = 700, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    val savedHeight by prefs.boardHeightDpFlow.collectAsState()
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Spacer(Modifier.weight(1f))
                        AgendaBoardPanel(
                            snapshot = snapshot,
                            today = today,
                            stripOpen = true,
                            boardHeightDp = savedHeight,
                            onBoardHeightChange = prefs::setBoardHeightDp,
                            hoveredDropStatus = null,
                            onColumnCoordinatesKnown = { _, _ -> },
                            onTaskDragStart = { _, _, _ -> },
                            onTaskDragMove = { _, _ -> },
                            onTaskDragEnd = {},
                            onTaskDragCancel = {},
                            callbacks = callbacks { _, _ -> },
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                val handleBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_resize_handle" },
                    "Resize handle bounds",
                )
                val start = handleBounds.center
                // Drag upward by 80px to grow the board from 148dp to ~228dp
                scene.drag(start, Offset(start.x, start.y - 80f), steps = 16)
                scene.renderFrame()

                val persisted = prefs.boardHeightDpFlow.value
                assertTrue(
                    persisted in 210f..245f,
                    "Expected board height to grow to ~228dp after dragging up 80px, got $persisted",
                )
                // Recreate AgendaPreferences on the same DeviceSettings (simulating app restart)
                val reloaded = AgendaPreferences(deviceSettings)
                assertEquals(persisted, reloaded.boardHeightDpFlow.value)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun clickingSubtaskPercentPillExpandsChecklistAndTogglesSubtask() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val toggled = mutableListOf<Pair<String, String>>()
            val (today, baseSnapshot) = sampleSnapshot()
            val subtasksJson = AgendaSubtaskCodec.encode(
                listOf(
                    AgendaSubtask("s1", "Photos d'identité", done = true),
                    AgendaSubtask("s2", "Timbre fiscal", done = false),
                )
            )
            val snapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "st-1",
                            spaceId = 1L,
                            title = "Carte d'identité",
                            boardStatus = AgendaBoardStatus.TODO.wire,
                            subtasksJson = subtasksJson,
                        ),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    )
                )
            )
            TestScene(width = 1000, height = 500, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        AgendaBoardPanel(
                            snapshot = snapshot,
                            today = today,
                            stripOpen = true,
                            boardHeightDp = 220f,
                            onBoardHeightChange = {},
                            hoveredDropStatus = null,
                            onColumnCoordinatesKnown = { _, _ -> },
                            onTaskDragStart = { _, _, _ -> },
                            onTaskDragMove = { _, _ -> },
                            onTaskDragEnd = {},
                            onTaskDragCancel = {},
                            callbacks = callbacks(
                                onToggleBoardSubtask = { taskUuid, subId -> toggled += taskUuid to subId },
                                onPlace = { _, _ -> },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                // Full checklist stays collapsed at rest (done subtask hidden), while next undone subtask preview is shown
                assertEquals(null, scene.boundsOf(textEquals("Photos d'identité")))
                assertEquals(null, scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" })
                assertNotNull(
                    scene.boundsOf(textEquals("Timbre fiscal")),
                    "Next undone subtask title should be visible while collapsed",
                )
                val quickCheckBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_next_subtask_check_s2" },
                    "Quick checkbox on next undone subtask preview",
                )
                scene.clickAt(quickCheckBounds.center.x, quickCheckBounds.center.y)
                scene.renderFrame()
                assertEquals(listOf("st-1" to "s2"), toggled)
                toggled.clear()

                // Clicking the percentage pill expands the full checklist
                val pillBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_st-1" },
                    "Subtask percentage pill bounds",
                )
                scene.clickAt(pillBounds.center.x, pillBounds.center.y)
                scene.renderFrame()
                assertEquals(null, scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_next_subtask_check_s2" })

                val rowBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" },
                    "Subtask row s2 bounds after click",
                )
                scene.clickAt(rowBounds.center.x, rowBounds.center.y)
                scene.renderFrame()
                assertEquals(listOf("st-1" to "s2"), toggled)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun clickingTaskCardWithoutSubtasksDeploysDetailsAndInlineSubstepTrigger() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val (today, baseSnapshot) = sampleSnapshot()
            val snapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "plain-1",
                            spaceId = 1L,
                            title = "Call dentist",
                            boardStatus = AgendaBoardStatus.TODO.wire,
                        ),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    )
                )
            )
            TestScene(width = 1000, height = 500, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        AgendaBoardPanel(
                            snapshot = snapshot,
                            today = today,
                            stripOpen = true,
                            boardHeightDp = 220f,
                            onBoardHeightChange = {},
                            hoveredDropStatus = null,
                            onColumnCoordinatesKnown = { _, _ -> },
                            onTaskDragStart = { _, _, _ -> },
                            onTaskDragMove = { _, _ -> },
                            onTaskDragEnd = {},
                            onTaskDragCancel = {},
                            callbacks = callbacks { _, _ -> },
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                assertEquals(null, scene.boundsOf(textEquals("+ Deadline")))
                val titleBounds = assertNotNull(scene.boundsOf(textEquals("Call dentist")), "Task title bounds")
                scene.clickAt(titleBounds.center.x, titleBounds.center.y)
                scene.renderFrame()
                assertNotNull(scene.boundsOf(textEquals("+ Deadline")), "Deadline row should deploy on click")
                assertNotNull(scene.boundsOf(textEquals("+ Add a substep…")), "Inline substep add trigger should deploy on click")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun renderAgendaBoardPanelLightAndDark() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val (today, baseSnapshot) = sampleSnapshot()
            val snapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "p-1",
                            spaceId = 1L,
                            title = "Carte d'identité",
                            priority = true,
                            boardStatus = AgendaBoardStatus.TODO.wire,
                            dueDateIso = today.toIso(),
                            subtasksJson = AgendaSubtaskCodec.encode(
                                listOf(
                                    AgendaSubtask("s1", "Photos d'identité", done = true),
                                    AgendaSubtask("s2", "Timbre fiscal", done = true),
                                    AgendaSubtask("s3", "Rendez-vous mairie", done = false),
                                )
                            ),
                        ),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    ),
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "p-2",
                            spaceId = 1L,
                            title = "Relire le contrat",
                            boardStatus = AgendaBoardStatus.TODO.wire,
                            subtasksJson = AgendaSubtaskCodec.encode(
                                listOf(
                                    AgendaSubtask("c1", "Vérifier les annexes", done = true),
                                    AgendaSubtask("c2", "Signer et renvoyer", done = false),
                                )
                            ),
                        ),
                        linkedNoteId = 1L,
                        linkedNoteTitle = "Contrat",
                    ),
                ),
                boardWaitingTasks = listOf(
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "p-3",
                            spaceId = 1L,
                            title = "Réponse assurance",
                            boardStatus = AgendaBoardStatus.WAITING.wire,
                            dueDateIso = today.plusDays(2).toIso(),
                        ),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    ),
                ),
                boardDoneTasks = listOf(
                    AgendaTaskView(
                        task = AgendaTaskEntity(
                            uuid = "p-4",
                            spaceId = 1L,
                            title = "Envoyer la facture",
                            done = true,
                            boardStatus = AgendaBoardStatus.DONE.wire,
                            subtasksJson = AgendaSubtaskCodec.encode(
                                listOf(
                                    AgendaSubtask("f1", "Exporter PDF", done = true),
                                    AgendaSubtask("f2", "Envoyer par mail", done = true),
                                )
                            ),
                        ),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    ),
                ),
            )
            val outPath = System.getenv("NOTEELUS_CAPTURE_AGENDA_BOARD")
            TestScene(width = 2000, height = 1180, density = 2f) {
                Column(modifier = Modifier.fillMaxSize()) {
                    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
                        NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(Notee.colors.windowBg)
                                    .padding(16.dp),
                            ) {
                                AgendaBoardPanel(
                                    snapshot = snapshot,
                                    today = today,
                                    stripOpen = true,
                                    boardHeightDp = 210f,
                                    onBoardHeightChange = {},
                                    hoveredDropStatus = null,
                                    onColumnCoordinatesKnown = { _, _ -> },
                                    onTaskDragStart = { _, _, _ -> },
                                    onTaskDragMove = { _, _ -> },
                                    onTaskDragEnd = {},
                                    onTaskDragCancel = {},
                                    callbacks = callbacks { _, _ -> },
                                    expandedSubtaskUuids = setOf("p-1"),
                                )
                            }
                        }
                    }
                }
            }.use { scene ->
                val bytes = scene.png()
                assertTrue(bytes.isNotEmpty())
                if (!outPath.isNullOrBlank()) {
                    File(outPath).apply { parentFile?.mkdirs() }.writeBytes(bytes)
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dayColumnTaskWithSubstepsKeepsTitleUnbrokenAndPlacesProgressBelow() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val toggled = mutableListOf<Pair<String, String>>()
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val tueIso = "2026-12-08"
            val wedIso = "2026-12-09"
            val thuIso = "2026-12-10"
            val cardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "day-st-1",
                    spaceId = 1L,
                    dateIso = tueIso,
                    dueDateIso = tueIso,
                    title = "Carte d'identitée",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("ds1", "Photos d'identité", done = false),
                            AgendaSubtask("ds2", "Justificatif de domicile", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val progressTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "day-st-2",
                    spaceId = 1L,
                    dateIso = wedIso,
                    dueDateIso = wedIso,
                    title = "Renouveler passeport à la mairie",
                    priority = true,
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("ds3", "Pré-demande ANTS", done = true),
                            AgendaSubtask("ds4", "RDV mairie", done = false),
                        )
                    ),
                ),
                linkedNoteId = 1L,
                linkedNoteTitle = "Papiers",
            )
            val simpleTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "day-simple-1",
                    spaceId = 1L,
                    dateIso = thuIso,
                    title = "Appeler maman",
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val snapshot = baseSnapshot.copy(
                dayTasksByDay = mapOf(
                    tueIso to listOf(cardTask),
                    wedIso to listOf(progressTask),
                    thuIso to listOf(simpleTask),
                ),
            )

            // Standard desktop Agenda width (1280dp @2x -> ~172dp per day column)
            val outPath = System.getenv("NOTEELUS_CAPTURE_AGENDA_DAY_TASK")
            TestScene(width = 2560, height = 1240, density = 2f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        callbacks = callbacks(
                            onToggleBoardSubtask = { taskUuid, subId -> toggled += taskUuid to subId },
                            onPlace = { _, _ -> },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val titleBounds = assertNotNull(
                    scene.allBoundsOf(textEquals("Carte d'identitée")).firstOrNull(),
                    "Unmerged title bounds",
                )
                val pillBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtasks_pill_day-st-1" },
                    "Day subtask pill bounds",
                )
                // At 1280dp desktop width, title fits on a single line (32px @2x) with plenty of horizontal room
                assertTrue(
                    titleBounds.height <= 40f,
                    "Expected single-line title height <= 40px (@2x), got ${titleBounds.height} (bounds=$titleBounds, pill=$pillBounds)",
                )
                assertTrue(
                    titleBounds.width >= 200f,
                    "Expected title width >= 200px (@2x) instead of cramped beside pill, got ${titleBounds.width} (bounds=$titleBounds)",
                )
                // Subtask progress bar + pill sits cleanly below the title, not cramped beside it
                assertTrue(
                    pillBounds.top >= titleBounds.bottom,
                    "Expected subtask pill below title: title=$titleBounds pill=$pillBounds",
                )

                // Clicking the subtask progress row expands substeps and allows toggling
                scene.clickAt(pillBounds.center.x, pillBounds.center.y)
                scene.renderFrame()
                val subRowBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtask_row_ds2" },
                    "Expanded day substep row bounds",
                )
                scene.clickAt(subRowBounds.center.x, subRowBounds.center.y)
                scene.renderFrame()
                assertEquals(listOf("day-st-1" to "ds2"), toggled)

                if (!outPath.isNullOrBlank()) {
                    File(outPath).apply { parentFile?.mkdirs() }.writeBytes(scene.png())
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun expandedBoardTaskStaysOpenDuringSubtaskEditAndColumnReorder() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val addedSubtasks = mutableListOf<Pair<String, String>>()
            val firstTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-other",
                    spaceId = 1L,
                    title = "Autre tâche",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    updatedAt = 200L,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val targetTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-id",
                    spaceId = 1L,
                    title = "Carte d'identitée",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    updatedAt = 100L,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            TestScene(width = 1280, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    var todoTasks by remember { mutableStateOf(listOf(firstTask, targetTask)) }
                    val snapshot = baseSnapshot.copy(boardTodoTasks = todoTasks)
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        callbacks = callbacks(
                            onAddBoardSubtask = { uuid, title ->
                                addedSubtasks += uuid to title
                                // Simulate Room re-sorting the updated task to the top of the column (-updatedAt)
                                val updatedTarget = todoTasks.first { it.task.uuid == uuid }.let { cur ->
                                    val nextSubs = cur.subtasks + AgendaSubtask("sub-${addedSubtasks.size}", title, done = false)
                                    cur.copy(
                                        task = cur.task.copy(
                                            subtasksJson = AgendaSubtaskCodec.encode(nextSubs),
                                            updatedAt = 300L + addedSubtasks.size,
                                        )
                                    )
                                }
                                val others = todoTasks.filterNot { it.task.uuid == uuid }
                                todoTasks = listOf(updatedTarget) + others
                            },
                            onPlace = { _, _ -> },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val cardTitle = assertNotNull(scene.allBoundsOf(textEquals("Carte d'identitée")).firstOrNull())
                scene.clickAt(cardTitle.center.x, cardTitle.center.y)
                scene.renderFrame()

                val addTrigger = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-id" },
                    "Inline subtask trigger should appear when expanded",
                )
                scene.clickAt(addTrigger.center.x, addTrigger.center.y)
                scene.renderFrame()

                val inputBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_input_bt-id" },
                    "Inline subtask input should appear",
                )
                // Clicking inside the input box or expanded details area must NOT collapse the card
                scene.clickAt(inputBounds.left + 4f, inputBounds.center.y)
                scene.renderFrame()
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_input_bt-id" },
                    "Clicking inside input area must keep task expanded and input open",
                )

                // Type a subtask and press Enter -> Room reorders card to index 0; card & input must stay open!
                scene.typeText("Photos")
                scene.pressKey(Key.Enter)
                scene.renderFrame()

                assertEquals(listOf("bt-id" to "Photos"), addedSubtasks)
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_sub-1" },
                    "New subtask row must remain visible after reorder",
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_input_bt-id" },
                    "Inline input must remain open after adding a subtask",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun expandedBoardTaskCanBeDraggedToWaitingColumnAndCalendarDayEvenWithInputOpen() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val moved = mutableListOf<Pair<String, AgendaBoardStatus>>()
            val scheduled = mutableListOf<Pair<String, String?>>()
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val openTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-open",
                    spaceId = 1L,
                    title = "Carte d'identitée",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("s1", "Photos d'identité", done = false),
                            AgendaSubtask("s2", "Timbre fiscal", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val snapshot = baseSnapshot.copy(boardTodoTasks = listOf(openTask))

            TestScene(width = 1600, height = 900, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            boardHeightDp = 220f,
                            callbacks = callbacks(
                                onMoveBoardTaskStatus = { uuid, status -> moved += uuid to status },
                                onSetTaskDueDate = { uuid, dueIso -> scheduled += uuid to dueIso },
                                onPlace = { _, _ -> },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                // Open the board task card
                val titleClosed = assertNotNull(scene.allBoundsOf(textEquals("Carte d'identitée")).firstOrNull())
                scene.clickAt(titleClosed.center.x, titleClosed.center.y)
                scene.renderFrame()
                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-open" })

                // 1) Drag open card from its progress bar area into Waiting column
                val pillBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-open" },
                )
                val waitingBounds = assertNotNull(scene.boundsOf(textEquals("Waiting")))
                scene.drag(pillBounds.center, Offset(waitingBounds.center.x, waitingBounds.center.y + 40f), steps = 16)
                scene.renderFrame()
                assertEquals(listOf("bt-open" to AgendaBoardStatus.WAITING), moved)

                // 2) Open inline subtask input and STILL drag the open card by its title onto Thursday 10!
                val addTrigger = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-open" },
                )
                scene.clickAt(addTrigger.center.x, addTrigger.center.y)
                scene.renderFrame()
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_input_bt-open" },
                )

                val titleOpen = assertNotNull(scene.allBoundsOf(textEquals("Carte d'identitée")).firstOrNull())
                val thuCardBounds = assertNotNull(scene.boundsOf(textEquals("10")))
                scene.drag(titleOpen.center, thuCardBounds.center, steps = 16)
                scene.renderFrame()
                assertEquals(listOf<Pair<String, String?>>("bt-open" to "2026-12-10"), scheduled)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun boardSubtasksCanBeRenamedAndDeletedInlineWhileKeepingCardOpen() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val renamed = mutableListOf<Triple<String, String, String>>()
            val deleted = mutableListOf<Pair<String, String>>()
            val firstTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-top",
                    spaceId = 1L,
                    title = "Autre tâche",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    updatedAt = 200L,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val targetTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-edit",
                    spaceId = 1L,
                    title = "Carte d'identitée",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("s1", "sdg", done = false),
                            AgendaSubtask("s2", "this is a long test", done = false),
                        )
                    ),
                    updatedAt = 100L,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            TestScene(width = 1280, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    var todoTasks by remember { mutableStateOf(listOf(firstTask, targetTask)) }
                    val snapshot = baseSnapshot.copy(boardTodoTasks = todoTasks)
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        boardHeightDp = 220f,
                        callbacks = callbacks(
                            onRenameBoardSubtask = { uuid, subId, newTitle ->
                                renamed += Triple(uuid, subId, newTitle)
                                val updatedTarget = todoTasks.first { it.task.uuid == uuid }.let { cur ->
                                    val nextSubs = cur.subtasks.map { if (it.id == subId) it.copy(title = newTitle) else it }
                                    cur.copy(
                                        task = cur.task.copy(
                                            subtasksJson = AgendaSubtaskCodec.encode(nextSubs),
                                            updatedAt = 300L + renamed.size,
                                        )
                                    )
                                }
                                todoTasks = listOf(updatedTarget) + todoTasks.filterNot { it.task.uuid == uuid }
                            },
                            onDeleteBoardSubtask = { uuid, subId ->
                                deleted += uuid to subId
                                val updatedTarget = todoTasks.first { it.task.uuid == uuid }.let { cur ->
                                    val nextSubs = cur.subtasks.filterNot { it.id == subId }
                                    cur.copy(
                                        task = cur.task.copy(
                                            subtasksJson = AgendaSubtaskCodec.encode(nextSubs),
                                            updatedAt = 400L + deleted.size,
                                        )
                                    )
                                }
                                todoTasks = listOf(updatedTarget) + todoTasks.filterNot { it.task.uuid == uuid }
                            },
                            onPlace = { _, _ -> },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                // Open the card
                val pill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-edit" },
                )
                scene.clickAt(pill.center.x, pill.center.y)
                scene.renderFrame()

                // Hover s1 -> edit & delete buttons appear
                val s1Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                )
                scene.hoverAt(s1Row.center.x, s1Row.center.y)
                scene.renderFrame()

                val editBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_edit_s1" },
                    "Edit button should appear on hover",
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_delete_s1" },
                    "Delete button should appear on hover",
                )
                System.getenv("NOTEELUS_SUBTASK_EDIT_PREVIEW")?.takeIf { it.isNotBlank() }?.let { dir ->
                    File(dir, "subtask-hover.png").apply { parentFile?.mkdirs() }.writeBytes(scene.png())
                }

                // Click edit -> inline text field opens, replace text and press Enter -> renamed & card stays open
                scene.clickAt(editBtn.center.x, editBtn.center.y)
                scene.renderFrame()
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_edit_input_s1" },
                    "Inline edit input should appear for s1",
                )
                System.getenv("NOTEELUS_SUBTASK_EDIT_PREVIEW")?.takeIf { it.isNotBlank() }?.let { dir ->
                    File(dir, "subtask-editing.png").apply { parentFile?.mkdirs() }.writeBytes(scene.png())
                }
                scene.selectInFocusedField(0, 3)
                scene.renderFrame()
                scene.typeText("Photos d'identité")
                scene.pressKey(Key.Enter)
                scene.renderFrame()

                assertEquals(listOf(Triple("bt-edit", "s1", "Photos d'identité")), renamed)
                assertNotNull(scene.boundsOf(textEquals("Photos d'identité")), "Renamed subtask should stay visible")
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-edit" },
                    "Card must stay expanded after rename & column reorder",
                )

                // Hover s2 -> edit -> type -> Escape cancels without renaming
                val s2Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" },
                )
                scene.hoverAt(s2Row.center.x, s2Row.center.y)
                scene.renderFrame()
                val editS2 = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_edit_s2" },
                )
                scene.clickAt(editS2.center.x, editS2.center.y)
                scene.renderFrame()
                scene.typeText(" cancelled")
                scene.pressKey(Key.Escape)
                scene.renderFrame()
                assertEquals(1, renamed.size, "Escape must cancel without renaming")
                assertNotNull(scene.boundsOf(textEquals("this is a long test")))

                // Hover s2 -> click delete -> s2 removed and card stays open
                val s2RowAfter = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" },
                )
                scene.hoverAt(s2RowAfter.center.x, s2RowAfter.center.y)
                scene.renderFrame()
                val deleteS2 = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_delete_s2" },
                )
                scene.clickAt(deleteS2.center.x, deleteS2.center.y)
                scene.renderFrame()

                assertEquals(listOf("bt-edit" to "s2"), deleted)
                assertEquals(null, scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" })
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                    "Card must stay open with remaining subtask after deletion",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dayColumnSubtasksCanBeRenamedAndDeletedInline() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val renamed = mutableListOf<Triple<String, String, String>>()
            val deleted = mutableListOf<Pair<String, String>>()
            val dayTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "day-edit-1",
                    spaceId = 1L,
                    dateIso = today.toIso(),
                    title = "Carte d'identitée",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = today.toIso(),
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("ds1", "sdg", done = false),
                            AgendaSubtask("ds2", "Timbre", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            TestScene(width = 1280, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    var currentTask by remember { mutableStateOf(dayTask) }
                    val snapshot = baseSnapshot.copy(dayTasksByDay = mapOf(today.toIso() to listOf(currentTask)))
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        callbacks = callbacks(
                            onRenameBoardSubtask = { uuid, subId, newTitle ->
                                renamed += Triple(uuid, subId, newTitle)
                                val nextSubs = currentTask.subtasks.map { if (it.id == subId) it.copy(title = newTitle) else it }
                                currentTask = currentTask.copy(
                                    task = currentTask.task.copy(subtasksJson = AgendaSubtaskCodec.encode(nextSubs))
                                )
                            },
                            onDeleteBoardSubtask = { uuid, subId ->
                                deleted += uuid to subId
                                val nextSubs = currentTask.subtasks.filterNot { it.id == subId }
                                currentTask = currentTask.copy(
                                    task = currentTask.task.copy(subtasksJson = AgendaSubtaskCodec.encode(nextSubs))
                                )
                            },
                            onPlace = { _, _ -> },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val pill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtasks_pill_day-edit-1" },
                )
                scene.clickAt(pill.center.x, pill.center.y)
                scene.renderFrame()

                val row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtask_row_ds1" },
                )
                scene.hoverAt(row.center.x, row.center.y)
                scene.renderFrame()

                val editBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtask_edit_ds1" },
                )
                scene.clickAt(editBtn.center.x, editBtn.center.y)
                scene.renderFrame()
                scene.selectInFocusedField(0, 3)
                scene.renderFrame()
                scene.typeText("Photos")
                scene.pressKey(Key.Enter)
                scene.renderFrame()

                assertEquals(listOf(Triple("day-edit-1", "ds1", "Photos")), renamed)
                assertNotNull(scene.boundsOf(textEquals("Photos")))

                val ds2Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtask_row_ds2" },
                )
                scene.hoverAt(ds2Row.center.x, ds2Row.center.y)
                scene.renderFrame()
                val deleteBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_subtask_delete_ds2" },
                )
                scene.clickAt(deleteBtn.center.x, deleteBtn.center.y)
                scene.renderFrame()
                assertEquals(listOf("day-edit-1" to "ds2"), deleted)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun boardTaskDialogAllowsEditingExistingSubtaskTitle() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            val today = AgendaDate(2026, 12, 10)
            var savedSubtasks: List<AgendaSubtask>? = null

            TestScene(width = 800, height = 700, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaBoardTaskDialog(
                        isEdit = true,
                        today = today,
                        weekDays = today.weekStartMonday().weekDays(),
                        initialTitle = "Carte d'identitée",
                        initialSubtasks = listOf(
                            AgendaSubtask("d1", "sdg", done = false),
                            AgendaSubtask("d2", "Timbre fiscal", done = true),
                        ),
                        onDismiss = {},
                        onSave = { _, _, _, _, subs, _ -> savedSubtasks = subs },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val inputBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_dialog_subtask_input_d1" },
                    "Editable subtask text field should exist in dialog",
                )
                scene.clickAt(inputBounds.center.x, inputBounds.center.y)
                scene.renderFrame()
                scene.selectInFocusedField(0, 3)
                scene.renderFrame()
                scene.typeText("Photos d'identité")
                scene.renderFrame()

                val saveBtn = assertNotNull(scene.boundsOf(textEquals("Save")), "Save button")
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()

                assertEquals(
                    listOf("Photos d'identité", "Timbre fiscal"),
                    savedSubtasks?.map { it.title },
                )
                assertEquals(listOf(false, true), savedSubtasks?.map { it.done })
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dragSubtaskReordersWithinCardAndDropsOntoCalendarDayIndependently() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val reorderedCalls = mutableListOf<Pair<String, List<String>>>()
            val scheduledSubtasks = mutableListOf<Triple<String, String, String?>>()
            val movedCards = mutableListOf<Pair<String, AgendaBoardStatus>>()
            val toggledSubtasks = mutableListOf<Pair<String, String>>()

            val initialTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-sub-dnd",
                    spaceId = 1L,
                    title = "Carte d'identité",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("s1", "Pré-inscription", done = false),
                            AgendaSubtask("s2", "RDV mairie", done = false),
                            AgendaSubtask("s3", "Photos d'identité", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            TestScene(width = 1600, height = 960, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    var currentTask by remember { mutableStateOf(initialTask) }
                    val snapshot = baseSnapshot.copy(boardTodoTasks = listOf(currentTask))
                    Box(Modifier.fillMaxSize().padding(start = 240.dp, top = 48.dp)) {
                        AgendaDesktopContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            viewMode = AgendaDesktopViewMode.Columns,
                            stripOpen = true,
                            spaces = spaces,
                            activeSpace = spaces.first(),
                            defaultAccent = AccentColor.Coral,
                            syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                            isCalendarConnected = false,
                            boardHeightDp = 260f,
                            callbacks = callbacks(
                                onMoveBoardTaskStatus = { uuid, status -> movedCards += uuid to status },
                                onToggleBoardSubtask = { uuid, subId -> toggledSubtasks += uuid to subId },
                                onReorderBoardSubtasks = { uuid, orderedIds ->
                                    reorderedCalls += uuid to orderedIds
                                    val reordered = AgendaSubtaskCodec.reorderByIds(currentTask.subtasks, orderedIds)
                                    currentTask = currentTask.copy(
                                        task = currentTask.task.copy(subtasksJson = AgendaSubtaskCodec.encode(reordered))
                                    )
                                },
                                onSetSubtaskDueDate = { uuid, subId, dateIso ->
                                    scheduledSubtasks += Triple(uuid, subId, dateIso)
                                },
                                onPlace = { _, _ -> },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                // Expand task card
                val pill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-sub-dnd" },
                )
                scene.clickAt(pill.center.x, pill.center.y)
                scene.renderFrame()

                // 1) Drag s1 below s3 -> reorders s1 to the bottom
                val s1Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                )
                val s3Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s3" },
                )
                scene.drag(s1Row.center, Offset(s3Row.center.x, s3Row.bottom + 4f), steps = 14)
                scene.renderFrame()

                assertEquals(
                    listOf("bt-sub-dnd" to listOf("s2", "s3", "s1")),
                    reorderedCalls,
                )
                assertTrue(movedCards.isEmpty(), "Dragging a subtask row must not drag the parent card")

                // 2) Clicking s2 without dragging still toggles it
                val s2Row = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s2" },
                )
                scene.clickAt(s2Row.center.x, s2Row.center.y)
                scene.renderFrame()
                assertEquals(listOf("bt-sub-dnd" to "s2"), toggledSubtasks)

                // 3) Drag s2 onto Thursday 10 day column -> schedules s2 individually
                val thuCardBounds = assertNotNull(scene.boundsOf(textEquals("10")))
                scene.drag(s2Row.center, thuCardBounds.center, steps = 16)
                scene.renderFrame()
                assertEquals(listOf<Triple<String, String, String?>>(Triple("bt-sub-dnd", "s2", "2026-12-10")), scheduledSubtasks)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun parentTaskAggregatesSubtaskNotesAndDatesAndOutsideClickCollapsesCard() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val openedNotes = mutableListOf<Long>()

            val sub1 = AgendaSubtask("s1", "Pré-inscription", done = true, dueDateIso = "2026-12-09", linkedNoteUuid = "n-sub1")
            val sub2 = AgendaSubtask("s2", "RDV mairie", done = false, dueDateIso = "2026-12-10", linkedNoteUuid = "n-sub2")
            val sub3 = AgendaSubtask("s3", "Photos d'identité", done = false)

            val task1 = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-agg-1",
                    spaceId = 1L,
                    title = "Carte d'identité",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    linkedNoteUuid = "n-parent",
                    subtasksJson = AgendaSubtaskCodec.encode(listOf(sub1, sub2, sub3)),
                ),
                linkedNoteId = 101L,
                linkedNoteTitle = "Dossier global",
                resolvedSubtaskNotesByUuid = mapOf(
                    "n-sub1" to AgendaResolvedNoteInfo(102L, "ANTS"),
                    "n-sub2" to AgendaResolvedNoteInfo(103L, "Mairie"),
                ),
            )
            val task2 = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-other-2",
                    spaceId = 1L,
                    title = "Facture EDF",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            val scheduledOnThu = AgendaScheduledSubtaskView(
                parentTaskUuid = "bt-agg-1",
                parentTaskTitle = "Carte d'identité",
                parentTaskPriority = false,
                parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                subtaskView = AgendaSubtaskView(sub2, 103L, "Mairie"),
            )

            val snapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(task1, task2),
                daySubtasksByDay = mapOf("2026-12-10" to listOf(scheduledOnThu)),
            )

            TestScene(width = 1600, height = 960, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        boardHeightDp = 320f,
                        callbacks = callbacks(
                            onOpenNote = { openedNotes += it },
                            onPlace = { _, _ -> },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()

                // Scheduled subtask appears on Thursday 10 with parent breadcrumb
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_scheduled_subtask_s2" },
                    "Scheduled subtask should be rendered in Thursday column",
                )
                assertNotNull(scene.boundsOf(textEquals("↳ Carte d'identité")))

                // Collapsed parent card shows aggregated note count badge ("3")
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_notes_badge_bt-agg-1" },
                )
                assertNotNull(scene.boundsOf(textEquals("3")))

                // Expand task1 -> shows aggregated notes chips + aggregated schedule summary
                val pill1 = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-agg-1" },
                )
                scene.clickAt(pill1.center.x, pill1.center.y)
                scene.renderFrame()

                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_notes_bt-agg-1" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_schedule_bt-agg-1" },
                )
                val aggregatedSubNoteChip = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_note_n-sub2" },
                )
                scene.clickAt(aggregatedSubNoteChip.center.x, aggregatedSubNoteChip.center.y)
                scene.renderFrame()
                assertEquals(listOf(103L), openedNotes)
                // Clicking inside the expanded card keeps it open!
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-agg-1" },
                )

                // Clicking another task card opens task2 and collapses task1!
                val task2Title = assertNotNull(scene.boundsOf(textEquals("Facture EDF")))
                scene.clickAt(task2Title.center.x, task2Title.center.y)
                scene.renderFrame()
                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-agg-1" },
                    "Clicking another task must collapse task1",
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-other-2" },
                    "Clicking task2 must expand task2",
                )

                // Clicking outside all task cards (e.g. on Monday day card) collapses task2!
                val monCard = assertNotNull(scene.boundsOf(textEquals("7")))
                scene.clickAt(monCard.center.x, monCard.center.y)
                scene.renderFrame()
                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_add_bt-other-2" },
                    "Clicking outside must collapse the expanded task card",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun hoveringSubtasksAndDayTasksProducesZeroLayoutShift() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()

            val sub1 = AgendaSubtask("s1", "Pré-inscription", done = false)
            val sub2 = AgendaSubtask("s2", "RDV mairie", done = false, dueDateIso = "2026-12-10", linkedNoteUuid = "n-s2")
            val sub3 = AgendaSubtask("s3", "Photos d'identité", done = false)

            val boardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-hover",
                    spaceId = 1L,
                    title = "Carte d'identité",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(listOf(sub1, sub2, sub3)),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
                resolvedSubtaskNotesByUuid = mapOf("n-s2" to AgendaResolvedNoteInfo(201L, "Mairie")),
            )
            val dayTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "dt-hover",
                    spaceId = 1L,
                    dateIso = today.toIso(),
                    title = "Appeler la mairie",
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val scheduledSub = AgendaScheduledSubtaskView(
                parentTaskUuid = "bt-hover",
                parentTaskTitle = "Carte d'identité",
                parentTaskPriority = false,
                parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                subtaskView = AgendaSubtaskView(sub2, 201L, "Mairie"),
            )

            val snapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(boardTask),
                dayTasksByDay = mapOf(today.toIso() to listOf(dayTask)),
                daySubtasksByDay = mapOf(today.toIso() to listOf(scheduledSub)),
            )

            TestScene(width = 1600, height = 960, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        boardHeightDp = 260f,
                        callbacks = callbacks { _, _ -> },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val pill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-hover" },
                )
                scene.clickAt(pill.center.x, pill.center.y)
                scene.renderFrame()

                val tags = listOf(
                    "agenda_board_subtask_row_s1",
                    "agenda_board_subtask_row_s2",
                    "agenda_board_subtask_row_s3",
                    "agenda_board_subtask_add_bt-hover",
                    "agenda_day_scheduled_subtask_s2",
                )

                fun snapshotBounds(): Map<String, androidx.compose.ui.geometry.Rect> =
                    tags.associateWith { tag ->
                        assertNotNull(
                            scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == tag },
                            "Missing bounds for $tag",
                        )
                    }

                val baseline = snapshotBounds()
                val dateChipBaseline = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_date_chip_s2" },
                )
                val noteChipBaseline = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_note_chip_s2" },
                )
                val dayTaskBaseline = assertNotNull(scene.boundsOf(textEquals("Appeler la mairie")))

                for (hoverTag in listOf(
                    "agenda_board_subtask_row_s1",
                    "agenda_board_subtask_row_s2",
                    "agenda_board_subtask_row_s3",
                    "agenda_day_scheduled_subtask_s2",
                )) {
                    val target = baseline.getValue(hoverTag)
                    scene.hoverAt(target.center.x, target.center.y)
                    scene.renderFrame()

                    val after = snapshotBounds()
                    for (tag in tags) {
                        assertEquals(
                            baseline.getValue(tag).top,
                            after.getValue(tag).top,
                            "Top shifted for $tag while hovering $hoverTag",
                        )
                        assertEquals(
                            baseline.getValue(tag).bottom,
                            after.getValue(tag).bottom,
                            "Bottom shifted for $tag while hovering $hoverTag",
                        )
                    }
                    val dateChipAfter = assertNotNull(
                        scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_date_chip_s2" },
                    )
                    val noteChipAfter = assertNotNull(
                        scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_note_chip_s2" },
                    )
                    assertEquals(dateChipBaseline, dateChipAfter, "Date chip bounds shifted while hovering $hoverTag")
                    assertEquals(noteChipBaseline, noteChipAfter, "Note chip bounds shifted while hovering $hoverTag")

                    val dayTaskAfter = assertNotNull(scene.boundsOf(textEquals("Appeler la mairie")))
                    assertEquals(dayTaskBaseline, dayTaskAfter, "Day task shifted while hovering $hoverTag")
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun subtaskAttachmentChipOpensUnlinksReportsHostNotesAndPickerSelectsAttachment() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val attPdf = "11111111-1111-4111-8111-111111111111.pdf"
            val attPng = "22222222-2222-4222-8222-222222222222.png"

            val hostNoteRef = AgendaLinkedNoteRef(
                noteUuid = "n-factures",
                noteId = 301L,
                title = "Factures 2026",
            )
            val resolvedPdf = AgendaResolvedAttachmentInfo(
                storedName = attPdf,
                displayName = "facture-edf.pdf",
                extension = "pdf",
                hostNotes = listOf(hostNoteRef),
            )
            val sub1 = AgendaSubtask(
                id = "s1",
                title = "Justificatif domicile",
                done = false,
                linkedAttachmentName = attPdf,
                linkedAttachmentLabel = "facture-edf.pdf",
            )
            val boardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "bt-pj",
                    spaceId = 1L,
                    title = "Passeport",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(listOf(sub1)),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
                resolvedSubtaskAttachmentsByName = mapOf(attPdf.lowercase() to resolvedPdf),
            )

            val snapshot = baseSnapshot.copy(boardTodoTasks = listOf(boardTask))
            var openedAtt: AgendaResolvedAttachmentInfo? = null
            var openedNoteId: Long? = null
            var unlinkedSubAtt: Pair<String, String>? = null

            TestScene(width = 1600, height = 960, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = spaces,
                        activeSpace = spaces.first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                        isCalendarConnected = false,
                        boardHeightDp = 320f,
                        callbacks = AgendaUiCallbacks(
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
                            onOpenNote = { openedNoteId = it },
                            onOpenAttachment = { openedAtt = it },
                            onUnlinkAttachmentFromSubtask = { taskUuid, subId -> unlinkedSubAtt = taskUuid to subId },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                // Expand task card
                val pill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_bt-pj" },
                )
                scene.clickAt(pill.center.x, pill.center.y)
                scene.renderFrame()

                // Verify overall task reports host note ("Factures 2026") where PJ lives
                val hostNoteChip = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_note_n-factures" },
                )
                // Hovering subtask with PJ chip must produce zero layout shift
                val rowBefore = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                )
                val pjChipBefore = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_attachment_chip_s1" },
                )
                scene.hoverAt(rowBefore.center.x, rowBefore.center.y)
                scene.renderFrame()
                val rowAfter = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                )
                val pjChipAfter = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_attachment_chip_s1" },
                )
                assertEquals(rowBefore.top, rowAfter.top)
                assertEquals(rowBefore.bottom, rowAfter.bottom)
                assertEquals(pjChipBefore, pjChipAfter)

                // Clicking PJ chip opens attachment
                scene.clickAt(pjChipAfter.center.x, pjChipAfter.center.y)
                scene.renderFrame()
                assertEquals(attPdf, openedAtt?.storedName)

                // Clicking host note opens Factures 2026 (301L)
                scene.clickAt(hostNoteChip.center.x, hostNoteChip.center.y)
                scene.renderFrame()
                assertEquals(301L, openedNoteId)

                // Clicking unlink X triggers onUnlinkAttachmentFromSubtask
                val unlinkBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_unlink_attachment_s1" },
                )
                scene.clickAt(unlinkBtn.center.x, unlinkBtn.center.y)
                scene.renderFrame()
                assertEquals("bt-pj" to "s1", unlinkedSubAtt)
            }

            // Picker dialog: switch to Pièces jointes tab, filter by host note title, and pick attachment
            var pickedAtt: AgendaLinkableAttachment? = null
            TestScene(width = 900, height = 700, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaNotePickerDialog(
                        notes = listOf(AgendaLinkableNote(301L, "n-factures", 1L, "Factures 2026")),
                        attachments = listOf(
                            AgendaLinkableAttachment(
                                storedName = attPdf,
                                displayName = "facture-edf.pdf",
                                extension = "pdf",
                                spaceId = 1L,
                                hostNotes = listOf(AgendaLinkableNote(301L, "n-factures", 1L, "Factures 2026")),
                            ),
                            AgendaLinkableAttachment(
                                storedName = attPng,
                                displayName = "photo-passeport.png",
                                extension = "png",
                                spaceId = 1L,
                                hostNotes = listOf(AgendaLinkableNote(302L, "n-photos", 1L, "Studio Photo")),
                            ),
                        ),
                        spaces = spaces,
                        onDismiss = {},
                        onPick = {},
                        onPickAttachment = { pickedAtt = it },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val attTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_attachments" },
                )
                scene.clickAt(attTab.center.x, attTab.center.y)
                scene.renderFrame()

                val searchBox = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_search_attachments" },
                )
                scene.clickAt(searchBox.center.x, searchBox.center.y)
                scene.renderFrame()
                scene.typeText("Factures")
                scene.renderFrame()

                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_attachment_$attPng" },
                )
                val pdfRow = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_attachment_$attPdf" },
                )
                scene.clickAt(pdfRow.center.x, pdfRow.center.y)
                scene.renderFrame()
                assertEquals(attPdf, pickedAtt?.storedName)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun pickerHasOnlyNotesAndAttachmentsTabsAndSupportsInlineNoteAndAttachmentCreation() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val spaces = sampleSpaces()
            val notes = listOf(
                AgendaLinkableNote(301L, "n-factures", 1L, "Factures 2026"),
                AgendaLinkableNote(302L, "n-travaux", 1L, "Travaux salon"),
            )
            val destinations = listOf(
                AgendaNoteDestination.ExistingPlace(spaceId = 1L, place = NotePlace.Folder(10L), label = "Agenda"),
            )
            var createdNote: Pair<String, AgendaNoteDestination>? = null
            val importedCalls = mutableListOf<Pair<AgendaPickedLocalFile, AgendaAttachmentImportTarget>>()
            val fakePickedFile = AgendaPickedLocalFile(
                name = "devis-plombier.pdf",
                extension = "pdf",
                fallbackBytes = byteArrayOf(1, 2, 3),
            )

            TestScene(width = 900, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaNotePickerDialog(
                        notes = notes,
                        attachments = emptyList(),
                        spaces = spaces,
                        destinations = destinations,
                        initialSpaceId = 1L,
                        preferredHostNoteUuid = "n-travaux",
                        onDismiss = {},
                        onPick = {},
                        onPickAttachment = {},
                        onCreateNewNote = { title, dest -> createdNote = title to dest },
                        onImportAttachment = { file, target -> importedCalls += file to target },
                        onPickLocalFile = { fakePickedFile },
                    )
                }
            }.use { scene ->
                scene.renderFrame()

                // 1) Top bar must ONLY contain Notes and Pièces jointes tabs (no dedicated Nouvelle note tab)
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_notes" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_attachments" },
                )
                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_new" },
                )

                // 2) Inline new note inside Notes tab + Back button + Confirm creation
                val inlineNewNoteBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_inline_new_note" },
                )
                scene.clickAt(inlineNewNoteBtn.center.x, inlineNewNoteBtn.center.y)
                scene.renderFrame()

                val backBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_create_note_back" },
                )
                scene.clickAt(backBtn.center.x, backBtn.center.y)
                scene.renderFrame()

                val inlineBtnAgain = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_inline_new_note" },
                )
                scene.clickAt(inlineBtnAgain.center.x, inlineBtnAgain.center.y)
                scene.renderFrame()

                val titleInput = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_new_note_title" },
                )
                scene.clickAt(titleInput.center.x, titleInput.center.y)
                scene.renderFrame()
                scene.typeText("Dossier Assurance")
                scene.renderFrame()

                val createConfirmBtn = assertNotNull(scene.boundsOf(textEquals("Créer et associer")))
                scene.clickAt(createConfirmBtn.center.x, createConfirmBtn.center.y)
                scene.renderFrame()
                assertEquals("Dossier Assurance", createdNote?.first)

                // 3) Switch to Pièces jointes tab and add a new attachment inline into existing note
                val attTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_attachments" },
                )
                scene.clickAt(attTab.center.x, attTab.center.y)
                scene.renderFrame()

                val addAttBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_add_attachment" },
                )
                scene.clickAt(addAttBtn.center.x, addAttBtn.center.y)
                scene.renderFrame()

                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_import_att_back" },
                )
                val addConfirmBtn = assertNotNull(scene.boundsOf(textEquals("Ajouter et associer")))
                scene.clickAt(addConfirmBtn.center.x, addConfirmBtn.center.y)
                scene.renderFrame()

                assertEquals(1, importedCalls.size)
                assertEquals("devis-plombier.pdf", importedCalls[0].first.name)
                val target1 = importedCalls[0].second as AgendaAttachmentImportTarget.ExistingNote
                assertEquals("n-travaux", target1.note.noteUuid)

                // 4) Switch target to Nouvelle note and confirm saving the PJ in a newly created note
                val newTargetPill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_att_target_new" },
                )
                scene.clickAt(newTargetPill.center.x, newTargetPill.center.y)
                scene.renderFrame()
                val addConfirmBtn2 = assertNotNull(scene.boundsOf(textEquals("Ajouter et associer")))
                scene.clickAt(addConfirmBtn2.center.x, addConfirmBtn2.center.y)
                scene.renderFrame()

                assertEquals(2, importedCalls.size)
                val target2 = importedCalls[1].second as AgendaAttachmentImportTarget.NewNote
                assertEquals("devis-plombier", target2.title)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun pickerHasEventsTasksTabAndBoardTaskDisplaysLinkedEventsAndTasks() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 15)
            val space = SpaceEntity(id = 1L, name = "Perso", accentColor = AccentColor.Coral)
            val linkableNotes = listOf(AgendaLinkableNote(10L, "n-1", 1L, "Dégats des eaux"))
            val linkableEvents = listOf(
                AgendaLinkableEvent(
                    accountEmail = "perso@example.com",
                    calendarId = "perso@example.com",
                    eventId = "gcal-plombier",
                    spaceId = 1L,
                    title = "Plombier",
                    startEpochMs = today.toLocalEpochMillis(9, 0),
                    endEpochMs = today.toLocalEpochMillis(11, 0),
                    allDay = false,
                    colorHex = "#6ab04c",
                    dateIso = "2026-12-15",
                )
            )
            val linkableTasks = listOf(
                AgendaLinkableTask(
                    uuid = "t-assur",
                    spaceId = 1L,
                    title = "Contacter assurance",
                    done = false,
                    priority = true,
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = "2026-12-16",
                )
            )
            val boardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-main",
                    spaceId = 1L,
                    title = "Carte d'identité",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask(
                                id = "s1",
                                title = "RDV Mairie",
                                linkedEventCalendarId = "perso@example.com",
                                linkedEventId = "gcal-plombier",
                                linkedEventTitle = "Plombier",
                            ),
                            AgendaSubtask(
                                id = "s2",
                                title = "Dossier",
                                linkedTaskUuid = "t-assur",
                                linkedTaskTitle = "Contacter assurance",
                            ),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
                resolvedSubtaskEventsById = mapOf(
                    "gcal-plombier" to AgendaResolvedEventInfo(
                        calendarId = "perso@example.com",
                        eventId = "gcal-plombier",
                        title = "Plombier",
                        dateIso = "2026-12-15",
                        colorHex = "#6ab04c",
                    ),
                ),
                resolvedSubtaskTasksByUuid = mapOf(
                    "t-assur" to AgendaResolvedTaskInfo(
                        taskUuid = "t-assur",
                        title = "Contacter assurance",
                    ),
                ),
            )
            val snapshot = AgendaWeekSnapshot(
                weekStart = today.weekStartMonday(),
                weekIso = today.isoWeekKey(),
                templates = emptyList(),
                magnetInstancesByDay = emptyMap(),
                dayTasksByDay = emptyMap(),
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
                rolloverDismissed = false,
                weeklyGoal = "",
                pinnedNotes = emptyList(),
                eventsByDay = emptyMap(),
                boardTodoTasks = listOf(boardTask),
            )

            var pickedEvent: AgendaLinkableEvent? = null
            var pickedTask: AgendaLinkableTask? = null
            var createdEventQuery: String? = null
            var showPicker by mutableStateOf(true)

            TestScene(width = 1200, height = 820, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    Box(modifier = Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(16.dp)) {
                        AgendaBoardTaskChip(
                            taskView = boardTask,
                            today = today,
                            dragEnabled = false,
                            onToggleDone = {},
                            onTogglePriority = {},
                            onMoveStatus = {},
                            onEdit = {},
                            onLinkNote = {},
                            onUnlinkNote = {},
                            onDelete = {},
                            onOpenNote = {},
                            expanded = true,
                        )
                        if (showPicker) {
                            AgendaNotePickerDialog(
                                notes = linkableNotes,
                                attachments = emptyList<AgendaLinkableAttachment>(),
                                events = linkableEvents,
                                tasks = linkableTasks,
                                excludeTaskUuid = "t-main",
                                spaces = listOf(space),
                                onDismiss = { showPicker = false },
                                onPick = {},
                                onPickAttachment = {},
                                onPickEvent = { pickedEvent = it },
                                onPickTask = { pickedTask = it },
                                onCreateEvent = { createdEventQuery = it },
                            )
                        }
                    }
                }
            }.use { scene ->
                scene.renderFrame()
                // Board task card displays aggregated linked event + task chips
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_event_gcal-plombier" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_task_t-assur" },
                )

                // Switch to RDV & Tâches tab in picker
                val eventsTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_events_tasks" },
                )
                scene.clickAt(eventsTab.center.x, eventsTab.center.y)
                scene.renderFrame()

                val evRow = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_event_gcal-plombier" },
                )
                scene.clickAt(evRow.center.x, evRow.center.y)
                scene.renderFrame()
                assertEquals("gcal-plombier", pickedEvent?.eventId)

                val taskRow = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_task_t-assur" },
                )
                scene.clickAt(taskRow.center.x, taskRow.center.y)
                scene.renderFrame()
                assertEquals("t-assur", pickedTask?.uuid)

                val createEvBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_create_event" },
                )
                scene.clickAt(createEvBtn.center.x, createEvBtn.center.y)
                scene.renderFrame()
                assertNotNull(createdEventQuery)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun pickerShowsContextSuggestionsAndHybridSemanticResultsAcrossTabs() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val spaces = sampleSpaces()
            val notes = listOf(
                AgendaLinkableNote(1L, "n-courses", 1L, "Liste courses"),
                AgendaLinkableNote(2L, "n-plombier", 1L, "Rénovation salle de bain"),
                AgendaLinkableNote(3L, "n-voyage", 1L, "Billets train"),
            )
            val attachments = listOf(
                AgendaLinkableAttachment(
                    storedName = "receipt.pdf",
                    displayName = "ticket-caisse.pdf",
                    extension = "pdf",
                    spaceId = 1L,
                ),
                AgendaLinkableAttachment(
                    storedName = "photo-fuite.jpg",
                    displayName = "IMG_2026.jpg",
                    extension = "jpg",
                    spaceId = 1L,
                ),
            )
            val events = listOf(
                AgendaLinkableEvent(
                    accountEmail = "a@b.c",
                    calendarId = "cal-1",
                    eventId = "ev-1",
                    spaceId = 1L,
                    title = "Boulangerie",
                    startEpochMs = 1_765_500_000_000L,
                    endEpochMs = 1_765_503_600_000L,
                    allDay = false,
                    dateIso = "2026-12-12",
                ),
                AgendaLinkableEvent(
                    accountEmail = "a@b.c",
                    calendarId = "cal-1",
                    eventId = "ev-2",
                    spaceId = 1L,
                    title = "Visite artisan sanitaire",
                    startEpochMs = 1_765_507_200_000L,
                    endEpochMs = 1_765_510_800_000L,
                    allDay = false,
                    dateIso = "2026-12-12",
                ),
            )
            val tasks = listOf(
                AgendaLinkableTask(
                    uuid = "t-1",
                    spaceId = 1L,
                    title = "Acheter joints étanchéité",
                    done = false,
                    priority = false,
                ),
            )

            var pickedNote: AgendaLinkableNote? = null
            TestScene(width = 900, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaNotePickerDialog(
                        notes = notes,
                        attachments = attachments,
                        events = events,
                        tasks = tasks,
                        spaces = spaces,
                        contextQuery = "Appeler le plombier pour la fuite",
                        semanticRanker = { query, _, _, _, _, _, _ ->
                            if (query.contains("plombier", ignoreCase = true) || query.contains("fuite", ignoreCase = true)) {
                                AgendaSemanticScores(
                                    noteScores = mapOf("n-plombier" to 0.89f),
                                    attachmentScores = mapOf("photo-fuite.jpg" to (0.86f to SemanticModality.IMAGE)),
                                    eventScores = mapOf("cal-1:ev-2" to 0.84f),
                                    taskScores = mapOf("t-1" to 0.81f),
                                )
                            } else if (query.contains("salle", ignoreCase = true) || query.contains("train", ignoreCase = true) || query.contains("vacances", ignoreCase = true)) {
                                AgendaSemanticScores(
                                    noteScores = mapOf("n-voyage" to 0.88f),
                                )
                            } else {
                                AgendaSemanticScores()
                            }
                        },
                        onDismiss = {},
                        onPick = { pickedNote = it },
                        onPickAttachment = {},
                        onPickEvent = {},
                        onPickTask = {},
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                Thread.sleep(30)
                scene.renderFrame()

                // 1) Context suggestion on Notes tab surfaces n-plombier above n-courses
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_suggested_notes_header" },
                )
                val suggestedNoteBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_note_n-plombier" },
                )
                val regularNoteBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_note_n-courses" },
                )
                assertTrue(suggestedNoteBounds.top < regularNoteBounds.top)

                // 2) Switch to Attachments tab -> visual attachment photo-fuite.jpg suggested above receipt.pdf
                val attTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_attachments" },
                )
                scene.clickAt(attTab.center.x, attTab.center.y)
                scene.renderFrame()
                Thread.sleep(30)
                scene.renderFrame()

                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_suggested_attachments_header" },
                )
                val suggestedAtt = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_attachment_photo-fuite.jpg" },
                )
                val regularAtt = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_attachment_receipt.pdf" },
                )
                assertTrue(suggestedAtt.top < regularAtt.top)

                // 3) Switch to Events/Tasks tab -> ev-2 & t-1 suggested above ev-1
                val evTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_events_tasks" },
                )
                scene.clickAt(evTab.center.x, evTab.center.y)
                scene.renderFrame()
                Thread.sleep(30)
                scene.renderFrame()

                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_suggested_events_tasks_header" },
                )
                val suggestedEv = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_event_ev-2" },
                )
                val regularEv = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_event_ev-1" },
                )
                assertTrue(suggestedEv.top < regularEv.top)

                // 4) Switch back to Notes tab, type a query ("vacances") -> Suggested disappears, semantic match n-voyage appears with badge
                val notesTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_notes" },
                )
                scene.clickAt(notesTab.center.x, notesTab.center.y)
                scene.renderFrame()

                val searchField = assertNotNull(
                    scene.boundsOf { SemanticsProperties.EditableText in it.config },
                )
                scene.clickAt(searchField.center.x, searchField.center.y)
                scene.renderFrame()
                scene.typeText("vacances")
                Thread.sleep(240)
                scene.renderFrame()

                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_suggested_notes_header" },
                )
                val semanticNoteBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_note_n-voyage" },
                )
                assertNotNull(
                    scene.boundsOf { node ->
                        node.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_note_n-voyage" &&
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Sémantique" } == true
                    },
                )
                scene.clickAt(semanticNoteBounds.center.x, semanticNoteBounds.center.y)
                scene.renderFrame()
                assertEquals("n-voyage", pickedNote?.noteUuid)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dayColumnPlusButtonCreatesEventInsteadOfDayTask() {
        val today = AgendaDate(2026, 12, 15)
        val weekStart = today.weekStartMonday()
        val snapshot = AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = today.isoWeekKey(),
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
        val spaces = listOf(SpaceEntity(id = 1L, name = "Perso", accentColor = AccentColor.Coral))
        val openedNewEventDates = mutableListOf<String>()
        val openedDayTaskDates = mutableListOf<String>()

        TestScene(width = 1600, height = 960, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                AgendaDesktopContent(
                    snapshot = snapshot,
                    today = today,
                    selectedDateIso = today.toIso(),
                    viewMode = AgendaDesktopViewMode.Columns,
                    stripOpen = true,
                    spaces = spaces,
                    activeSpace = spaces.first(),
                    defaultAccent = AccentColor.Coral,
                    syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                    isCalendarConnected = false,
                    boardHeightDp = DEFAULT_AGENDA_BOARD_HEIGHT_DP,
                    callbacks = AgendaUiCallbacks(
                        onClose = {},
                        onShiftWeek = {},
                        onResetToday = {},
                        onSelectDay = {},
                        onSetDesktopViewMode = {},
                        onToggleStripOpen = {},
                        onSyncCalendar = {},
                        onOpenCalendarSettings = {},
                        onOpenNewEvent = { openedNewEventDates += it },
                        onEditEvent = {},
                        onOpenAddDayTask = { openedDayTaskDates += it },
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
                    ),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            val addEventBtn = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_add_event_${today.toIso()}" },
            )
            scene.clickAt(addEventBtn.center.x, addEventBtn.center.y)
            scene.renderFrame()
            assertEquals(listOf(today.toIso()), openedNewEventDates)
            assertEquals(emptyList(), openedDayTaskDates)
        }
    }

    @Test
    fun pickerCrossTabSuggestedStripAppearsAboveTabsAllowsOneClickPickAndHidesOnSearch() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val spaces = sampleSpaces()
            val notes = listOf(
                AgendaLinkableNote(1L, "n-courses", 1L, "Liste courses"),
                AgendaLinkableNote(2L, "n-plombier", 1L, "Rénovation salle de bain"),
            )
            val attachments = listOf(
                AgendaLinkableAttachment(
                    storedName = "photo-fuite.jpg",
                    displayName = "IMG_2026.jpg",
                    extension = "jpg",
                    spaceId = 1L,
                ),
            )
            val events = listOf(
                AgendaLinkableEvent(
                    accountEmail = "a@b.c",
                    calendarId = "cal-1",
                    eventId = "ev-2",
                    spaceId = 1L,
                    title = "Visite artisan sanitaire",
                    startEpochMs = 1_765_507_200_000L,
                    endEpochMs = 1_765_510_800_000L,
                    allDay = false,
                    dateIso = "2026-12-12",
                ),
            )
            val tasks = listOf(
                AgendaLinkableTask(
                    uuid = "t-1",
                    spaceId = 1L,
                    title = "Acheter joints étanchéité",
                    done = false,
                    priority = false,
                ),
            )

            var pickedAttachment: AgendaLinkableAttachment? = null
            TestScene(width = 900, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                    AgendaNotePickerDialog(
                        notes = notes,
                        attachments = attachments,
                        events = events,
                        tasks = tasks,
                        spaces = spaces,
                        contextQuery = "Appeler le plombier pour la fuite",
                        semanticRanker = { _, noteUuids, attachmentNames, _, eventCandidates, taskCandidates, _ ->
                            AgendaSemanticScores(
                                noteScores = if ("n-plombier" in noteUuids) mapOf("n-plombier" to 0.89f) else emptyMap(),
                                attachmentScores = if ("photo-fuite.jpg" in attachmentNames) {
                                    mapOf("photo-fuite.jpg" to (0.92f to SemanticModality.IMAGE))
                                } else emptyMap(),
                                eventScores = if (eventCandidates.any { it.id == "cal-1:ev-2" }) {
                                    mapOf("cal-1:ev-2" to 0.86f)
                                } else emptyMap(),
                                taskScores = if (taskCandidates.any { it.id == "t-1" }) {
                                    mapOf("t-1" to 0.80f)
                                } else emptyMap(),
                            )
                        },
                        onDismiss = {},
                        onPick = {},
                        onPickAttachment = { pickedAttachment = it },
                        onPickEvent = {},
                        onPickTask = {},
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                Thread.sleep(40)
                scene.renderFrame()

                val stripHeader = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_cross_tab_suggested_header" },
                )
                val notesTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_tab_notes" },
                )
                assertTrue(stripHeader.top < notesTab.top)

                // Top 3 cross-tab chips (photo-fuite.jpg, n-plombier, ev-2) are visible on open while on Notes tab
                val quickAtt = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_quick_att_photo-fuite.jpg" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_quick_note_n-plombier" },
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_quick_ev_ev-2" },
                )
                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_quick_task_t-1" },
                )

                // One-click pick on Attachment chip without switching tabs
                scene.clickAt(quickAtt.center.x, quickAtt.center.y)
                scene.renderFrame()
                assertEquals("photo-fuite.jpg", pickedAttachment?.storedName)

                // Typing in search box hides the cross-tab suggested strip
                val searchField = assertNotNull(
                    scene.boundsOf { SemanticsProperties.EditableText in it.config },
                )
                scene.clickAt(searchField.center.x, searchField.center.y)
                scene.renderFrame()
                scene.typeText("courses")
                scene.renderFrame()
                assertEquals(
                    null,
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_picker_cross_tab_suggested_header" },
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
