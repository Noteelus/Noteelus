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
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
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
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardPanel
import com.melanoxy.noteelus.ui.screens.agenda.AgendaDesktopContent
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
        onOpenNote = {},
        onMoveBoardTaskStatus = onMoveBoardTaskStatus,
        onSetTaskDueDate = onSetTaskDueDate,
        onToggleBoardSubtask = onToggleBoardSubtask,
        onAddBoardSubtask = onAddBoardSubtask,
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
                // Substeps stay collapsed at rest (no hover-expand)
                assertEquals(null, scene.boundsOf(textEquals("Timbre fiscal")))

                // Clicking the percentage pill expands the checklist
                val pillBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtasks_pill_st-1" },
                    "Subtask percentage pill bounds",
                )
                scene.clickAt(pillBounds.center.x, pillBounds.center.y)
                scene.renderFrame()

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

                // 1) Drag open card from its expanded substep area into Waiting column
                val subRowBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_subtask_row_s1" },
                )
                val waitingBounds = assertNotNull(scene.boundsOf(textEquals("Waiting")))
                scene.drag(subRowBounds.center, Offset(waitingBounds.center.x, waitingBounds.center.y + 40f), steps = 16)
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
}
