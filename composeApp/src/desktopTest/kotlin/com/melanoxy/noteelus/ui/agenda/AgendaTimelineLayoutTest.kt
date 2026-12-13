package com.melanoxy.noteelus.ui.agenda

import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.ui.screens.agenda.buildCalendarMonthGrid
import com.melanoxy.noteelus.ui.screens.agenda.layoutDayTimelineEvents
import com.melanoxy.noteelus.ui.screens.agenda.stepCalendarMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AgendaTimelineLayoutTest {

    private val day = AgendaDate(2026, 12, 10)

    private fun timedEvent(id: String, sh: Int, sm: Int, eh: Int, em: Int): AgendaCalendarEventView =
        AgendaCalendarEventView(
            event = AgendaCalendarEventCacheEntity(
                accountEmail = "perso@example.com",
                calendarId = "primary",
                eventId = id,
                spaceId = 1L,
                title = id,
                startEpochMs = day.toLocalEpochMillis(sh, sm),
                endEpochMs = day.toLocalEpochMillis(eh, em),
            ),
            linkedNoteId = null,
            linkedNoteTitle = null,
        )

    private fun allDayEvent(id: String): AgendaCalendarEventView =
        AgendaCalendarEventView(
            event = AgendaCalendarEventCacheEntity(
                accountEmail = "perso@example.com",
                calendarId = "primary",
                eventId = id,
                spaceId = 1L,
                title = id,
                startEpochMs = day.toEpochDay() * 86_400_000L,
                endEpochMs = day.plusDays(1).toEpochDay() * 86_400_000L,
                allDay = true,
            ),
            linkedNoteId = null,
            linkedNoteTitle = null,
        )

    @Test
    fun emptyDayUsesDefault8To21Hours() {
        val layout = layoutDayTimelineEvents(day, emptyList())
        assertEquals(8, layout.startHour)
        assertEquals(21, layout.endHour)
        assertEquals(0, layout.placedEvents.size)
        assertEquals(0, layout.allDayEvents.size)
    }

    @Test
    fun earlyAndLateEventsExpandDayRangeAndKeepAllDaySeparate() {
        val events = listOf(
            allDayEvent("holiday"),
            timedEvent("early", 6, 30, 7, 15),
            timedEvent("late", 21, 30, 22, 15),
        )
        val layout = layoutDayTimelineEvents(day, events)
        assertEquals(listOf("holiday"), layout.allDayEvents.map { it.event.eventId })
        assertEquals(6, layout.startHour)
        assertEquals(23, layout.endHour)
        assertEquals(2, layout.placedEvents.size)
    }

    @Test
    fun overlappingEventsShareClusterColumnsWhileIsolatedEventUsesFullWidth() {
        val events = listOf(
            timedEvent("a", 9, 0, 10, 30),
            timedEvent("b", 9, 30, 11, 0),
            timedEvent("c", 14, 0, 15, 0),
        )
        val layout = layoutDayTimelineEvents(day, events)
        val byId = layout.placedEvents.associateBy { it.eventView.event.eventId }

        assertEquals(2, byId.getValue("a").columnCount)
        assertEquals(0, byId.getValue("a").columnIndex)
        assertEquals(2, byId.getValue("b").columnCount)
        assertEquals(1, byId.getValue("b").columnIndex)
        assertEquals(1, byId.getValue("c").columnCount)
        assertEquals(0, byId.getValue("c").columnIndex)
    }

    @Test
    fun includeHourExpandsVisibleRangeOnlyWhenNeeded() {
        val lateNow = layoutDayTimelineEvents(day, emptyList(), includeHour = 22)
        assertEquals(8, lateNow.startHour)
        assertEquals(23, lateNow.endHour)

        val earlyNow = layoutDayTimelineEvents(day, emptyList(), includeHour = 6)
        assertEquals(6, earlyNow.startHour)
        assertEquals(21, earlyNow.endHour)

        val daytimeNow = layoutDayTimelineEvents(day, emptyList(), includeHour = 14)
        assertEquals(8, daytimeNow.startHour)
        assertEquals(21, daytimeNow.endHour)
    }

    @Test
    fun calendarMonthGridCoversFullSixWeeksIncludingLeapDay() {
        val dec2026 = buildCalendarMonthGrid(2026, 12)
        assertEquals(6, dec2026.size)
        assertTrue(dec2026.all { it.size == 7 })
        // Dec 1, 2026 is Tuesday -> grid starts Monday Nov 30, 2026
        assertEquals(AgendaDate(2026, 11, 30), dec2026.first().first())
        val allDecDays = dec2026.flatten()
        assertTrue(AgendaDate(2026, 12, 1) in allDecDays)
        assertTrue(AgendaDate(2026, 12, 31) in allDecDays)

        val feb2024 = buildCalendarMonthGrid(2024, 2)
        val allFeb2024Days = feb2024.flatten()
        assertTrue(AgendaDate(2024, 2, 29) in allFeb2024Days)
    }

    @Test
    fun stepCalendarMonthWrapsYearsAndClampsAtMinimum() {
        assertEquals(2027 to 1, stepCalendarMonth(2026, 12, 1))
        assertEquals(2025 to 12, stepCalendarMonth(2026, 1, -1))
        assertEquals(2026 to 6, stepCalendarMonth(2026, 12, -6))
        assertEquals(1900 to 1, stepCalendarMonth(1900, 1, -1))
    }
}
