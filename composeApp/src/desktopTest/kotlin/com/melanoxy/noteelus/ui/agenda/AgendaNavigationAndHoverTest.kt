package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaMagnetInstanceView
import com.melanoxy.noteelus.data.agenda.AgendaPinnedNoteView
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.agenda.GoogleCalendarEventDraft
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardTaskChip
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardTaskDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaCalendarFocusTarget
import com.melanoxy.noteelus.ui.screens.agenda.AgendaDesktopContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaEventDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaNavigationAndHoverTest {

    private fun sampleSpaces(): List<SpaceEntity> = listOf(
        SpaceEntity(id = 1L, name = "Personnel", accentColor = AccentColor.Coral),
    )

    private fun emptyCallbacks(
        onEditEvent: (AgendaCalendarEventView) -> Unit = {},
        onEditBoardTask: (AgendaTaskView) -> Unit = {},
        onRenameBoardSubtask: (String, String, String) -> Unit = { _, _, _ -> },
        onOpenLinkedEvent: (AgendaResolvedEventInfo) -> Unit = {},
        onEditLinkedEvent: (AgendaResolvedEventInfo) -> Unit = {},
        onOpenLinkedTask: (AgendaResolvedTaskInfo) -> Unit = {},
        onEditLinkedTask: (AgendaResolvedTaskInfo) -> Unit = {},
        onFocusTaskInCalendar: (String, String, String?) -> Unit = { _, _, _ -> },
    ): AgendaUiCallbacks = AgendaUiCallbacks(
        onClose = {},
        onShiftWeek = {},
        onResetToday = {},
        onSelectDay = {},
        onSetDesktopViewMode = {},
        onToggleStripOpen = {},
        onSyncCalendar = {},
        onOpenCalendarSettings = {},
        onOpenNewEvent = {},
        onEditEvent = onEditEvent,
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
        onEditBoardTask = onEditBoardTask,
        onRenameBoardSubtask = onRenameBoardSubtask,
        onOpenLinkedEvent = onOpenLinkedEvent,
        onEditLinkedEvent = onEditLinkedEvent,
        onOpenLinkedTask = onOpenLinkedTask,
        onEditLinkedTask = onEditLinkedTask,
        onFocusTaskInCalendar = onFocusTaskInCalendar,
    )

    private fun waitForCondition(scene: TestScene, what: String, condition: () -> Boolean) {
        repeat(60) {
            scene.clockMillis += 60
            scene.renderFrame()
            if (condition()) return
            Thread.sleep(15)
        }
        error("Timed out waiting for $what")
    }

    private fun collectTextUnder(node: SemanticsNode): List<String> {
        val out = mutableListOf<String>()
        fun walk(cur: SemanticsNode) {
            cur.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            cur.children.forEach(::walk)
        }
        walk(node)
        return out
    }

    private fun findNodeByTag(scene: TestScene, tag: String): SemanticsNode? {
        var found: SemanticsNode? = null
        scene.boundsOf { node ->
            if (node.config.getOrNull(SemanticsProperties.TestTag) == tag) {
                found = node
                true
            } else {
                false
            }
        }
        return found
    }

    @Test
    fun boardTaskClickNavigatesToCalendarWhilePencilButtonsEdit() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 15)
            val eventDate = AgendaDate(2026, 12, 17)
            val linkedEventEntity = AgendaCalendarEventCacheEntity(
                accountEmail = "perso@example.com",
                calendarId = "primary",
                eventId = "gcal-prefecture",
                spaceId = 1L,
                title = "Retour Préfecture CNI",
                startEpochMs = eventDate.toLocalEpochMillis(17, 0),
                endEpochMs = eventDate.toLocalEpochMillis(18, 0),
                allDay = false,
                colorHex = "#6ab04c",
            )
            val resolvedEvent = AgendaResolvedEventInfo(
                calendarId = "primary",
                eventId = "gcal-prefecture",
                title = "Retour Préfecture CNI",
                dateIso = eventDate.toIso(),
                startEpochMs = linkedEventEntity.startEpochMs,
                endEpochMs = linkedEventEntity.endEpochMs,
                colorHex = "#6ab04c",
                eventEntity = linkedEventEntity,
            )
            val resolvedTask = AgendaResolvedTaskInfo(
                taskUuid = "t-photos",
                title = "Faire photos identité",
                dueDateIso = "2026-12-16",
            )
            val boardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-cni",
                    spaceId = 1L,
                    title = "Carte d'identité renouvellement",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = "2026-12-18",
                    linkedEventCalendarId = "primary",
                    linkedEventId = "gcal-prefecture",
                    linkedTaskUuid = "t-photos",
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask(id = "s1", title = "Pré-demande ANTS", done = true),
                            AgendaSubtask(
                                id = "s2",
                                title = "Retrait mairie",
                                linkedEventCalendarId = "primary",
                                linkedEventId = "gcal-prefecture",
                                linkedEventTitle = "Retour Préfecture CNI",
                            ),
                        )
                    ),
                ),
                linkedNoteId = 1L,
                linkedNoteTitle = "Papiers CNI",
                linkedEvent = resolvedEvent,
                linkedTask = resolvedTask,
                resolvedSubtaskEventsById = mapOf("primary|gcal-prefecture" to resolvedEvent, "gcal-prefecture" to resolvedEvent),
            )

            val openedEvents = mutableListOf<String>()
            val editedEvents = mutableListOf<String>()
            val openedTasks = mutableListOf<String>()
            val editedTasks = mutableListOf<String>()
            val focusedDates = mutableListOf<Pair<String, String?>>()
            var taskEditCount = 0

            // 1) Collapsed card: clicking [📅] / [☑] navigates without editing; pencil edits task
            TestScene(width = 480, height = 360, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    Box(modifier = Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(16.dp)) {
                        AgendaBoardTaskChip(
                            taskView = boardTask,
                            today = today,
                            dragEnabled = false,
                            onToggleDone = {},
                            onTogglePriority = {},
                            onMoveStatus = {},
                            onEdit = { taskEditCount++ },
                            onLinkNote = {},
                            onUnlinkNote = {},
                            onDelete = {},
                            onOpenNote = {},
                            onOpenEvent = { openedEvents += it.eventId },
                            onEditEvent = { editedEvents += it.eventId },
                            onOpenTask = { openedTasks += it.taskUuid },
                            onEditTask = { editedTasks += it.taskUuid },
                            onFocusInCalendar = { iso, subId -> focusedDates += iso to subId },
                            expanded = false,
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()

                val eventBadge = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_events_badge_t-cni" },
                )
                scene.clickAt(eventBadge.center.x, eventBadge.center.y)
                scene.renderFrame()
                assertEquals(listOf("gcal-prefecture"), openedEvents)
                assertTrue(editedEvents.isEmpty())

                val taskBadge = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_tasks_badge_t-cni" },
                )
                scene.clickAt(taskBadge.center.x, taskBadge.center.y)
                scene.renderFrame()
                assertEquals(listOf("t-photos"), openedTasks)
                assertTrue(editedTasks.isEmpty())

                val pencilBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_edit_t-cni" },
                )
                scene.clickAt(pencilBtn.center.x, pencilBtn.center.y)
                scene.renderFrame()
                assertEquals(1, taskEditCount)
            }

            // 2) Expanded card: clicking due date / event chip / task chip navigates; clicking their pencils edits
            openedEvents.clear()
            editedEvents.clear()
            openedTasks.clear()
            editedTasks.clear()
            focusedDates.clear()
            taskEditCount = 0

            TestScene(width = 480, height = 520, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    Box(modifier = Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(16.dp)) {
                        AgendaBoardTaskChip(
                            taskView = boardTask,
                            today = today,
                            dragEnabled = false,
                            onToggleDone = {},
                            onTogglePriority = {},
                            onMoveStatus = {},
                            onEdit = { taskEditCount++ },
                            onLinkNote = {},
                            onUnlinkNote = {},
                            onDelete = {},
                            onOpenNote = {},
                            onOpenEvent = { openedEvents += it.eventId },
                            onEditEvent = { editedEvents += it.eventId },
                            onOpenTask = { openedTasks += it.taskUuid },
                            onEditTask = { editedTasks += it.taskUuid },
                            onFocusInCalendar = { iso, subId -> focusedDates += iso to subId },
                            expanded = true,
                        )
                    }
                }
            }.use { scene ->
                scene.renderFrame()

                val dueDateRow = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_due_date_t-cni" },
                )
                // Click the left part (label) of the due date row -> focuses calendar, does NOT edit
                scene.clickAt(dueDateRow.left + 12f, dueDateRow.center.y)
                scene.renderFrame()
                assertEquals(listOf<Pair<String, String?>>("2026-12-18" to null), focusedDates)
                assertEquals(0, taskEditCount)

                val dueEditPencil = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_due_edit_t-cni" },
                )
                scene.clickAt(dueEditPencil.center.x, dueEditPencil.center.y)
                scene.renderFrame()
                assertEquals(1, taskEditCount)

                val aggEventChip = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_event_gcal-prefecture" },
                )
                scene.clickAt(aggEventChip.left + 20f, aggEventChip.center.y)
                scene.renderFrame()
                assertEquals(listOf("gcal-prefecture"), openedEvents)
                assertTrue(editedEvents.isEmpty())

                val aggEventPencil = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_edit_event_gcal-prefecture" },
                )
                scene.clickAt(aggEventPencil.center.x, aggEventPencil.center.y)
                scene.renderFrame()
                assertEquals(listOf("gcal-prefecture"), editedEvents)

                val aggTaskChip = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_task_t-photos" },
                )
                scene.clickAt(aggTaskChip.left + 20f, aggTaskChip.center.y)
                scene.renderFrame()
                assertEquals(listOf("t-photos"), openedTasks)
                assertTrue(editedTasks.isEmpty())

                val aggTaskPencil = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_aggregated_edit_task_t-photos" },
                )
                scene.clickAt(aggTaskPencil.center.x, aggTaskPencil.center.y)
                scene.renderFrame()
                assertEquals(listOf("t-photos"), editedTasks)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun calendarTaskAndScheduledSubtaskSupportDirectPencilEditing() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 15)
            val weekStart = today.weekStartMonday()
            val dayTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-cal-1",
                    spaceId = 1L,
                    title = "Préparer dossier mairie",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = today.toIso(),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val scheduledSub = AgendaScheduledSubtaskView(
                parentTaskUuid = "t-parent",
                parentTaskTitle = "Carte d'identité",
                parentTaskPriority = false,
                parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                subtaskView = AgendaSubtaskView(
                    subtask = AgendaSubtask(id = "sub-cal-1", title = "Apporter justificatif", dueDateIso = today.toIso()),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            )
            val snapshot = AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekStart.isoWeekKey(),
                templates = emptyList(),
                magnetInstancesByDay = emptyMap(),
                dayTasksByDay = mapOf(today.toIso() to listOf(dayTask)),
                daySubtasksByDay = mapOf(today.toIso() to listOf(scheduledSub)),
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
                rolloverDismissed = false,
                weeklyGoal = "",
                pinnedNotes = emptyList(),
                eventsByDay = emptyMap(),
            )

            val editedTasks = mutableListOf<String>()
            val renamedSubtasks = mutableListOf<Triple<String, String, String>>()

            TestScene(width = 1280, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = sampleSpaces(),
                        activeSpace = sampleSpaces().first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Idle,
                        isCalendarConnected = true,
                        hoverDelayMillis = 0L,
                        callbacks = emptyCallbacks(
                            onEditBoardTask = { editedTasks += it.task.uuid },
                            onRenameBoardSubtask = { taskUuid, subId, newTitle ->
                                renamedSubtasks += Triple(taskUuid, subId, newTitle)
                            },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()

                // Hover day task to reveal its pencil button, then click pencil
                val taskBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_task_t-cal-1" },
                )
                scene.hoverAt(taskBounds.center.x, taskBounds.center.y)
                scene.renderFrame()
                val taskPencil = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_task_edit_t-cal-1" },
                )
                scene.clickAt(taskPencil.center.x, taskPencil.center.y)
                scene.renderFrame()
                assertEquals(listOf("t-cal-1"), editedTasks)

                // Hover scheduled subtask to reveal its pencil button, click pencil, edit inline & save
                val subBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_scheduled_subtask_sub-cal-1" },
                )
                scene.hoverAt(subBounds.center.x, subBounds.center.y)
                scene.renderFrame()
                val subPencil = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_scheduled_subtask_edit_sub-cal-1" },
                )
                scene.clickAt(subPencil.center.x, subPencil.center.y)
                scene.renderFrame()

                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_scheduled_subtask_edit_input_sub-cal-1" },
                )
                scene.typeText(" original")
                scene.renderFrame()
                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_scheduled_subtask_edit_save_sub-cal-1" },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
                assertEquals(
                    listOf(Triple("t-parent", "sub-cal-1", "Apporter justificatif original")),
                    renamedSubtasks,
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun hoveringReducedCalendarItemsShowsFullReadableInfoAndHidesOnClickOrNoteBadge() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 15)
            val weekStart = today.weekStartMonday()
            val event = AgendaCalendarEventCacheEntity(
                accountEmail = "perso@example.com",
                calendarId = "primary",
                eventId = "ev-retour",
                spaceId = 1L,
                title = "Retour Préfecture CNI renouvellement",
                startEpochMs = today.toLocalEpochMillis(17, 0),
                endEpochMs = today.toLocalEpochMillis(18, 0),
                allDay = false,
                colorHex = "#6ab04c",
                location = "Préfecture du Rhône",
            )
            val eventView = AgendaCalendarEventView(
                event = event,
                linkedNoteId = 7L,
                linkedNoteTitle = "Dossier identité",
                linkedNoteUuid = "note-cni",
            )
            val longDayTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-long",
                    spaceId = 1L,
                    title = "Vérifier absolument toutes les pièces justificatives originales et photocopies avant le rendez-vous à la préfecture",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = today.toIso(),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val magnetTemplate = AgendaMagnetTemplateEntity(
                uuid = "m-run",
                spaceId = 1L,
                label = "Course",
                iconKey = "sparkles",
                color = "Emerald",
            )
            val magnetInstance = AgendaMagnetInstanceView(
                instance = AgendaMagnetInstanceEntity(
                    uuid = "mi-1",
                    spaceId = 1L,
                    templateUuid = "m-run",
                    dateIso = today.toIso(),
                    detail = "10 km parc Tête d'Or",
                ),
                template = magnetTemplate,
            )
            val longDayNote = AgendaPinnedNoteView(
                pinned = AgendaPinnedNoteEntity(
                    uuid = "pn-1",
                    spaceId = 1L,
                    noteUuid = "note-long",
                    dateIso = today.toIso(),
                ),
                noteId = 9L,
                title = "Compte-rendu très détaillé de la démarche administrative préfecture",
                isLockedOrMissing = false,
            )

            val snapshot = AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekStart.isoWeekKey(),
                templates = listOf(magnetTemplate),
                magnetInstancesByDay = mapOf(today.toIso() to listOf(magnetInstance)),
                dayTasksByDay = mapOf(today.toIso() to listOf(longDayTask)),
                dayNotesByDay = mapOf(today.toIso() to listOf(longDayNote)),
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
                rolloverDismissed = false,
                weeklyGoal = "",
                pinnedNotes = emptyList(),
                eventsByDay = mapOf(today.toIso() to listOf(eventView)),
            )

            val editedEvents = mutableListOf<String>()
            TestScene(width = 1120, height = 960, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = today.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = sampleSpaces(),
                        activeSpace = sampleSpaces().first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Idle,
                        isCalendarConnected = true,
                        nowMillis = today.toLocalEpochMillis(15, 0),
                        focusTarget = AgendaCalendarFocusTarget(
                            dateIso = today.toIso(),
                            eventId = "ev-retour",
                            calendarId = "primary",
                            nonce = 1L,
                        ),
                        hoverDelayMillis = 20L,
                        callbacks = emptyCallbacks(
                            onEditEvent = { editedEvents += it.event.eventId },
                        ),
                    )
                }
            }.use { scene ->
                scene.renderFrame()

                // 1) Compact timed event: hover displays full title, time range, location, and linked note
                val eventBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_timeline_event_ev-retour" },
                )
                scene.hoverAt(eventBounds.left + 16f, eventBounds.center.y)
                waitForCondition(scene, "event hover card") {
                    findNodeByTag(scene, "agenda_event_hover_ev-retour") != null
                }
                val hoverNode = assertNotNull(findNodeByTag(scene, "agenda_event_hover_ev-retour"))
                val hoverTexts = collectTextUnder(hoverNode)
                assertTrue(hoverTexts.any { it.contains("Retour Préfecture CNI renouvellement") }, "Expected full event title in $hoverTexts")
                assertTrue(hoverTexts.any { it.contains("17:00") && it.contains("18:00") }, "Expected full time range in $hoverTexts")
                assertTrue(hoverTexts.any { it.contains("Préfecture du Rhône") }, "Expected location in $hoverTexts")
                assertTrue(hoverTexts.any { it.contains("Dossier identité") }, "Expected linked note title in $hoverTexts")

                // 2) Moving onto the linked note icon badge suppresses the outer event hover card
                val noteBadgeBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_event_note_link_ev-retour" },
                )
                scene.hoverAt(noteBadgeBounds.center.x, noteBadgeBounds.center.y)
                waitForCondition(scene, "outer event hover card hides when hovering note badge") {
                    findNodeByTag(scene, "agenda_event_hover_ev-retour") == null
                }

                // 3) Re-hovering the event card shows it again, and clicking opens edit & dismisses hover card
                scene.hoverAt(eventBounds.left + 16f, eventBounds.center.y)
                waitForCondition(scene, "event hover card re-appears") {
                    findNodeByTag(scene, "agenda_event_hover_ev-retour") != null
                }
                scene.clickAt(eventBounds.left + 16f, eventBounds.center.y)
                scene.renderFrame()
                assertEquals(listOf("ev-retour"), editedEvents)
                assertNull(findNodeByTag(scene, "agenda_event_hover_ev-retour"))

                // 4) Hovering truncated day task displays full title
                val taskBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_task_t-long" },
                )
                scene.hoverAt(taskBounds.left + 12f, taskBounds.center.y)
                waitForCondition(scene, "truncated day task hover card") {
                    findNodeByTag(scene, "agenda_day_task_hover_t-long") != null
                }
                val taskHoverTexts = collectTextUnder(assertNotNull(findNodeByTag(scene, "agenda_day_task_hover_t-long")))
                assertTrue(
                    taskHoverTexts.any { it.contains("avant le rendez-vous à la préfecture") },
                    "Expected full task title in $taskHoverTexts",
                )

                // 5) Hovering placed magnet with hidden detail displays label + detail
                val magnetBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_placed_magnet_mi-1" },
                )
                scene.hoverAt(magnetBounds.left + 12f, magnetBounds.center.y)
                waitForCondition(scene, "magnet hover card") {
                    findNodeByTag(scene, "agenda_magnet_hover_mi-1") != null
                }
                val magnetHoverTexts = collectTextUnder(assertNotNull(findNodeByTag(scene, "agenda_magnet_hover_mi-1")))
                assertTrue(magnetHoverTexts.any { it.contains("10 km parc Tête d'Or") }, "Expected hidden magnet detail in $magnetHoverTexts")

                // 6) Hovering truncated day note displays full title
                val dayNoteBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_day_note_pn-1" },
                )
                scene.hoverAt(dayNoteBounds.left + 16f, dayNoteBounds.center.y)
                waitForCondition(scene, "day note hover card") {
                    findNodeByTag(scene, "agenda_day_note_hover_pn-1") != null
                }
                val noteHoverTexts = collectTextUnder(assertNotNull(findNodeByTag(scene, "agenda_day_note_hover_pn-1")))
                assertTrue(
                    noteHoverTexts.any { it.contains("démarche administrative préfecture") },
                    "Expected full day note title in $noteHoverTexts",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dayTaskZoneHeaderShowsSubtaskLabelWhenDayOnlyContainsSubtasks() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 15)
            val weekStart = today.weekStartMonday()
            val monIso = weekStart.toIso()
            val tueIso = weekStart.plusDays(1).toIso()
            val wedIso = weekStart.plusDays(2).toIso()

            val oneSub = AgendaScheduledSubtaskView(
                parentTaskUuid = "t-parent",
                parentTaskTitle = "Carte d'identité renouvellement",
                parentTaskPriority = false,
                parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                subtaskView = AgendaSubtaskView(
                    subtask = AgendaSubtask(id = "s-1", title = "Photos d'identité", dueDateIso = monIso),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            )
            val twoSubs = listOf(
                AgendaScheduledSubtaskView(
                    parentTaskUuid = "t-parent",
                    parentTaskTitle = "Carte d'identité renouvellement",
                    parentTaskPriority = false,
                    parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                    subtaskView = AgendaSubtaskView(
                        subtask = AgendaSubtask(id = "s-2a", title = "Timbre fiscal", dueDateIso = tueIso),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    ),
                ),
                AgendaScheduledSubtaskView(
                    parentTaskUuid = "t-parent",
                    parentTaskTitle = "Carte d'identité renouvellement",
                    parentTaskPriority = false,
                    parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                    subtaskView = AgendaSubtaskView(
                        subtask = AgendaSubtask(id = "s-2b", title = "Justificatif", dueDateIso = tueIso),
                        linkedNoteId = null,
                        linkedNoteTitle = null,
                    ),
                ),
            )
            val oneTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-single",
                    spaceId = 1L,
                    dateIso = wedIso,
                    title = "Payer facture",
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            val snapshot = AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekStart.isoWeekKey(),
                templates = emptyList(),
                magnetInstancesByDay = emptyMap(),
                dayTasksByDay = mapOf(wedIso to listOf(oneTask)),
                daySubtasksByDay = mapOf(
                    monIso to listOf(oneSub),
                    tueIso to twoSubs,
                ),
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
                rolloverDismissed = true,
                weeklyGoal = "",
                pinnedNotes = emptyList(),
                eventsByDay = emptyMap(),
            )

            TestScene(width = 1440, height = 820, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = today,
                        selectedDateIso = monIso,
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = sampleSpaces(),
                        activeSpace = sampleSpaces().first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Idle,
                        isCalendarConnected = false,
                        callbacks = emptyCallbacks(),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "SOUS-TÂCHE" } == true },
                    "Expected SOUS-TÂCHE header for single subtask day",
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "SOUS-TÂCHES" } == true },
                    "Expected SOUS-TÂCHES header for multi-subtask day",
                )
                assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "TÂCHE" } == true },
                    "Expected TÂCHE header for single task day",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun eventDialogAllowsCrossMonthMultiDayRangeSelectionAndPreservesExistingSpan() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val weekStart = AgendaDate(2026, 12, 14)
            val weekDays = (0..6).map { weekStart.plusDays(it) }
            val savedDrafts = mutableListOf<GoogleCalendarEventDraft>()

            TestScene(width = 960, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaEventDialog(
                        weekDays = weekDays,
                        initialDateIso = "2026-12-18",
                        existingEvent = null,
                        initialTitle = "Vacances de Noël",
                        linkableNotes = emptyList(),
                        onDismiss = {},
                        onSave = { draft, _, _ -> savedDrafts += draft },
                    )
                }
            }.use { scene ->
                scene.renderFrame()

                val endPill = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_event_end_date_pill" },
                )
                scene.clickAt(endPill.center.x, endPill.center.y)
                scene.renderFrame()

                val nextMonth = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_event_cal_next_month" },
                )
                scene.clickAt(nextMonth.center.x, nextMonth.center.y)
                scene.renderFrame()

                val jan3 = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_event_cal_day_2027-01-03" },
                )
                scene.clickAt(jan3.center.x, jan3.center.y)
                scene.renderFrame()

                val badgeNode = assertNotNull(findNodeByTag(scene, "agenda_event_days_badge"))
                assertTrue(collectTextUnder(badgeNode).any { it == "17 j" }, "Expected 17 j duration badge")

                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Enregistrer" } == true },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
            }

            assertEquals(1, savedDrafts.size)
            assertEquals("2026-12-18", savedDrafts.single().dateIso)
            assertEquals("2027-01-03", savedDrafts.single().endDateIso)
            assertTrue(savedDrafts.single().allDay, "Selecting a multi-day span on a new event should auto-enable all-day")

            // Editing an existing multi-day event must preserve its full span
            val existingMultiDay = AgendaCalendarEventCacheEntity(
                accountEmail = "perso@example.com",
                calendarId = "primary",
                eventId = "ev-vacances",
                spaceId = 1L,
                title = "Vacances",
                startEpochMs = AgendaDate(2026, 12, 20).toEpochDay() * 86_400_000L,
                endEpochMs = AgendaDate(2026, 12, 29).toEpochDay() * 86_400_000L,
                allDay = true,
            )
            val editedDrafts = mutableListOf<GoogleCalendarEventDraft>()
            TestScene(width = 960, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaEventDialog(
                        weekDays = weekDays,
                        initialDateIso = "2026-12-20",
                        existingEvent = existingMultiDay,
                        linkableNotes = emptyList(),
                        onDismiss = {},
                        onSave = { draft, _, _ -> editedDrafts += draft },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val badgeNode = assertNotNull(findNodeByTag(scene, "agenda_event_days_badge"))
                assertTrue(collectTextUnder(badgeNode).any { it == "9 j" }, "Expected existing 9 j badge")

                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Enregistrer" } == true },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
            }

            assertEquals(1, editedDrafts.size)
            assertEquals("2026-12-20", editedDrafts.single().dateIso)
            assertEquals("2026-12-28", editedDrafts.single().endDateIso)
            assertTrue(editedDrafts.single().allDay)
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun multiDayAllDayEventShowsDayCounterAndFullRangeOnHover() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val weekStart = AgendaDate(2026, 12, 21) // Monday (day 2 of Dec 20..28)
            val monIso = weekStart.toIso()
            val multiDayEvent = AgendaCalendarEventView(
                event = AgendaCalendarEventCacheEntity(
                    accountEmail = "perso@example.com",
                    calendarId = "primary",
                    eventId = "ev-vacances",
                    spaceId = 1L,
                    title = "Vacances",
                    startEpochMs = AgendaDate(2026, 12, 20).toEpochDay() * 86_400_000L,
                    endEpochMs = AgendaDate(2026, 12, 29).toEpochDay() * 86_400_000L,
                    allDay = true,
                    colorHex = "#74D3AE",
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            val snapshot = AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekStart.isoWeekKey(),
                templates = emptyList(),
                magnetInstancesByDay = emptyMap(),
                dayTasksByDay = emptyMap(),
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
                rolloverDismissed = true,
                weeklyGoal = "",
                pinnedNotes = emptyList(),
                eventsByDay = mapOf(monIso to listOf(multiDayEvent)),
            )

            TestScene(width = 1120, height = 820, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = weekStart,
                        selectedDateIso = monIso,
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = false,
                        spaces = sampleSpaces(),
                        activeSpace = sampleSpaces().first(),
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Idle,
                        isCalendarConnected = true,
                        hoverDelayMillis = 20L,
                        callbacks = emptyCallbacks(),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val pillNode = assertNotNull(findNodeByTag(scene, "agenda_timeline_event_ev-vacances"))
                val pillTexts = collectTextUnder(pillNode)
                assertTrue(pillTexts.any { it == "2/9" }, "Expected 2/9 day counter in $pillTexts")

                val pillBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_timeline_event_ev-vacances" },
                )
                scene.hoverAt(pillBounds.center.x, pillBounds.center.y)
                waitForCondition(scene, "multi-day event hover card") {
                    findNodeByTag(scene, "agenda_event_hover_ev-vacances") != null
                }
                val hoverTexts = collectTextUnder(assertNotNull(findNodeByTag(scene, "agenda_event_hover_ev-vacances")))
                assertTrue(hoverTexts.any { it.contains("Vacances") }, "Expected event title in $hoverTexts")
                assertTrue(
                    hoverTexts.any { it.contains("20 déc.") && it.contains("28 déc.") && it.contains("9 j") },
                    "Expected full multi-day range in $hoverTexts",
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun newEventAndBoardTaskDefaultRemindersOnCanOptOutBeforeSaveAndNeverEnableRetroactivelyOnEdit() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 16)
            val weekDays = today.weekStartMonday().weekDays()

            // 1) New event: reminders start ON, user toggles OFF before saving -> reminders = emptyList(), remindersEnabled = false
            val savedEventDrafts = mutableListOf<GoogleCalendarEventDraft>()
            TestScene(width = 960, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaEventDialog(
                        weekDays = weekDays,
                        initialDateIso = "2026-12-18",
                        existingEvent = null,
                        initialTitle = "Déjeuner",
                        linkableNotes = emptyList(),
                        defaultGoogleRemindersEnabled = true,
                        onDismiss = {},
                        onSave = { draft, _, _ -> savedEventDrafts += draft },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val toggle = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_event_reminders_toggle" },
                )
                scene.clickAt(toggle.center.x, toggle.center.y)
                scene.renderFrame()
                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Enregistrer" } == true },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
            }
            assertEquals(1, savedEventDrafts.size)
            assertEquals(false, savedEventDrafts.single().remindersEnabled)
            assertEquals(emptyList(), savedEventDrafts.single().reminders)

            // 2) New board task: reminders start ON, user toggles OFF before saving -> task & subtask remindersEnabled = false
            var savedNewTaskReminders: Boolean? = null
            var savedNewSubtasks: List<AgendaSubtask> = emptyList()
            TestScene(width = 960, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaBoardTaskDialog(
                        isEdit = false,
                        today = today,
                        weekDays = weekDays,
                        initialTitle = "Préparer voyage",
                        initialDueDateIso = "2026-12-20",
                        initialSubtasks = listOf(AgendaSubtask(id = "s1", title = "Valise", dueDateIso = "2026-12-19")),
                        defaultRemindersEnabled = true,
                        onDismiss = {},
                        onSave = { _, _, _, _, subs, rem ->
                            savedNewSubtasks = subs
                            savedNewTaskReminders = rem
                        },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val toggle = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_task_reminders_toggle" },
                )
                scene.clickAt(toggle.center.x, toggle.center.y)
                scene.renderFrame()
                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Enregistrer" } == true },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
            }
            assertEquals(false, savedNewTaskReminders)
            assertEquals(false, savedNewSubtasks.single().remindersEnabled)

            // 3) Editing a pre-existing task (remindersEnabled = false) without touching toggle keeps reminders OFF
            var savedEditedTaskReminders: Boolean? = null
            var savedEditedSubtasks: List<AgendaSubtask> = emptyList()
            TestScene(width = 960, height = 840, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                    AgendaBoardTaskDialog(
                        isEdit = true,
                        today = today,
                        weekDays = weekDays,
                        initialTitle = "Ancienne tâche",
                        initialDueDateIso = "2026-12-20",
                        initialRemindersEnabled = false,
                        initialSubtasks = listOf(AgendaSubtask(id = "s1", title = "Ancienne sous-tâche", dueDateIso = "2026-12-19", remindersEnabled = false)),
                        defaultRemindersEnabled = true,
                        onDismiss = {},
                        onSave = { _, _, _, _, subs, rem ->
                            savedEditedSubtasks = subs
                            savedEditedTaskReminders = rem
                        },
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val saveBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Enregistrer" } == true },
                )
                scene.clickAt(saveBtn.center.x, saveBtn.center.y)
                scene.renderFrame()
            }
            assertEquals(false, savedEditedTaskReminders)
            assertEquals(false, savedEditedSubtasks.single().remindersEnabled)
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
