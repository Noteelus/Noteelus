package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity

internal const val DEFAULT_REMINDER_HOUR = 9
internal const val DEFAULT_REMINDER_MINUTE = 0
private const val ONE_MINUTE_MS = 60_000L
private const val ONE_HOUR_MS = 3_600_000L
private const val ONE_DAY_MS = 86_400_000L
private const val UPCOMING_HORIZON_DAYS = 7

enum class AgendaReminderStage(val wire: String) {
    DAY_BEFORE("day_before"),
    SAME_DAY("same_day"),
}

enum class AgendaReminderKind {
    EVENT,
    TASK,
    SUBTASK,
}

data class AgendaReminderItem(
    val key: String,
    val kind: AgendaReminderKind,
    val stage: AgendaReminderStage,
    val title: String,
    val subtitle: String? = null,
    val dateIso: String,
    val timeLabel: String? = null,
    val triggerEpochMs: Long,
    val expiresEpochMs: Long,
    val accentHex: String? = null,
    val calendarId: String? = null,
    val eventId: String? = null,
    val taskUuid: String? = null,
    val subtaskId: String? = null,
)

data class AgendaReminderEvaluation(
    val dueNow: List<AgendaReminderItem>,
    val upcoming: List<AgendaReminderItem>,
    val nextTriggerEpochMs: Long?,
)

data class AgendaReminderBatch(
    val id: Long,
    val items: List<AgendaReminderItem>,
    val createdAtMs: Long,
)

data class AgendaReminderNavRequest(
    val id: Long,
    val dateIso: String,
    val calendarId: String? = null,
    val eventId: String? = null,
    val taskUuid: String? = null,
    val subtaskId: String? = null,
)

/**
 * Pure reminder schedule evaluator for Noteelus Agenda.
 * Every active scheduled task, scheduled subtask, and calendar event produces two reminder stages:
 * - [AgendaReminderStage.DAY_BEFORE]: 09:00 local time the day before (expires at midnight on target day).
 * - [AgendaReminderStage.SAME_DAY]:
 *   - Tasks, subtasks, and all-day events: 09:00 local time on the target day (expires at next midnight).
 *   - Timed events: min(09:00 local time, 1 hour before start) clamped to target day's 00:00 (expires at event end).
 */
object AgendaReminderEngine {

    fun evaluate(
        tasks: List<AgendaTaskEntity>,
        events: List<AgendaCalendarEventCacheEntity>,
        nowMs: Long,
        firedKeys: Set<String>,
        today: AgendaDate = AgendaDate.fromEpochMillisToLocalDateTime(nowMs).date,
    ): AgendaReminderEvaluation {
        val maxTargetDate = today.plusDays(UPCOMING_HORIZON_DAYS + 1)
        val candidates = mutableListOf<AgendaReminderItem>()

        // 1. Active tasks and scheduled subtasks with reminders explicitly opted-in (never retroactive)
        for (task in tasks) {
            if (task.deletedAt != null || task.done || task.boardStatus == AgendaBoardStatus.DONE.wire) continue
            val cleanTitle = task.title.trim()

            if (task.remindersEnabled) {
                val targetDateIso = task.dueDateIso?.takeIf { it.isNotBlank() }
                    ?: task.dateIso?.takeIf { it.isNotBlank() }
                val targetDate = AgendaDate.parse(targetDateIso)
                if (targetDate != null && targetDate >= today && targetDate <= maxTargetDate && cleanTitle.isNotEmpty()) {
                    val iso = targetDate.toIso()
                    addDayBeforeAndSameDayAllDay(
                        target = candidates,
                        keyPrefix = "task:${task.uuid}|$iso",
                        kind = AgendaReminderKind.TASK,
                        title = cleanTitle,
                        subtitle = null,
                        targetDate = targetDate,
                        taskUuid = task.uuid,
                    )
                }
            }

            val subtasks = AgendaSubtaskCodec.decode(task.subtasksJson)
            for (sub in subtasks) {
                if (sub.done || !sub.remindersEnabled) continue
                val subDate = AgendaDate.parse(sub.dueDateIso) ?: continue
                if (subDate < today || subDate > maxTargetDate) continue
                val subTitle = sub.title.trim()
                if (subTitle.isEmpty()) continue
                val subIso = subDate.toIso()
                addDayBeforeAndSameDayAllDay(
                    target = candidates,
                    keyPrefix = "sub:${task.uuid}|${sub.id}|$subIso",
                    kind = AgendaReminderKind.SUBTASK,
                    title = subTitle,
                    subtitle = cleanTitle.takeIf { it.isNotEmpty() },
                    targetDate = subDate,
                    taskUuid = task.uuid,
                    subtaskId = sub.id,
                )
            }
        }

        // 2. Active calendar events with reminders explicitly opted-in (never retroactive for externally pulled events)
        val liveEvents = events.filter { it.dirtyOp != "DELETE" && it.remindersEnabled }
        val expandedPrefixes = buildSet {
            for (ev in liveEvents) {
                val idx = ev.eventId.indexOf('_')
                if (idx > 0) add("${ev.accountEmail.lowercase()}|${ev.calendarId}|${ev.eventId.substring(0, idx)}")
            }
        }
        val seenEventOccurrenceKeys = HashSet<String>()

        fun considerEventOccurrence(ev: AgendaCalendarEventCacheEntity, targetDate: AgendaDate) {
            if (targetDate < today || targetDate > maxTargetDate) return
            val title = ev.title.trim()
            if (title.isEmpty()) return
            val iso = targetDate.toIso()
            val dedup = "${ev.accountEmail.lowercase()}|${ev.calendarId}|${ev.eventId}|$iso"
            if (!seenEventOccurrenceKeys.add(dedup)) return

            val timeLabel = if (ev.allDay) null else AgendaDate.startTimeShort(ev.startEpochMs, allDay = false)
            val subtitle = ev.location?.trim()?.takeIf { it.isNotEmpty() }

            // DAY_BEFORE: 09:00 local time on targetDate - 1, valid until targetDate 00:00
            val dayBeforeTrigger = targetDate.minusDays(1).toLocalEpochMillis(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
            val dayStartMs = targetDate.toLocalEpochMillis(0, 0)
            candidates += AgendaReminderItem(
                key = "ev:$dedup|${AgendaReminderStage.DAY_BEFORE.wire}",
                kind = AgendaReminderKind.EVENT,
                stage = AgendaReminderStage.DAY_BEFORE,
                title = title,
                subtitle = subtitle,
                dateIso = iso,
                timeLabel = timeLabel,
                triggerEpochMs = dayBeforeTrigger,
                expiresEpochMs = dayStartMs,
                accentHex = ev.colorHex,
                calendarId = ev.calendarId,
                eventId = ev.eventId,
            )

            // SAME_DAY
            val sameDayTrigger: Long
            val sameDayExpires: Long
            if (ev.allDay) {
                sameDayTrigger = targetDate.toLocalEpochMillis(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
                sameDayExpires = targetDate.plusDays(1).toLocalEpochMillis(0, 0)
            } else {
                val morningMs = targetDate.toLocalEpochMillis(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
                val oneHourBeforeMs = ev.startEpochMs - ONE_HOUR_MS
                sameDayTrigger = minOf(morningMs, oneHourBeforeMs).coerceAtLeast(dayStartMs)
                sameDayExpires = maxOf(ev.endEpochMs, ev.startEpochMs + ONE_MINUTE_MS)
            }
            candidates += AgendaReminderItem(
                key = "ev:$dedup|${AgendaReminderStage.SAME_DAY.wire}",
                kind = AgendaReminderKind.EVENT,
                stage = AgendaReminderStage.SAME_DAY,
                title = title,
                subtitle = subtitle,
                dateIso = iso,
                timeLabel = timeLabel,
                triggerEpochMs = sameDayTrigger,
                expiresEpochMs = sameDayExpires,
                accentHex = ev.colorHex,
                calendarId = ev.calendarId,
                eventId = ev.eventId,
            )
        }

        for (ev in liveEvents) {
            val masterKey = "${ev.accountEmail.lowercase()}|${ev.calendarId}|${ev.eventId}"
            if (masterKey in expandedPrefixes && !ev.recurrenceRule.isNullOrBlank()) continue
            if (ev.accountEmail.isEmpty() && !ev.recurrenceRule.isNullOrBlank()) {
                for (offset in 0..(UPCOMING_HORIZON_DAYS + 1)) {
                    val day = today.plusDays(offset)
                    val occ = localRecurringOccurrenceOnDay(ev, day) ?: continue
                    considerEventOccurrence(occ, day)
                }
            } else {
                val targetDate = if (ev.allDay) {
                    AgendaDate.fromEpochDay(ev.startEpochMs / ONE_DAY_MS)
                } else {
                    AgendaDate.fromEpochMillisToLocalDateTime(ev.startEpochMs).date
                }
                considerEventOccurrence(ev, targetDate)
            }
        }

        val upcomingLimitMs = nowMs + UPCOMING_HORIZON_DAYS * ONE_DAY_MS
        val dueNow = mutableListOf<AgendaReminderItem>()
        val upcoming = mutableListOf<AgendaReminderItem>()
        for (item in candidates) {
            if (item.key in firedKeys) continue
            if (nowMs >= item.triggerEpochMs && nowMs < item.expiresEpochMs) {
                dueNow += item
            } else if (item.triggerEpochMs > nowMs && item.triggerEpochMs <= upcomingLimitMs) {
                upcoming += item
            }
        }

        dueNow.sortWith(
            compareBy<AgendaReminderItem>(
                { if (it.stage == AgendaReminderStage.SAME_DAY) 0 else 1 },
                { it.triggerEpochMs },
                { it.kind.ordinal },
                { it.title.lowercase() },
            )
        )
        upcoming.sortWith(
            compareBy<AgendaReminderItem>(
                { it.triggerEpochMs },
                { if (it.stage == AgendaReminderStage.SAME_DAY) 0 else 1 },
                { it.title.lowercase() },
            )
        )
        return AgendaReminderEvaluation(
            dueNow = dueNow,
            upcoming = upcoming,
            nextTriggerEpochMs = upcoming.firstOrNull()?.triggerEpochMs,
        )
    }

    private fun addDayBeforeAndSameDayAllDay(
        target: MutableList<AgendaReminderItem>,
        keyPrefix: String,
        kind: AgendaReminderKind,
        title: String,
        subtitle: String?,
        targetDate: AgendaDate,
        taskUuid: String,
        subtaskId: String? = null,
    ) {
        val iso = targetDate.toIso()
        val dayStartMs = targetDate.toLocalEpochMillis(0, 0)
        val dayBeforeTrigger = targetDate.minusDays(1).toLocalEpochMillis(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
        target += AgendaReminderItem(
            key = "$keyPrefix|${AgendaReminderStage.DAY_BEFORE.wire}",
            kind = kind,
            stage = AgendaReminderStage.DAY_BEFORE,
            title = title,
            subtitle = subtitle,
            dateIso = iso,
            triggerEpochMs = dayBeforeTrigger,
            expiresEpochMs = dayStartMs,
            taskUuid = taskUuid,
            subtaskId = subtaskId,
        )
        val sameDayTrigger = targetDate.toLocalEpochMillis(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
        val nextDayStartMs = targetDate.plusDays(1).toLocalEpochMillis(0, 0)
        target += AgendaReminderItem(
            key = "$keyPrefix|${AgendaReminderStage.SAME_DAY.wire}",
            kind = kind,
            stage = AgendaReminderStage.SAME_DAY,
            title = title,
            subtitle = subtitle,
            dateIso = iso,
            triggerEpochMs = sameDayTrigger,
            expiresEpochMs = nextDayStartMs,
            taskUuid = taskUuid,
            subtaskId = subtaskId,
        )
    }
}
