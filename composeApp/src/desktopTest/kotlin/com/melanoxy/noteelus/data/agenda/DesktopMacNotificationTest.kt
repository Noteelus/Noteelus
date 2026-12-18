package com.melanoxy.noteelus.data.agenda

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopMacNotificationTest {

    private object TestStrings : AgendaReminderStrings {
        override suspend fun stageLabel(stage: AgendaReminderStage): String = when (stage) {
            AgendaReminderStage.DAY_BEFORE -> "Demain"
            AgendaReminderStage.SAME_DAY -> "Aujourd’hui"
        }

        override suspend fun singleTitle(stage: AgendaReminderStage): String = when (stage) {
            AgendaReminderStage.DAY_BEFORE -> "Rappel · Demain"
            AgendaReminderStage.SAME_DAY -> "Rappel · Aujourd’hui"
        }

        override suspend fun batchTitle(count: Int): String = "Noteelus · $count rappels"
        override suspend fun moreCount(remaining: Int): String = "+$remaining autres"
    }

    private fun sampleItem(
        index: Int,
        stage: AgendaReminderStage = AgendaReminderStage.SAME_DAY,
        timeLabel: String? = null,
        subtitle: String? = null,
        triggerEpochMs: Long = 1_800_000_000_000L,
    ): AgendaReminderItem = AgendaReminderItem(
        key = "k-$index",
        kind = AgendaReminderKind.EVENT,
        stage = stage,
        title = "Rappel $index",
        subtitle = subtitle,
        dateIso = "2026-12-18",
        timeLabel = timeLabel,
        triggerEpochMs = triggerEpochMs,
        expiresEpochMs = triggerEpochMs + 3_600_000L,
        calendarId = "primary",
        eventId = "ev-$index",
        taskUuid = null,
        subtaskId = null,
    )

    @Test
    fun singleItemWithoutSubtitlePlacesStageAndTimeInBody() = runTest {
        val item = sampleItem(1, stage = AgendaReminderStage.SAME_DAY, timeLabel = "14:00", subtitle = null)
        val batch = AgendaReminderBatch(id = 1L, items = listOf(item), createdAtMs = 1_000L)

        val specs = buildMacBatchNotifications(batch, TestStrings)
        assertEquals(1, specs.size)
        val spec = specs.single()
        assertEquals("${MAC_REMINDER_ID_PREFIX}k-1", spec.id)
        assertEquals("Rappel 1", spec.title)
        assertEquals("", spec.subtitle)
        assertEquals("Aujourd’hui · 14:00", spec.body)
        assertEquals(MAC_REMINDER_THREAD_ID, spec.threadId)
        assertTrue(spec.playSound)
    }

    @Test
    fun singleItemWithSubtitlePlacesStageAndTimeInSubtitleAndLocationInBody() = runTest {
        val item = sampleItem(
            2,
            stage = AgendaReminderStage.DAY_BEFORE,
            timeLabel = "09:30",
            subtitle = "Mairie de Lyon",
        )
        val batch = AgendaReminderBatch(id = 2L, items = listOf(item), createdAtMs = 1_000L)

        val specs = buildMacBatchNotifications(batch, TestStrings)
        assertEquals(1, specs.size)
        val spec = specs.single()
        assertEquals("Rappel 2", spec.title)
        assertEquals("Demain · 09:30", spec.subtitle)
        assertEquals("Mairie de Lyon", spec.body)
        assertTrue(spec.playSound)
    }

    @Test
    fun smallBatchEmitsUpToFourIndividualGroupedNotificationsWithSingleSound() = runTest {
        val items = (1..3).map { idx ->
            sampleItem(idx, stage = AgendaReminderStage.DAY_BEFORE, timeLabel = if (idx == 1) "10:00" else null)
        }
        val batch = AgendaReminderBatch(id = 7L, items = items, createdAtMs = 1_000L)

        val specs = buildMacBatchNotifications(batch, TestStrings)
        assertEquals(3, specs.size)
        assertEquals(listOf(true, false, false), specs.map { it.playSound })
        assertTrue(specs.all { it.threadId == MAC_REMINDER_THREAD_ID })
        assertEquals(
            listOf("${MAC_REMINDER_ID_PREFIX}k-1", "${MAC_REMINDER_ID_PREFIX}k-2", "${MAC_REMINDER_ID_PREFIX}k-3"),
            specs.map { it.id },
        )
        val decodedThird = decodeMacClickPayload(specs[2].payloadJson)
        assertEquals("2026-12-18", decodedThird.dateIso)
        assertEquals("primary", decodedThird.calendarId)
        assertEquals("ev-3", decodedThird.eventId)
    }

    @Test
    fun largeBatchCapsAtThreeIndividualPlusOverflowSummaryCard() = runTest {
        val items = (1..6).map { idx ->
            sampleItem(idx, stage = AgendaReminderStage.SAME_DAY, timeLabel = if (idx == 5) "18:00" else null)
        }
        val batch = AgendaReminderBatch(id = 42L, items = items, createdAtMs = 1_000L)

        val specs = buildMacBatchNotifications(batch, TestStrings)
        assertEquals(4, specs.size)
        assertEquals(listOf(true, false, false, false), specs.map { it.playSound })

        val summary = specs.last()
        assertEquals("${MAC_REMINDER_ID_PREFIX}more.42", summary.id)
        assertEquals("+3 autres", summary.title)
        assertEquals("", summary.subtitle)
        assertEquals(
            "Aujourd’hui · Rappel 4\nAujourd’hui · 18:00 · Rappel 5\nAujourd’hui · Rappel 6",
            summary.body,
        )
        assertEquals("ev-4", decodeMacClickPayload(summary.payloadJson).eventId)
    }

    @Test
    fun scheduledPayloadsFilterImminentItemsAddGraceDeduplicateSoundAndCapAt48() = runTest {
        val nowMs = 1_800_000_000_000L
        val tooSoon = sampleItem(0, triggerEpochMs = nowMs + 4_000L)
        val groupA1 = sampleItem(1, triggerEpochMs = nowMs + 60_000L)
        val groupA2 = sampleItem(2, triggerEpochMs = nowMs + 60_000L)
        val groupB = sampleItem(3, triggerEpochMs = nowMs + 120_000L)
        val extras = (4..60).map { idx ->
            sampleItem(idx, triggerEpochMs = nowMs + (idx * 60_000L))
        }

        val payloads = buildMacScheduledPayloads(
            upcoming = listOf(tooSoon, groupA1, groupA2, groupB) + extras,
            nowMs = nowMs,
            strings = TestStrings,
        )
        assertEquals(MAC_MAX_PENDING_REMINDERS, payloads.size)
        assertEquals("${MAC_REMINDER_ID_PREFIX}k-1", payloads[0].id)
        assertEquals(60.0 + MAC_SCHEDULED_GRACE_SEC, payloads[0].delaySec, 0.001)
        assertTrue(payloads[0].sound)
        assertFalse(payloads[1].sound) // same triggerEpochMs as k-1
        assertTrue(payloads[2].sound) // distinct triggerEpochMs
    }

    @Test
    fun clickPayloadRoundTripAndMalformedJsonSafety() {
        val item = AgendaReminderItem(
            key = "sub:1",
            kind = AgendaReminderKind.SUBTASK,
            stage = AgendaReminderStage.SAME_DAY,
            title = "Passeport",
            subtitle = "Documents",
            dateIso = "2026-12-20",
            timeLabel = null,
            triggerEpochMs = 1_800_000_000_000L,
            expiresEpochMs = 1_800_050_000_000L,
            taskUuid = "task-uuid-9",
            subtaskId = "sub-4",
        )
        val encoded = encodeMacClickPayload(item)
        val decoded = decodeMacClickPayload(encoded)
        assertEquals("2026-12-20", decoded.dateIso)
        assertEquals("task-uuid-9", decoded.taskUuid)
        assertEquals("sub-4", decoded.subtaskId)
        assertNull(decoded.calendarId)
        assertNull(decoded.eventId)

        assertEquals(MacNotificationClickPayload(), decodeMacClickPayload(null))
        assertEquals(MacNotificationClickPayload(), decodeMacClickPayload(""))
        assertEquals(MacNotificationClickPayload(), decodeMacClickPayload("{not-valid-json"))
    }

    @Test
    fun nativeBridgeIsSafeAndUnavailableInUnitTestJvm() {
        assertFalse(MacNotificationNative.isAvailable())
        assertFalse(MacNotificationNative.shouldSuppressDesktopToast())
    }
}
