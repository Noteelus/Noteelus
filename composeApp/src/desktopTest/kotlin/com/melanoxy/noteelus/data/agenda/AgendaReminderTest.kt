package com.melanoxy.noteelus.data.agenda

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class AgendaReminderTest {

    private lateinit var db: NoteeDatabase
    private lateinit var prefs: AgendaPreferences

    private object TestStrings : AgendaReminderStrings {
        override suspend fun stageLabel(stage: AgendaReminderStage): String = when (stage) {
            AgendaReminderStage.DAY_BEFORE -> "Demain"
            AgendaReminderStage.SAME_DAY -> "Aujourd'hui"
        }

        override suspend fun singleTitle(stage: AgendaReminderStage): String = when (stage) {
            AgendaReminderStage.DAY_BEFORE -> "Rappel · Demain"
            AgendaReminderStage.SAME_DAY -> "Rappel · Aujourd'hui"
        }

        override suspend fun batchTitle(count: Int): String = "Noteelus · $count rappels"
        override suspend fun moreCount(remaining: Int): String = "+$remaining autres"
    }

    private class RecordingNotifier : AgendaReminderNotifier {
        val delivered = mutableListOf<Triple<AgendaReminderBatch, String, String>>()
        var lastUpcoming: List<AgendaReminderItem> = emptyList()
        var lastNextTriggerMs: Long? = null
        var cancelCount: Int = 0

        override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
            delivered += Triple(batch, title, body)
        }

        override suspend fun syncScheduled(
            upcoming: List<AgendaReminderItem>,
            nextTriggerEpochMs: Long?,
            titleProvider: suspend (AgendaReminderItem) -> String,
            bodyProvider: suspend (AgendaReminderItem) -> String,
        ) {
            lastUpcoming = upcoming
            lastNextTriggerMs = nextTriggerEpochMs
        }

        override fun cancelScheduled() {
            cancelCount += 1
        }
    }

    @BeforeTest
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder<NoteeDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        prefs = AgendaPreferences(InMemoryDeviceSettings())
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    @Test
    fun taskAndSubtaskTriggerDayBeforeAndSameDayAt0900WithDeduplication() {
        val targetDate = AgendaDate(2026, 12, 18)
        val subDate = AgendaDate(2026, 12, 19)
        val task = AgendaTaskEntity(
            uuid = "t-1",
            spaceId = 1L,
            title = "Carte d'identité",
            dueDateIso = targetDate.toIso(),
            remindersEnabled = true,
            subtasksJson = AgendaSubtaskCodec.encode(
                listOf(AgendaSubtask(id = "s-1", title = "Retirer à la mairie", dueDateIso = subDate.toIso(), remindersEnabled = true))
            ),
        )
        val doneTask = AgendaTaskEntity(
            uuid = "t-done",
            spaceId = 1L,
            title = "Terminée",
            dueDateIso = targetDate.toIso(),
            done = true,
            remindersEnabled = true,
        )
        val legacyOptedOutTask = AgendaTaskEntity(
            uuid = "t-legacy",
            spaceId = 1L,
            title = "Ancienne tâche sans rappel",
            dueDateIso = targetDate.toIso(),
            remindersEnabled = false,
            subtasksJson = AgendaSubtaskCodec.encode(
                listOf(AgendaSubtask(id = "s-legacy", title = "Ancienne sous-tâche", dueDateIso = subDate.toIso(), remindersEnabled = false))
            ),
        )

        // Day before at 08:59 -> nothing due yet, next trigger is 09:00
        val beforeMorning = AgendaDate(2026, 12, 17).toLocalEpochMillis(8, 59)
        val evalBefore = AgendaReminderEngine.evaluate(
            tasks = listOf(task, doneTask, legacyOptedOutTask),
            events = emptyList(),
            nowMs = beforeMorning,
            firedKeys = emptySet(),
        )
        assertTrue(evalBefore.dueNow.isEmpty())
        assertEquals(AgendaDate(2026, 12, 17).toLocalEpochMillis(9, 0), evalBefore.nextTriggerEpochMs)

        // Day before at 09:05 -> ONLY opted-in task DAY_BEFORE is due (legacy task never triggers retroactively)
        val dayBeforeMorning = AgendaDate(2026, 12, 17).toLocalEpochMillis(9, 5)
        val evalDayBefore = AgendaReminderEngine.evaluate(
            tasks = listOf(task, doneTask, legacyOptedOutTask),
            events = emptyList(),
            nowMs = dayBeforeMorning,
            firedKeys = emptySet(),
        )
        assertEquals(1, evalDayBefore.dueNow.size)
        val dayBeforeItem = evalDayBefore.dueNow.single()
        assertEquals(AgendaReminderKind.TASK, dayBeforeItem.kind)
        assertEquals(AgendaReminderStage.DAY_BEFORE, dayBeforeItem.stage)
        assertEquals("Carte d'identité", dayBeforeItem.title)

        // Already fired -> does not re-fire later that day
        val evalAfterFired = AgendaReminderEngine.evaluate(
            tasks = listOf(task),
            events = emptyList(),
            nowMs = AgendaDate(2026, 12, 17).toLocalEpochMillis(15, 0),
            firedKeys = setOf(dayBeforeItem.key),
        )
        assertTrue(evalAfterFired.dueNow.isEmpty())

        // Same day (Dec 18) at 09:05 -> task SAME_DAY AND subtask DAY_BEFORE both due, SAME_DAY sorted first
        val sameDayMorning = targetDate.toLocalEpochMillis(9, 5)
        val evalSameDay = AgendaReminderEngine.evaluate(
            tasks = listOf(task),
            events = emptyList(),
            nowMs = sameDayMorning,
            firedKeys = setOf(dayBeforeItem.key),
        )
        assertEquals(2, evalSameDay.dueNow.size)
        assertEquals(AgendaReminderStage.SAME_DAY, evalSameDay.dueNow[0].stage)
        assertEquals(AgendaReminderKind.TASK, evalSameDay.dueNow[0].kind)
        assertEquals(AgendaReminderStage.DAY_BEFORE, evalSameDay.dueNow[1].stage)
        assertEquals(AgendaReminderKind.SUBTASK, evalSameDay.dueNow[1].kind)
        assertEquals("Retirer à la mairie", evalSameDay.dueNow[1].title)
        assertEquals("Carte d'identité", evalSameDay.dueNow[1].subtitle)

        // Rescheduling the task to a new date produces fresh unfired reminder keys
        val movedTask = task.copy(dueDateIso = AgendaDate(2026, 12, 22).toIso())
        val evalMoved = AgendaReminderEngine.evaluate(
            tasks = listOf(movedTask),
            events = emptyList(),
            nowMs = AgendaDate(2026, 12, 21).toLocalEpochMillis(9, 5),
            firedKeys = setOf(dayBeforeItem.key, evalSameDay.dueNow[0].key),
        )
        assertEquals(1, evalMoved.dueNow.size)
        assertEquals(AgendaReminderStage.DAY_BEFORE, evalMoved.dueNow.single().stage)
        assertEquals("2026-12-22", evalMoved.dueNow.single().dateIso)
    }

    @Test
    fun timedEventTriggersDayBeforeAndSameDayOrOneHourBeforeEarlyEvent() {
        val targetDate = AgendaDate(2026, 12, 18)
        val earlyEvent = AgendaCalendarEventCacheEntity(
            accountEmail = "perso@example.com",
            calendarId = "primary",
            eventId = "ev-early",
            spaceId = 1L,
            title = "Réunion matinale",
            startEpochMs = targetDate.toLocalEpochMillis(8, 0),
            endEpochMs = targetDate.toLocalEpochMillis(8, 45),
            allDay = false,
            remindersEnabled = true,
        )
        val afternoonEvent = AgendaCalendarEventCacheEntity(
            accountEmail = "perso@example.com",
            calendarId = "primary",
            eventId = "ev-pm",
            spaceId = 1L,
            title = "Dentiste",
            startEpochMs = targetDate.toLocalEpochMillis(14, 0),
            endEpochMs = targetDate.toLocalEpochMillis(15, 0),
            allDay = false,
            remindersEnabled = true,
        )
        val pulledLegacyEvent = AgendaCalendarEventCacheEntity(
            accountEmail = "perso@example.com",
            calendarId = "holidays",
            eventId = "ev-saint",
            spaceId = 1L,
            title = "Adelaide, Alice",
            startEpochMs = targetDate.toEpochDay() * 86_400_000L,
            endEpochMs = targetDate.plusDays(1).toEpochDay() * 86_400_000L,
            allDay = true,
            remindersEnabled = false,
        )

        // Same day at 07:05 -> early 08:00 event is already due (1h before), 14:00 event waits until 09:00, legacy event ignored
        val eval0705 = AgendaReminderEngine.evaluate(
            tasks = emptyList(),
            events = listOf(earlyEvent, afternoonEvent, pulledLegacyEvent),
            nowMs = targetDate.toLocalEpochMillis(7, 5),
            firedKeys = emptySet(),
        )
        assertEquals(listOf("Réunion matinale"), eval0705.dueNow.map { it.title })
        assertEquals("08:00", eval0705.dueNow.single().timeLabel)
        assertEquals(targetDate.toLocalEpochMillis(9, 0), eval0705.nextTriggerEpochMs)

        // Same day at 15:30 -> both timed events have already ended, nothing due
        val evalAfter = AgendaReminderEngine.evaluate(
            tasks = emptyList(),
            events = listOf(earlyEvent, afternoonEvent),
            nowMs = targetDate.toLocalEpochMillis(15, 30),
            firedKeys = emptySet(),
        )
        assertTrue(evalAfter.dueNow.isEmpty())
    }

    @Test
    fun reminderServiceRespectsAppLockGroupsSimultaneousAlertsAndNavigates() = runTest {
        val spaceId = db.spaceDao().insertLast(SpaceEntity(name = "Perso"))
        val targetDate = AgendaDate(2026, 12, 18)
        db.agendaDao().upsertTask(
            AgendaTaskEntity(
                uuid = "t-1",
                spaceId = spaceId,
                title = "Envoyer dossier",
                dueDateIso = targetDate.toIso(),
                remindersEnabled = true,
            )
        )
        db.agendaDao().upsertCalendarEvent(
            AgendaCalendarEventCacheEntity(
                accountEmail = "",
                calendarId = "local",
                eventId = "local:1",
                spaceId = spaceId,
                title = "Rendez-vous banque",
                startEpochMs = targetDate.toLocalEpochMillis(11, 0),
                endEpochMs = targetDate.toLocalEpochMillis(12, 0),
                allDay = false,
                remindersEnabled = true,
            )
        )

        var locked = true
        var nowMs = AgendaDate(2026, 12, 17).toLocalEpochMillis(9, 10) // J-1 morning
        val notifier = RecordingNotifier()
        val service = AgendaReminderService(
            agendaDao = db.agendaDao(),
            spaceDao = db.spaceDao(),
            preferences = prefs,
            notifier = notifier,
            scope = backgroundScope,
            isLocked = { locked },
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
            },
            strings = TestStrings,
        )

        // While locked, no reminders fire and keys stay unfired
        assertEquals(0, service.checkNow())
        assertTrue(notifier.delivered.isEmpty())
        assertNull(service.activeBanner.value)

        // Once unlocked, both J-1 reminders fire in one grouped batch
        locked = false
        assertEquals(2, service.checkNow())
        assertEquals(1, notifier.delivered.size)
        val (batch, title, body) = notifier.delivered.single()
        assertEquals("Noteelus · 2 rappels", title)
        assertTrue(body.contains("Rendez-vous banque"))
        assertTrue(body.contains("Envoyer dossier"))
        assertNotNull(service.activeBanner.value)
        assertEquals(targetDate.toLocalEpochMillis(9, 0), notifier.lastNextTriggerMs)

        // Re-checking immediately does not duplicate notifications
        assertEquals(0, service.checkNow())
        assertEquals(1, notifier.delivered.size)

        // Clicking a reminder sets navigation request & invokes window focus hook
        var focused = false
        service.onRequestFocusWindow = { focused = true }
        val eventItem = batch.items.first { it.kind == AgendaReminderKind.EVENT }
        service.requestOpenFromReminder(eventItem)
        assertTrue(focused)
        assertNull(service.activeBanner.value)
        val nav = service.pendingNavigation.value
        assertNotNull(nav)
        assertEquals(targetDate.toIso(), nav.dateIso)
        assertEquals("local:1", nav.eventId)
        service.consumeNavigation(nav.id)
        assertNull(service.pendingNavigation.value)

        // Advance to Jour J morning -> fires SAME_DAY reminders
        nowMs = targetDate.toLocalEpochMillis(9, 5)
        assertEquals(2, service.checkNow())
        assertEquals(2, notifier.delivered.size)

        // Disabling app reminders cancels scheduled background checks
        prefs.setAppRemindersEnabled(false)
        assertEquals(0, service.checkNow())
        assertTrue(notifier.cancelCount >= 1)
    }
}
