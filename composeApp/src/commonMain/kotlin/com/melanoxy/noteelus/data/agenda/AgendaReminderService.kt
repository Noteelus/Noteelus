package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.dao.AgendaDao
import com.melanoxy.noteelus.data.local.dao.SpaceDao
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_reminder_batch_title
import noteelus.composeapp.generated.resources.agenda_reminder_more_count
import noteelus.composeapp.generated.resources.agenda_reminder_stage_today
import noteelus.composeapp.generated.resources.agenda_reminder_stage_tomorrow
import noteelus.composeapp.generated.resources.agenda_reminder_title_today
import noteelus.composeapp.generated.resources.agenda_reminder_title_tomorrow
import kotlin.concurrent.Volatile
import kotlin.time.Clock

private const val MAX_LOOP_SLEEP_MS = 15L * 60_000L
private const val MIN_LOOP_SLEEP_MS = 1_000L
private const val BANNER_AUTO_DISMISS_MS = 14_000L
private const val DATA_CHANGE_DEBOUNCE_MS = 1_500L

interface AgendaReminderNotifier {
    suspend fun notify(batch: AgendaReminderBatch, title: String, body: String)

    suspend fun syncScheduled(
        upcoming: List<AgendaReminderItem>,
        nextTriggerEpochMs: Long?,
        titleProvider: suspend (AgendaReminderItem) -> String,
        bodyProvider: suspend (AgendaReminderItem) -> String,
    ) {}

    fun cancelScheduled() {}
}

object NoOpAgendaReminderNotifier : AgendaReminderNotifier {
    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) = Unit
}

interface AgendaReminderStrings {
    suspend fun stageLabel(stage: AgendaReminderStage): String
    suspend fun singleTitle(stage: AgendaReminderStage): String
    suspend fun batchTitle(count: Int): String
    suspend fun moreCount(remaining: Int): String
}

object ResourceAgendaReminderStrings : AgendaReminderStrings {
    override suspend fun stageLabel(stage: AgendaReminderStage): String = when (stage) {
        AgendaReminderStage.DAY_BEFORE -> getString(Res.string.agenda_reminder_stage_tomorrow)
        AgendaReminderStage.SAME_DAY -> getString(Res.string.agenda_reminder_stage_today)
    }

    override suspend fun singleTitle(stage: AgendaReminderStage): String = when (stage) {
        AgendaReminderStage.DAY_BEFORE -> getString(Res.string.agenda_reminder_title_tomorrow)
        AgendaReminderStage.SAME_DAY -> getString(Res.string.agenda_reminder_title_today)
    }

    override suspend fun batchTitle(count: Int): String =
        getString(Res.string.agenda_reminder_batch_title, count)

    override suspend fun moreCount(remaining: Int): String =
        getString(Res.string.agenda_reminder_more_count, remaining)
}

class AgendaReminderService(
    private val agendaDao: AgendaDao,
    private val spaceDao: SpaceDao,
    private val preferences: AgendaPreferences,
    private val notifier: AgendaReminderNotifier,
    private val scope: CoroutineScope,
    private val isLocked: () -> Boolean = { false },
    private val clock: Clock = Clock.System,
    private val strings: AgendaReminderStrings = ResourceAgendaReminderStrings,
) {
    private val evalMutex = Mutex()
    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    private var loopJob: Job? = null
    private var prefObserverJob: Job? = null
    private var debounceJob: Job? = null
    private var bannerDismissJob: Job? = null
    private var batchSeq = 0L
    private var navSeq = 0L

    @Volatile
    private var nextTriggerEpochMs: Long? = null

    /** Desktop sets this hook to restore/focus the main window when a user clicks a floating reminder. */
    @Volatile
    var onRequestFocusWindow: (() -> Unit)? = null

    private val activeBannerFlow = MutableStateFlow<AgendaReminderBatch?>(null)
    val activeBanner: StateFlow<AgendaReminderBatch?> = activeBannerFlow.asStateFlow()

    private val pendingNavigationFlow = MutableStateFlow<AgendaReminderNavRequest?>(null)
    val pendingNavigation: StateFlow<AgendaReminderNavRequest?> = pendingNavigationFlow.asStateFlow()

    fun start() {
        if (loopJob?.isActive == true) return
        prefObserverJob?.cancel()
        prefObserverJob = scope.launch {
            preferences.appRemindersEnabledFlow.drop(1).collect { enabled ->
                if (!enabled) {
                    dismissBanner()
                    runCatching { notifier.cancelScheduled() }
                } else {
                    triggerCheckNow()
                }
            }
        }
        loopJob = scope.launch {
            // Brief initial settle so startup UI & DB migrations finish first
            delay(2_000L)
            while (true) {
                try {
                    checkNow()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
                val now = clock.now().toEpochMilliseconds()
                val nextMs = nextTriggerEpochMs
                val waitMs = if (nextMs != null) {
                    (nextMs - now + 250L).coerceIn(MIN_LOOP_SLEEP_MS, MAX_LOOP_SLEEP_MS)
                } else {
                    MAX_LOOP_SLEEP_MS
                }
                withTimeoutOrNull(waitMs) {
                    wakeChannel.receive()
                }
            }
        }
    }

    fun stop() {
        debounceJob?.cancel()
        bannerDismissJob?.cancel()
        prefObserverJob?.cancel()
        loopJob?.cancel()
        loopJob = null
    }

    fun notifyDataChanged() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DATA_CHANGE_DEBOUNCE_MS)
            wakeChannel.trySend(Unit)
        }
    }

    fun triggerCheckNow() {
        wakeChannel.trySend(Unit)
    }

    fun dismissBanner() {
        bannerDismissJob?.cancel()
        bannerDismissJob = null
        activeBannerFlow.value = null
    }

    fun requestOpenFromReminder(item: AgendaReminderItem) {
        dismissBanner()
        pendingNavigationFlow.value = AgendaReminderNavRequest(
            id = ++navSeq,
            dateIso = item.dateIso,
            calendarId = item.calendarId,
            eventId = item.eventId,
            taskUuid = item.taskUuid,
            subtaskId = item.subtaskId,
        )
        onRequestFocusWindow?.invoke()
    }

    fun requestOpenFromBatch(batch: AgendaReminderBatch) {
        val first = batch.items.firstOrNull() ?: return
        requestOpenFromReminder(first)
    }

    fun requestOpenFromExternal(
        dateIso: String,
        calendarId: String? = null,
        eventId: String? = null,
        taskUuid: String? = null,
        subtaskId: String? = null,
    ) {
        if (AgendaDate.parse(dateIso) == null) return
        dismissBanner()
        pendingNavigationFlow.value = AgendaReminderNavRequest(
            id = ++navSeq,
            dateIso = dateIso,
            calendarId = calendarId?.takeIf { it.isNotBlank() },
            eventId = eventId?.takeIf { it.isNotBlank() },
            taskUuid = taskUuid?.takeIf { it.isNotBlank() },
            subtaskId = subtaskId?.takeIf { it.isNotBlank() },
        )
        onRequestFocusWindow?.invoke()
    }

    fun consumeNavigation(requestId: Long) {
        if (pendingNavigationFlow.value?.id == requestId) {
            pendingNavigationFlow.value = null
        }
    }

    suspend fun checkNow(): Int = evalMutex.withLock {
        if (!preferences.appRemindersEnabledFlow.value) {
            nextTriggerEpochMs = null
            runCatching { notifier.cancelScheduled() }
            return@withLock 0
        }
        if (isLocked()) {
            return@withLock 0
        }

        val liveSpaces = spaceDao.liveSpaces().filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) {
            nextTriggerEpochMs = null
            runCatching { notifier.cancelScheduled() }
            return@withLock 0
        }
        val spaceIds = liveSpaces.map { it.id }
        val tasks = buildList {
            for (sid in spaceIds) {
                addAll(agendaDao.allActiveTasksForSpace(sid))
            }
        }
        val events = agendaDao.activeCalendarEventsForSpaces(spaceIds)

        val nowMs = clock.now().toEpochMilliseconds()
        val today = AgendaDate.fromEpochMillisToLocalDateTime(nowMs).date
        val firedKeys = preferences.firedReminderKeys(today.toEpochDay())
        val evaluation = AgendaReminderEngine.evaluate(
            tasks = tasks,
            events = events,
            nowMs = nowMs,
            firedKeys = firedKeys,
            today = today,
        )
        nextTriggerEpochMs = evaluation.nextTriggerEpochMs

        if (evaluation.dueNow.isNotEmpty()) {
            preferences.markReminderKeysFired(evaluation.dueNow.map { it.key }, today.toEpochDay())
            val batch = AgendaReminderBatch(
                id = ++batchSeq,
                items = evaluation.dueNow,
                createdAtMs = nowMs,
            )
            showBanner(batch)
            val (title, body) = formatBatchMessage(batch)
            runCatching { notifier.notify(batch, title, body) }
        }

        runCatching {
            notifier.syncScheduled(
                upcoming = evaluation.upcoming,
                nextTriggerEpochMs = evaluation.nextTriggerEpochMs,
                titleProvider = { item -> strings.singleTitle(item.stage) },
                bodyProvider = { item -> formatItemSummary(item) },
            )
        }
        evaluation.dueNow.size
    }

    private fun showBanner(batch: AgendaReminderBatch) {
        activeBannerFlow.value = batch
        bannerDismissJob?.cancel()
        bannerDismissJob = scope.launch {
            delay(BANNER_AUTO_DISMISS_MS)
            if (activeBannerFlow.value?.id == batch.id) {
                activeBannerFlow.value = null
            }
        }
    }

    private suspend fun formatBatchMessage(batch: AgendaReminderBatch): Pair<String, String> {
        val items = batch.items
        if (items.size == 1) {
            val item = items.first()
            return strings.singleTitle(item.stage) to formatItemSummary(item)
        }
        val title = strings.batchTitle(items.size)
        val preview = items.take(3).map { item ->
            val stage = strings.stageLabel(item.stage)
            "$stage · ${formatItemSummary(item)}"
        }
        val extra = items.size - preview.size
        val lines = if (extra > 0) preview + strings.moreCount(extra) else preview
        return title to lines.joinToString("\n")
    }

    internal fun formatItemSummary(item: AgendaReminderItem): String {
        val prefix = item.timeLabel?.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
        val suffix = item.subtitle?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
        return "$prefix${item.title}$suffix"
    }
}
