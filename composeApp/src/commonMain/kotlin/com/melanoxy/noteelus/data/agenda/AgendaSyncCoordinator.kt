package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.dao.SpaceDao
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Single sequential orchestrator for all Agenda synchronization (Drive, Google Calendar, Google Tasks).
 *
 * Guarantees strict causal ordering under one mutex:
 *   1. Drive Pull & Merge (`agenda.json`)
 *   2. Google Calendar Sync (events + shadow task reminders, only syncing reminders when Drive pull succeeded)
 *   3. Google Tasks Sync (only when Drive pull succeeded so stale local state never clobbers another device)
 *   4. Single final Drive Push if step 2 or 3 modified local tasks, event links, or Google Task mappings
 *   5. Notify [AgendaReminderService] once with the converged local database
 */
class AgendaSyncCoordinator(
    private val driveSync: AgendaDriveSyncService?,
    private val calendarSync: AgendaCalendarSyncService?,
    private val tasksSync: AgendaGoogleTasksSyncService?,
    private val spaceDao: SpaceDao,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val syncLog: AgendaSyncLog? = null,
    private val onAgendaConverged: () -> Unit = {},
    private val debounceMillis: Long = 2_000L,
) {
    private val coordinatorMutex = Mutex()
    private var scheduledJob: Job? = null

    /** Debounced full pipeline triggered after local Agenda mutations (tasks, subtasks, magnets, links). */
    fun scheduleSync() {
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            delay(debounceMillis)
            try {
                val spaces = spaceDao.liveSpaces().filterNot { it.isLanSpace }
                if (spaces.isEmpty()) return@launch
                syncPipeline(
                    spaces = spaces,
                    centerDate = AgendaDate.today(clock),
                    forceFullRefresh = false,
                    includeCalendarEvents = false,
                    includeTaskReminders = true,
                    includeTasks = true,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                syncLog?.record(
                    AgendaSyncPhase.COORDINATOR,
                    AgendaSyncOutcomeKind.ERROR,
                    "scheduled sync failed: ${e::class.simpleName}: ${e.message.orEmpty()}",
                )
            }
        }
    }

    /** Immediate sequential sync (Agenda screen open, manual refresh, calendar selection change, OAuth connect). */
    suspend fun syncNow(
        spaces: List<SpaceEntity>,
        centerDate: AgendaDate = AgendaDate.today(clock),
        forceFullRefresh: Boolean = false,
        includeCalendar: Boolean = true,
        includeTasks: Boolean = true,
    ) {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return
        syncPipeline(
            spaces = liveSpaces,
            centerDate = centerDate,
            forceFullRefresh = forceFullRefresh,
            includeCalendarEvents = includeCalendar,
            includeTaskReminders = includeCalendar,
            includeTasks = includeTasks,
        )
    }

    /** Drive-only pull/push invoked at the end of general Noteelus Drive sync. */
    suspend fun syncDriveOnly() = coordinatorMutex.withLock {
        val outcome = driveSync?.syncAllAccounts() ?: return@withLock
        if (outcome.localChanged) {
            onAgendaConverged()
        }
    }

    private suspend fun syncPipeline(
        spaces: List<SpaceEntity>,
        centerDate: AgendaDate,
        forceFullRefresh: Boolean,
        includeCalendarEvents: Boolean,
        includeTaskReminders: Boolean,
        includeTasks: Boolean,
    ) = coordinatorMutex.withLock {
        // Step 1: Pull latest agenda.json from Google Drive before any remote Calendar/Tasks mutations.
        val drivePull = driveSync?.syncAllAccounts() ?: AgendaDriveSyncOutcome()
        val canRunRemoteTaskMutations = !drivePull.skippedOrFailed
        if (!canRunRemoteTaskMutations) {
            syncLog?.record(
                AgendaSyncPhase.COORDINATOR,
                AgendaSyncOutcomeKind.SKIP,
                "Drive pull skipped/failed; skipping remote task & reminder mutations",
            )
        }

        var localAgendaDirtyForDrive = false
        var localChanged = drivePull.localChanged

        // Step 2: Calendar sync (events + shadow task reminders gated on fresh Drive state)
        if (calendarSync != null) {
            if (includeCalendarEvents) {
                val calOutcome = calendarSync.syncForSpaces(
                    spaces = spaces,
                    centerDate = centerDate,
                    forceFullRefresh = forceFullRefresh,
                    syncTaskReminders = includeTaskReminders && canRunRemoteTaskMutations,
                )
                if (calOutcome.migratedReferences) localAgendaDirtyForDrive = true
                localChanged = true
            } else if (includeTaskReminders && canRunRemoteTaskMutations) {
                calendarSync.syncTaskRemindersForSpaces(spaces)
            }
        }

        // Step 3: Google Tasks sync (strictly after Drive pull succeeded)
        if (tasksSync != null && includeTasks && canRunRemoteTaskMutations) {
            val tasksOutcome = tasksSync.syncForSpaces(spaces)
            if (tasksOutcome.localChanged || tasksOutcome.mappingsChanged) {
                localAgendaDirtyForDrive = true
            }
            if (tasksOutcome.localChanged) {
                localChanged = true
            }
        }

        // Step 4: Single final Drive push if Calendar/Tasks updated tasks, event links, or mappings
        if (localAgendaDirtyForDrive && driveSync != null) {
            val finalDrive = driveSync.syncAllAccounts()
            if (finalDrive.localChanged) localChanged = true
        }

        // Step 5: Refresh reminder engine once with converged state
        if (localChanged) {
            onAgendaConverged()
        }
    }
}
