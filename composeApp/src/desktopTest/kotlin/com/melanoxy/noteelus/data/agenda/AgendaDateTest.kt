package com.melanoxy.noteelus.data.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaDateTest {

    @Test
    fun epochDayAndParseRoundTripAcrossLeapYears() {
        val dates = listOf(
            AgendaDate(2024, 2, 29),
            AgendaDate(2025, 1, 1),
            AgendaDate(2026, 12, 12),
            AgendaDate(2026, 12, 31),
        )
        for (date in dates) {
            val epoch = date.toEpochDay()
            assertEquals(date, AgendaDate.fromEpochDay(epoch))
            assertEquals(date, AgendaDate.parse(date.toIso()))
        }
        assertNull(AgendaDate.parse("2025-02-29"))
        assertNull(AgendaDate.parse("invalid"))
    }

    @Test
    fun isoWeekNumbersAndMondayStartAreExact() {
        // Saturday 2026-12-12 belongs to ISO week 2026-W50 (Mon 2026-12-07 .. Sun 2026-12-13)
        val sat = AgendaDate(2026, 12, 12)
        assertEquals(6, sat.dayOfWeek)
        assertEquals(AgendaDate(2026, 12, 7), sat.weekStartMonday())
        assertEquals(50, sat.weekNumber())
        assertEquals("2026-W50", sat.isoWeekKey())
        assertEquals(7, sat.weekDays().size)
        assertEquals(AgendaDate(2026, 12, 13), sat.weekDays().last())

        // 2027-01-01 is Friday, belongs to 2026-W53
        val jan1_2027 = AgendaDate(2027, 1, 1)
        assertEquals(5, jan1_2027.dayOfWeek)
        assertEquals("2026-W53", jan1_2027.isoWeekKey())
    }

    @Test
    fun rfc3339RoundTripHandlesZAndOffsets() {
        val zMs = AgendaDate.parseRfc3339EpochMillis("2026-12-10T14:30:00Z")
        assertNotNull(zMs)
        assertEquals("2026-12-10T14:30:00Z", AgendaDate.formatRfc3339Utc(zMs))

        val offsetMs = AgendaDate.parseRfc3339EpochMillis("2026-12-10T15:30:00+01:00")
        assertEquals(zMs, offsetMs)
        assertTrue(AgendaDate.parseRfc3339EpochMillis("bad") == null)
    }
}
