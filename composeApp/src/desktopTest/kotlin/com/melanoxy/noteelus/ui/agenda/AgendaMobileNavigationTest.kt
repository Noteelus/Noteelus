package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaLinkableNote
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.semantic.AgendaSemanticScores
import com.melanoxy.noteelus.ui.screens.agenda.AgendaMobileContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaNotePickerDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaMobileNavigationTest {

    private fun emptySnapshot(weekStart: AgendaDate) = AgendaWeekSnapshot(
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

    private fun callbacks(
        onShiftWeek: (Int) -> Unit = {},
        onResetToday: () -> Unit = {},
        onJumpToDate: (AgendaDate) -> Unit = {},
    ) = AgendaUiCallbacks(
        onClose = {},
        onShiftWeek = onShiftWeek,
        onResetToday = onResetToday,
        onJumpToDate = onJumpToDate,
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

    private fun TestScene.settle() {
        repeat(4) {
            clockMillis += 1_000
            renderFrame()
        }
    }

    private fun TestScene.clickText(text: String) {
        val rect = texts.first { it.first == text }.second
        clickAt(rect.center.x, rect.center.y)
        settle()
    }

    private fun TestScene.clickPopupText(text: String) {
        val rect = popupTexts.first { it.first == text }.second
        clickAt(rect.center.x, rect.center.y)
        settle()
    }

    @Test
    fun tappingWeekLabelOpensNavigatorAndJumpsAcrossWeeksAndMonths() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 10)
            val weekStart = today.weekStartMonday() // 2026-12-07 (Sem. 50)
            val jumped = mutableListOf<AgendaDate>()
            var resetCount = 0

            TestScene(width = 780, height = 1680, density = 2f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        AgendaMobileContent(
                            snapshot = emptySnapshot(weekStart),
                            today = today,
                            selectedDateIso = today.toIso(),
                            mobileMode = AgendaMobileMode.Day,
                            onMobileModeChange = {},
                            spaces = emptyList(),
                            activeSpace = null,
                            defaultAccent = AccentColor.Coral,
                            callbacks = callbacks(
                                onJumpToDate = { jumped.add(it) },
                                onResetToday = { resetCount += 1 },
                            ),
                            nowMillis = today.toLocalEpochMillis(14, 0),
                        )
                    }
                }
            }.use { scene ->
                scene.settle()

                // 1. Tapping "Sem. 50" opens the calendar navigator dialog
                scene.clickText("Sem. 50")
                assertTrue(scene.popupTexts.any { it.first == "Décembre 2026" })

                // 2. Tapping week number "51" jumps straight to Monday Dec 14, 2026
                scene.clickPopupText("51")
                assertEquals(listOf(AgendaDate(2026, 12, 14)), jumped)
                assertTrue(scene.popupCount == 0)

                // 3. Reopen, switch to Months view, pick March, then pick day 15
                scene.clickText("Sem. 50")
                scene.clickPopupText("Décembre 2026")
                assertTrue(scene.popupTexts.any { it.first == "2026" })
                scene.clickPopupText("Mars")
                assertTrue(scene.popupTexts.any { it.first == "Mars 2026" })
                scene.clickPopupText("15")
                assertEquals(AgendaDate(2026, 3, 15), jumped.last())
                assertTrue(scene.popupCount == 0)

                // 4. Reopen and tap the Today shortcut
                scene.clickText("Sem. 50")
                val todayButton = scene.popupTexts.first { it.first.startsWith("Aujourd’hui") }
                scene.clickAt(todayButton.second.center.x, todayButton.second.center.y)
                scene.settle()
                assertEquals(1, resetCount)
                assertTrue(scene.popupCount == 0)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun weekModeDecluttersTaskActionsPinnedEmptyStateAndZeroDayCounts() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 20) // Dim 20
            val weekStart = today.weekStartMonday() // Lun 14 déc. 2026 (Sem. 51)
            val monday = weekStart
            val saturday = weekStart.plusDays(5)

            fun eventOn(date: AgendaDate, id: String, title: String, hour: Int) = AgendaCalendarEventView(
                event = AgendaCalendarEventCacheEntity(
                    accountEmail = "perso@example.com",
                    calendarId = "primary",
                    eventId = id,
                    spaceId = 1L,
                    title = title,
                    startEpochMs = date.toLocalEpochMillis(hour, 0),
                    endEpochMs = date.toLocalEpochMillis(hour + 1, 0),
                    allDay = false,
                    colorHex = "#6ab04c",
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )

            val nonUrgentTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-cni",
                    spaceId = 1L,
                    title = "Carte d'identité renouvellement",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    priority = false,
                    subtasksJson = AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask(id = "s1", title = "Pré-demande ANTS", done = true),
                            AgendaSubtask(id = "s2", title = "Photos d'identité", done = false),
                            AgendaSubtask(id = "s3", title = "Timbre fiscal", done = false),
                            AgendaSubtask(id = "s4", title = "Dépôt mairie", done = false),
                            AgendaSubtask(id = "s5", title = "Retrait", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val urgentTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "t-urgent",
                    spaceId = 1L,
                    title = "Envoyer dossier urgent",
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    priority = true,
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val saturdayDayTasks = listOf(
                AgendaTaskView(
                    task = AgendaTaskEntity(uuid = "dt-1", spaceId = 1L, title = "Photos d'identité", dueDateIso = saturday.toIso()),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
                AgendaTaskView(
                    task = AgendaTaskEntity(uuid = "dt-2", spaceId = 1L, title = "Timbre fiscal", dueDateIso = saturday.toIso()),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            )

            val snapshot = AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekStart.isoWeekKey(),
                templates = emptyList(),
                magnetInstancesByDay = emptyMap(),
                dayTasksByDay = mapOf(saturday.toIso() to saturdayDayTasks),
                pinnedNotes = emptyList(),
                eventsByDay = mapOf(
                    monday.toIso() to listOf(
                        eventOn(monday, "ev-1", "Point 1", 9),
                        eventOn(monday, "ev-2", "Point 2", 14),
                    ),
                    saturday.toIso() to listOf(
                        eventOn(saturday, "ev-3", "Mairie", 10),
                    ),
                ),
                boardTodoTasks = listOf(nonUrgentTask, urgentTask),
            )

            TestScene(width = 780, height = 2200, density = 2f) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        AgendaMobileContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            mobileMode = AgendaMobileMode.Week,
                            onMobileModeChange = {},
                            spaces = emptyList(),
                            activeSpace = null,
                            defaultAccent = AccentColor.Coral,
                            callbacks = callbacks(),
                            nowMillis = today.toLocalEpochMillis(13, 0),
                        )
                    }
                }
            }.use { scene ->
                scene.settle()

                // Collapsed mobile cards hide the permanent pencil button and keep the options menu
                assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_edit_t-cni" })
                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_options_t-cni" })
                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_urgent_badge_t-urgent" })
                assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "agenda_board_urgent_badge_t-cni" })

                // Subtask percentage pill stays intact (1 / 5 = 20%)
                val allTexts = scene.texts.map { it.first }
                assertTrue(allTexts.any { it.contains("20%") }, "Expected 20% pill in $allTexts")

                // Empty pinned notes stays compact without the helper sentence
                assertTrue(allTexts.contains("Notes épinglées"))
                assertTrue(allTexts.contains("+ Épingler"))
                assertFalse(allTexts.any { it.contains("Épingler une note utile") })

                // 7-day overview omits zero counts and uses proper plurals + dash for empty days
                assertTrue(allTexts.contains("2 RDV"), "Expected '2 RDV' in $allTexts")
                assertTrue(allTexts.contains("1 RDV · 2 tâches"), "Expected '1 RDV · 2 tâches' in $allTexts")
                assertTrue(allTexts.contains("—"), "Expected '—' for empty day in $allTexts")
                assertFalse(allTexts.any { it.contains("0 tâche") || it.contains("0 magnet") })

                // Underline tabs switch cleanly between À faire and Attente
                scene.clickText("Attente")
                val waitingTexts = scene.texts.map { it.first }
                assertFalse(waitingTexts.contains("Carte d'identité renouvellement"))
                assertTrue(waitingTexts.contains("Aucune tâche"))

                scene.clickText("À faire")
                val todoTextsAgain = scene.texts.map { it.first }
                assertTrue(todoTextsAgain.contains("Carte d'identité renouvellement"))
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun quickMagnetPillClickPlacesMagnetInMobileDayMode() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val today = AgendaDate(2026, 12, 10)
            val weekStart = today.weekStartMonday()
            val placed = mutableListOf<Pair<String, String>>()
            val snapshot = emptySnapshot(weekStart).copy(
                templates = listOf(AgendaMagnetTemplateEntity("t-sport", 1L, "Sport", "run", "Green", 0)),
            )

            TestScene(width = 780, height = 1680, density = 2f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        AgendaMobileContent(
                            snapshot = snapshot,
                            today = today,
                            selectedDateIso = today.toIso(),
                            mobileMode = AgendaMobileMode.Day,
                            onMobileModeChange = {},
                            spaces = emptyList(),
                            activeSpace = null,
                            defaultAccent = AccentColor.Coral,
                            callbacks = AgendaUiCallbacks(
                                onClose = {},
                                onShiftWeek = {},
                                onResetToday = {},
                                onJumpToDate = {},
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
                                onPlaceMagnet = { uuid, iso -> placed += uuid to iso },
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
                            nowMillis = today.toLocalEpochMillis(13, 0),
                        )
                    }
                }
            }.use { scene ->
                scene.settle()
                scene.clickText("Sport")
                assertEquals(listOf("t-sport" to today.toIso()), placed)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun notePickerSemanticRankerCancellationDoesNotDropOrCorruptSubsequentRanking() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val notes = listOf(
                AgendaLinkableNote(1L, "note-1", 1L, "Billets Lisbonne"),
                AgendaLinkableNote(2L, "note-2", 1L, "Plan produit Q4"),
            )
            var contextQuery by mutableStateOf("lisbonne")
            val firstStarted = CompletableDeferred<Unit>()
            val firstCancelled = CompletableDeferred<Unit>()

            TestScene(width = 1040, height = 960, density = 2f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    AgendaNotePickerDialog(
                        notes = notes,
                        contextQuery = contextQuery,
                        semanticRanker = { query, _, _, _, _, _, _ ->
                            if (query == "lisbonne") {
                                firstStarted.complete(Unit)
                                try {
                                    CompletableDeferred<Unit>().await()
                                } finally {
                                    firstCancelled.complete(Unit)
                                }
                            }
                            AgendaSemanticScores(noteScores = mapOf("note-2" to 0.91f))
                        },
                        onDismiss = {},
                        onPick = {},
                    )
                }
            }.use { scene ->
                val deadline = System.currentTimeMillis() + 5_000
                while (!firstStarted.isCompleted && System.currentTimeMillis() < deadline) {
                    scene.renderFrame()
                    Thread.sleep(10)
                }
                assertTrue(firstStarted.isCompleted, "First semantic ranker call should start")

                contextQuery = "produit"
                scene.settle()
                assertTrue(firstCancelled.isCompleted, "Cancelled ranker must propagate CancellationException")
                assertTrue(scene.texts.any { it.first == "Suggérés" }, "Subsequent ranking should render Suggérés section")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
