package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaMagnetInstanceView
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.data.agenda.AgendaPinnedNoteView
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardTaskDialog
import com.melanoxy.noteelus.ui.screens.agenda.AgendaDesktopContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaMobileContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders Light & Dark previews of the B1 Desktop (5+2, List) and Mobile Agenda screens into
 * `docs/design/agenda/`.
 * Run with `NOTEELUS_CAPTURE_AGENDA=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.ui.agenda.AgendaPreviewCaptureTest"`.
 */
class AgendaPreviewCaptureTest {

    private fun outDir(): File {
        val cwd = File(".").canonicalFile
        val root = if (cwd.name == "composeApp") cwd.parentFile else cwd
        return File(root, "docs/design/agenda").apply { mkdirs() }
    }

    private fun sampleSpaces(): List<SpaceEntity> = listOf(
        SpaceEntity(id = 1L, name = "Personnel", accentColor = AccentColor.Coral),
        SpaceEntity(id = 2L, name = "Travail", accentColor = AccentColor.Blue),
    )

    private fun sampleSnapshot(): Pair<AgendaDate, AgendaWeekSnapshot> {
        val weekStart = AgendaDate(2026, 12, 7)
        val today = AgendaDate(2026, 12, 10)
        val tSport = AgendaMagnetTemplateEntity("t-sport", 1L, "Sport", "run", "Green", 0)
        val tCart = AgendaMagnetTemplateEntity("t-cart", 1L, "Courses", "cart", "Gold", 1)
        val tHome = AgendaMagnetTemplateEntity("t-home", 1L, "Télétravail", "home", "Blue", 2)
        val tHeart = AgendaMagnetTemplateEntity("t-heart", 1L, "Médecin", "heart", "Coral", 3)
        val tLaundry = AgendaMagnetTemplateEntity("t-laundry", 1L, "Lessive", "droplet", "Violet", 4)
        val tResto = AgendaMagnetTemplateEntity("t-resto", 1L, "Resto", "utensils", "Coral", 5)
        val tFocus = AgendaMagnetTemplateEntity("t-focus", 1L, "Focus", "target", "Blue", 6)
        val tChores = AgendaMagnetTemplateEntity("t-chores", 1L, "Ménage", "sparkles", "Grey", 7)
        val templates = listOf(tSport, tCart, tHome, tHeart, tLaundry, tResto, tFocus, tChores)

        fun ev(id: String, d: AgendaDate, sh: Int, sm: Int, eh: Int, em: Int, title: String, note: String? = null) =
            AgendaCalendarEventView(
                event = AgendaCalendarEventCacheEntity(
                    accountEmail = "perso@example.com",
                    calendarId = "primary",
                    eventId = id,
                    spaceId = 1L,
                    title = title,
                    startEpochMs = d.toLocalEpochMillis(sh, sm),
                    endEpochMs = d.toLocalEpochMillis(eh, em),
                    colorHex = "#ff876f",
                ),
                linkedNoteId = if (note != null) 1L else null,
                linkedNoteTitle = note,
            )

        fun task(id: String, dateIso: String?, weekIso: String?, title: String, done: Boolean = false, priority: Boolean = false, note: String? = null) =
            AgendaTaskView(
                task = AgendaTaskEntity(id, 1L, dateIso, weekIso, title, done, priority),
                linkedNoteId = if (note != null) 1L else null,
                linkedNoteTitle = note,
            )

        fun mag(id: String, tmpl: AgendaMagnetTemplateEntity, dateIso: String, detail: String = "", done: Boolean = false, rec: Int = 0) =
            AgendaMagnetInstanceView(
                instance = AgendaMagnetInstanceEntity(id, 1L, tmpl.uuid, dateIso, detail, done, rec),
                template = tmpl,
            )

        val snapshot = AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = weekStart.isoWeekKey(),
            templates = templates,
            magnetInstancesByDay = mapOf(
                "2026-12-07" to listOf(mag("m1", tHome, "2026-12-07", done = true), mag("m2", tSport, "2026-12-07", "19h", done = true)),
                "2026-12-08" to listOf(mag("m3", tLaundry, "2026-12-08", done = true)),
                "2026-12-09" to listOf(mag("m4", tCart, "2026-12-09", "Drive")),
                "2026-12-10" to listOf(mag("m5", tSport, "2026-12-10", "18h · Escalade", rec = 8)),
                "2026-12-11" to listOf(mag("m6", tResto, "2026-12-11", "20h")),
                "2026-12-12" to listOf(mag("m7", tChores, "2026-12-12")),
            ),
            dayTasksByDay = mapOf(
                "2026-12-07" to listOf(task("tk1", "2026-12-07", "2026-W50", "Sortir recyclage", done = true)),
                "2026-12-09" to listOf(task("tk2", "2026-12-09", "2026-W50", "Compléter liste avant samedi", note = "Courses")),
                "2026-12-10" to listOf(task("tk3", "2026-12-10", "2026-W50", "Préparer sac escalade", priority = true)),
                "2026-12-11" to listOf(task("tk4", "2026-12-11", "2026-W50", "Appeler maman")),
            ),
            weeklyTasks = listOf(
                task("wt1", null, "2026-W50", "Renouveler carte médiathèque"),
                task("wt2", null, "2026-W50", "Trier papiers assurance", done = true),
            ),
            rolloverOpenTasks = listOf(
                task("ro1", "2026-12-03", "2026-W49", "Prendre RDV contrôle technique"),
            ),
            rolloverDismissed = false,
            weeklyGoal = "Garder le rythme sport (3×) et boucle de menus simple",
            pinnedNotes = listOf(
                AgendaPinnedNoteView(AgendaPinnedNoteEntity("p1", 1L, "n1"), 1L, "Courses", false),
                AgendaPinnedNoteView(AgendaPinnedNoteEntity("p2", 1L, "n2"), 2L, "Menus de la semaine", false),
            ),
            dayNotesByDay = mapOf(
                "2026-12-10" to listOf(
                    AgendaPinnedNoteView(
                        AgendaPinnedNoteEntity("dn1", 1L, "n3", dateIso = "2026-12-10"),
                        3L,
                        "Compte-rendu réunion",
                        false,
                    )
                ),
                "2026-12-12" to listOf(
                    AgendaPinnedNoteView(
                        AgendaPinnedNoteEntity("dn2", 1L, "n1", dateIso = "2026-12-12"),
                        1L,
                        "Liste marché",
                        false,
                    )
                ),
            ),
            eventsByDay = mapOf(
                "2026-12-07" to listOf(ev("e1", AgendaDate(2026, 12, 7), 9, 30, 10, 15, "Point hebdo")),
                "2026-12-08" to listOf(ev("e2", AgendaDate(2026, 12, 8), 18, 15, 19, 0, "Kiné genou")),
                "2026-12-10" to listOf(ev("e3", AgendaDate(2026, 12, 10), 12, 30, 13, 30, "Déjeuner avec Camille")),
                "2026-12-12" to listOf(ev("e4", AgendaDate(2026, 12, 12), 10, 30, 12, 0, "Marché quartier", "Courses")),
            ),
        )
        return today to snapshot
    }

    private fun noopCallbacks() = AgendaUiCallbacks(
        onClose = {}, onShiftWeek = {}, onResetToday = {}, onSelectDay = {},
        onSetDesktopViewMode = {}, onToggleStripOpen = {},
        onSyncCalendar = {}, onOpenCalendarSettings = {}, onOpenNewEvent = {},
        onEditEvent = {}, onOpenAddDayTask = {}, onOpenAddWeeklyTask = {},
        onToggleTaskDone = {}, onToggleTaskPriority = {}, onLinkNoteToTask = {},
        onUnlinkNoteFromTask = {}, onDeleteTask = {}, onPlaceMagnet = { _, _ -> },
        onToggleMagnetDone = {}, onEditMagnetDetail = {}, onToggleMagnetRepeat = {},
        onPromoteMagnetToEvent = {}, onDeleteMagnetInstance = {}, onOpenMagnetManager = {},
        onEditWeeklyGoal = {}, onRolloverPreviousWeek = {}, onDismissRollover = {},
        onOpenPinNotePicker = {}, onUnpinNote = {}, onOpenNote = {},
    )

    @Test
    fun renderLightAndDarkAgendaPreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_AGENDA") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val spaces = sampleSpaces()
            val (today, snapshot) = sampleSnapshot()
            val previewNowMillis = today.toLocalEpochMillis(14, 25)
            val callbacks = noopCallbacks()
            val dir = if (writeToDisk) outDir() else null

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                // Desktop Colonnes 7j (1280x800dp at 2x)
                TestScene(width = 2560, height = 1600, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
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
                                isCalendarConnected = true,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-desktop-columns-$suffix.png").writeBytes(bytes) }
                }

                // Desktop Liste (1280x800dp at 2x)
                TestScene(width = 2560, height = 1600, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaDesktopContent(
                                snapshot = snapshot,
                                today = today,
                                selectedDateIso = today.toIso(),
                                viewMode = AgendaDesktopViewMode.List,
                                stripOpen = true,
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                                isCalendarConnected = true,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-desktop-list-$suffix.png").writeBytes(bytes) }
                }

                // Mobile Jour (390x840dp at 2x)
                TestScene(width = 780, height = 1680, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaMobileContent(
                                snapshot = snapshot,
                                today = today,
                                selectedDateIso = today.toIso(),
                                mobileMode = AgendaMobileMode.Day,
                                onMobileModeChange = {},
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-mobile-day-$suffix.png").writeBytes(bytes) }
                }

                // Mobile Date Navigator Dialog open (390x840dp at 2x)
                TestScene(width = 780, height = 1680, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaMobileContent(
                                snapshot = snapshot,
                                today = today,
                                selectedDateIso = AgendaDate(2026, 12, 12).toIso(),
                                mobileMode = AgendaMobileMode.Day,
                                onMobileModeChange = {},
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                                initialDatePickerOpen = true,
                            )
                        }
                    }
                }.use { scene ->
                    repeat(4) {
                        scene.clockMillis += 1_000
                        scene.renderFrame()
                    }
                    val bytes = scene.pngAtTheClock()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-mobile-picker-$suffix.png").writeBytes(bytes) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun renderTaskDialogAndSubtaskPreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_AGENDA") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val previewNowMillis = today.toLocalEpochMillis(14, 25)
            val callbacks = noopCallbacks()
            val dir = if (writeToDisk) outDir() else null

            // Mirror real-world side-by-side scheduled subtask + long multi-line task in day columns
            val subtaskSnapshot = baseSnapshot.copy(
                dayTasksByDay = mapOf(
                    "2026-12-10" to listOf(
                        AgendaTaskView(
                            task = AgendaTaskEntity(
                                uuid = "tk-oauth",
                                spaceId = 1L,
                                dateIso = "2026-12-10",
                                weekIso = "2026-W50",
                                title = "Vérifier validation Branding Google OAuth (Noteelus) + soumettre vidéo démo",
                                done = false,
                                priority = false,
                                boardStatus = AgendaBoardStatus.TODO.wire,
                            ),
                            linkedNoteId = null,
                            linkedNoteTitle = null,
                        ),
                    ),
                ),
                daySubtasksByDay = mapOf(
                    "2026-12-09" to listOf(
                        AgendaScheduledSubtaskView(
                            parentTaskUuid = "tk-id",
                            parentTaskTitle = "Carte d'identité renouvellement",
                            parentTaskPriority = false,
                            parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                            subtaskView = AgendaSubtaskView(
                                subtask = AgendaSubtask("sub-1", "Photos d'identité", done = false, dueDateIso = "2026-12-09"),
                                linkedNoteId = null,
                                linkedNoteTitle = null,
                            ),
                        ),
                    ),
                ),
                eventsByDay = baseSnapshot.eventsByDay + mapOf(
                    "2026-12-09" to listOf(
                        AgendaCalendarEventView(
                            event = AgendaCalendarEventCacheEntity(
                                accountEmail = "perso@example.com",
                                calendarId = "holidays",
                                eventId = "ev-allday-1",
                                spaceId = 1L,
                                title = "Adelaide, Alice",
                                startEpochMs = AgendaDate(2026, 12, 9).toLocalEpochMillis(0, 0),
                                endEpochMs = AgendaDate(2026, 12, 10).toLocalEpochMillis(0, 0),
                                allDay = true,
                                colorHex = "#999999",
                            ),
                            linkedNoteId = null,
                            linkedNoteTitle = null,
                        ),
                    ),
                    "2026-12-11" to listOf(
                        AgendaCalendarEventView(
                            event = AgendaCalendarEventCacheEntity(
                                accountEmail = "perso@example.com",
                                calendarId = "holidays",
                                eventId = "ev-allday-2",
                                spaceId = 1L,
                                title = "Jour de l'an",
                                startEpochMs = AgendaDate(2026, 12, 11).toLocalEpochMillis(0, 0),
                                endEpochMs = AgendaDate(2026, 12, 12).toLocalEpochMillis(0, 0),
                                allDay = true,
                                colorHex = "#34A853",
                            ),
                            linkedNoteId = null,
                            linkedNoteTitle = null,
                        ),
                    ),
                ),
            )

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                // Day columns with scheduled subtask + long task
                TestScene(width = 2560, height = 1600, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaDesktopContent(
                                snapshot = subtaskSnapshot,
                                today = today,
                                selectedDateIso = today.toIso(),
                                viewMode = AgendaDesktopViewMode.Columns,
                                stripOpen = true,
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                syncStatus = AgendaCalendarSyncStatus.Synced(0L),
                                isCalendarConnected = true,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-tasks-subtasks-$suffix.png").writeBytes(bytes) }
                }

                // Restyled AgendaBoardTaskDialog (unfocused + focused)
                TestScene(width = 1040, height = 1360, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaBoardTaskDialog(
                                isEdit = true,
                                today = today,
                                weekDays = today.weekStartMonday().weekDays(),
                                initialTitle = "Vérifier validation Branding Google OAuth (Noteelus) + soumettre vidéo démo",
                                initialPriority = false,
                                initialStatus = AgendaBoardStatus.TODO,
                                initialDueDateIso = "2026-12-10",
                                initialSubtasks = listOf(
                                    AgendaSubtask("s1", "Vérifier écran de consentement", done = true),
                                    AgendaSubtask("s2", "Enregistrer vidéo démo OAuth", done = false, dueDateIso = "2026-12-10"),
                                ),
                                onDismiss = {},
                                onSave = { _, _, _, _, _, _ -> },
                            )
                        }
                    }
                }.use { scene ->
                    repeat(4) {
                        scene.clockMillis += 1_000
                        scene.renderFrame()
                    }
                    val bytesUnfocused = scene.pngAtTheClock()
                    assertTrue(bytesUnfocused.isNotEmpty())
                    dir?.let { File(it, "agenda-dialog-task-$suffix.png").writeBytes(bytesUnfocused) }

                    // Click into the title field so we also capture the focused Swiss Sheet accent ring & halo
                    scene.clickAt(520f, 340f)
                    repeat(3) {
                        scene.clockMillis += 200
                        scene.renderFrame()
                    }
                    val bytesFocused = scene.pngAtTheClock()
                    assertTrue(bytesFocused.isNotEmpty())
                    dir?.let { File(it, "agenda-dialog-task-focused-$suffix.png").writeBytes(bytesFocused) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun renderMobileAgendaComfortablePreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_AGENDA") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val spaces = sampleSpaces()
            val (today, baseSnapshot) = sampleSnapshot()
            val previewNowMillis = today.toLocalEpochMillis(12, 52)
            val callbacks = noopCallbacks()
            val dir = if (writeToDisk) outDir() else null

            val richBoardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "board-id",
                    spaceId = 1L,
                    dateIso = null,
                    weekIso = null,
                    title = "Carte d'identité renouvellement",
                    done = false,
                    priority = false,
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    subtasksJson = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
                        listOf(
                            AgendaSubtask("s1", "Pré-inscription", done = true),
                            AgendaSubtask("s2", "Photos d'identité", done = false, dueDateIso = today.toIso()),
                            AgendaSubtask("s3", "Imprimer justificatif domicile", done = false, linkedNoteUuid = "n-id"),
                            AgendaSubtask("s4", "RDV Mairie St Cloud", done = false, linkedEventCalendarId = "primary", linkedEventId = "ev-mairie", linkedEventTitle = "Mairie de Saint-Cloud"),
                            AgendaSubtask("s5", "Récupérer carte ?", done = false),
                        )
                    ),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
                resolvedSubtaskNotesByUuid = mapOf(
                    "n-id" to com.melanoxy.noteelus.data.agenda.AgendaResolvedNoteInfo(10L, "Renouvellement carte d'identitée"),
                ),
                resolvedSubtaskEventsById = mapOf(
                    "primary|ev-mairie" to com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo(
                        calendarId = "primary",
                        eventId = "ev-mairie",
                        title = "Mairie de Saint-Cloud",
                        dateIso = today.toIso(),
                        colorHex = "#4F9D54",
                    ),
                ),
            )
            val longBoardTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "board-oauth",
                    spaceId = 1L,
                    dateIso = null,
                    weekIso = null,
                    title = "Vérifier validation Branding Google OAuth (Noteelus) + soumettre vidéo démo",
                    done = false,
                    priority = false,
                    boardStatus = AgendaBoardStatus.TODO.wire,
                    dueDateIso = today.plusDays(1).toIso(),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val waitingTask = AgendaTaskView(
                task = AgendaTaskEntity(
                    uuid = "board-wait",
                    spaceId = 1L,
                    dateIso = null,
                    weekIso = null,
                    title = "Attente retour mairie",
                    done = false,
                    priority = false,
                    boardStatus = AgendaBoardStatus.WAITING.wire,
                    dueDateIso = today.plusDays(2).toIso(),
                ),
                linkedNoteId = null,
                linkedNoteTitle = null,
            )
            val mobileSnapshot = baseSnapshot.copy(
                boardTodoTasks = listOf(richBoardTask, longBoardTask),
                boardWaitingTasks = listOf(waitingTask),
                daySubtasksByDay = mapOf(
                    today.toIso() to listOf(
                        AgendaScheduledSubtaskView(
                            parentTaskUuid = "board-id",
                            parentTaskTitle = "Carte d'identité renouvellement",
                            parentTaskPriority = false,
                            parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                            subtaskView = AgendaSubtaskView(
                                subtask = AgendaSubtask("s2", "Photos d'identité", done = false, dueDateIso = today.toIso()),
                                linkedNoteId = null,
                                linkedNoteTitle = null,
                            ),
                        )
                    ),
                ),
            )

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                // Mobile Semaine (390x844dp at 2x)
                TestScene(width = 780, height = 1688, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaMobileContent(
                                snapshot = mobileSnapshot,
                                today = today,
                                selectedDateIso = today.toIso(),
                                mobileMode = AgendaMobileMode.Week,
                                onMobileModeChange = {},
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-mobile-week-$suffix.png").writeBytes(bytes) }
                }

                // Mobile Jour (390x844dp at 2x)
                TestScene(width = 780, height = 1688, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            AgendaMobileContent(
                                snapshot = mobileSnapshot,
                                today = today,
                                selectedDateIso = today.toIso(),
                                mobileMode = AgendaMobileMode.Day,
                                onMobileModeChange = {},
                                spaces = spaces,
                                activeSpace = spaces.first(),
                                defaultAccent = AccentColor.Coral,
                                callbacks = callbacks,
                                nowMillis = previewNowMillis,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-mobile-day-comfort-$suffix.png").writeBytes(bytes) }
                }

                // Desktop Board collapsed card with next undone subtask (900x240dp at 2x)
                TestScene(width = 1800, height = 480, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            com.melanoxy.noteelus.ui.screens.agenda.AgendaBoardPanel(
                                snapshot = mobileSnapshot,
                                today = today,
                                stripOpen = true,
                                boardHeightDp = 240f,
                                onBoardHeightChange = {},
                                hoveredDropStatus = null,
                                onColumnCoordinatesKnown = { _, _ -> },
                                onTaskDragStart = { _, _, _ -> },
                                onTaskDragMove = { _, _ -> },
                                onTaskDragEnd = {},
                                onTaskDragCancel = {},
                                callbacks = callbacks,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    assertTrue(bytes.isNotEmpty())
                    dir?.let { File(it, "agenda-board-next-subtask-$suffix.png").writeBytes(bytes) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
