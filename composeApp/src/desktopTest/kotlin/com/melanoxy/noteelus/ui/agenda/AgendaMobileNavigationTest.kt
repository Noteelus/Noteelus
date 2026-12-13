package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.agenda.AgendaMobileContent
import com.melanoxy.noteelus.ui.screens.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
