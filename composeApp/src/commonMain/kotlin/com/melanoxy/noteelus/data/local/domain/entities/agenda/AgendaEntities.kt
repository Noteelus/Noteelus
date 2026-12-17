package com.melanoxy.noteelus.data.local.domain.entities.agenda

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

const val AGENDA_MAGNET_TEMPLATE_TABLE = "agenda_magnet_template"
const val AGENDA_MAGNET_INSTANCE_TABLE = "agenda_magnet_instance"
const val AGENDA_TASK_TABLE = "agenda_task"
const val AGENDA_WEEK_META_TABLE = "agenda_week_meta"
const val AGENDA_PINNED_NOTE_TABLE = "agenda_pinned_note"
const val AGENDA_CALENDAR_EVENT_CACHE_TABLE = "agenda_calendar_event_cache"
const val AGENDA_EVENT_NOTE_LINK_TABLE = "agenda_event_note_link"
const val AGENDA_GOOGLE_TASK_SYNC_TABLE = "agenda_google_task_sync"

@Entity(
    tableName = AGENDA_MAGNET_TEMPLATE_TABLE,
    indices = [Index(value = ["spaceId"])],
)
data class AgendaMagnetTemplateEntity(
    @PrimaryKey val uuid: String,
    val spaceId: Long,
    val label: String,
    val iconKey: String,
    val color: String,
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val defaultRecurrenceMask: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = AGENDA_MAGNET_INSTANCE_TABLE,
    indices = [
        Index(value = ["spaceId"]),
        Index(value = ["spaceId", "dateIso"]),
    ],
)
data class AgendaMagnetInstanceEntity(
    @PrimaryKey val uuid: String,
    val spaceId: Long,
    val templateUuid: String,
    val dateIso: String,
    @ColumnInfo(defaultValue = "")
    val detail: String = "",
    @ColumnInfo(defaultValue = "0")
    val done: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val recurrenceMask: Int = 0,
    val promotedGoogleEventId: String? = null,
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

enum class AgendaBoardStatus(val wire: String) {
    TODO("TODO"),
    WAITING("WAITING"),
    DONE("DONE");

    companion object {
        fun fromWire(value: String?): AgendaBoardStatus? = entries.firstOrNull { it.wire == value }
    }
}

@Serializable
data class AgendaSubtask(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val dueDateIso: String? = null,
    val linkedNoteUuid: String? = null,
    val linkedAttachmentName: String? = null,
    val linkedAttachmentLabel: String? = null,
    val linkedEventCalendarId: String? = null,
    val linkedEventId: String? = null,
    val linkedEventTitle: String? = null,
    val linkedTaskUuid: String? = null,
    val linkedTaskTitle: String? = null,
    val remindersEnabled: Boolean = false,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

object AgendaSubtaskCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Decodes all subtasks including soft-deleted tombstones (for Drive merge & mutation preservation). */
    fun decodeRaw(raw: String?): List<AgendaSubtask> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(AgendaSubtask.serializer()), raw) }
            .getOrDefault(emptyList())
            .filter { it.id.isNotBlank() && (it.deletedAt != null || it.title.isNotBlank()) }
    }

    /** Decodes active (non-deleted) subtasks for UI, Calendar, Reminders, and Google Tasks sync. */
    fun decode(raw: String?): List<AgendaSubtask> =
        decodeRaw(raw).filter { it.deletedAt == null && it.title.isNotBlank() }

    fun encode(items: List<AgendaSubtask>, pruneTombstonesBeforeMs: Long? = null): String? {
        val cleaned = items.mapNotNull { item ->
            if (item.deletedAt != null) {
                if (pruneTombstonesBeforeMs != null && item.deletedAt < pruneTombstonesBeforeMs) {
                    null
                } else {
                    item.copy(title = item.title.trim())
                }
            } else {
                val trimmed = item.title.trim()
                if (trimmed.isEmpty()) {
                    null
                } else {
                    val cleanAttachmentName = item.linkedAttachmentName?.trim()?.takeIf { it.isNotEmpty() }
                    val cleanEventId = item.linkedEventId?.trim()?.takeIf { it.isNotEmpty() }
                    val cleanEventCalendarId = if (cleanEventId != null) {
                        item.linkedEventCalendarId?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    val cleanTaskUuid = item.linkedTaskUuid?.trim()?.takeIf { it.isNotEmpty() }
                    item.copy(
                        title = trimmed,
                        dueDateIso = item.dueDateIso?.trim()?.takeIf { it.isNotEmpty() },
                        linkedNoteUuid = item.linkedNoteUuid?.trim()?.takeIf { it.isNotEmpty() },
                        linkedAttachmentName = cleanAttachmentName,
                        linkedAttachmentLabel = if (cleanAttachmentName != null) {
                            item.linkedAttachmentLabel?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        },
                        linkedEventCalendarId = cleanEventCalendarId,
                        linkedEventId = cleanEventId,
                        linkedEventTitle = if (cleanEventId != null) {
                            item.linkedEventTitle?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        },
                        linkedTaskUuid = cleanTaskUuid,
                        linkedTaskTitle = if (cleanTaskUuid != null) {
                            item.linkedTaskTitle?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        if (cleaned.isEmpty()) return null
        return json.encodeToString(ListSerializer(AgendaSubtask.serializer()), cleaned)
    }

    /**
     * Merges two subtask JSON blobs per subtask ID using Last-Write-Wins (`updatedAt`, tombstone wins ties),
     * preserving concurrent additions/edits made on two devices without dropping either device's changes.
     */
    fun mergeSubtasksJson(
        localRaw: String?,
        remoteRaw: String?,
        localParentUpdatedAt: Long,
        remoteParentUpdatedAt: Long,
    ): String? {
        if (localRaw == remoteRaw) return localRaw
        if (localRaw.isNullOrBlank()) return remoteRaw
        if (remoteRaw.isNullOrBlank()) return localRaw
        val localItems = decodeRaw(localRaw)
        val remoteItems = decodeRaw(remoteRaw)
        if (localItems.isEmpty() && remoteItems.isEmpty()) return null

        val remoteIsNewer = remoteParentUpdatedAt > localParentUpdatedAt
        val primary = if (remoteIsNewer) remoteItems else localItems
        val secondary = if (remoteIsNewer) localItems else remoteItems

        val localById = localItems.associateBy { it.id }
        val remoteById = remoteItems.associateBy { it.id }

        val orderedIds = LinkedHashSet<String>(primary.size + secondary.size)
        for (item in primary) orderedIds.add(item.id)
        for (item in secondary) orderedIds.add(item.id)

        val merged = ArrayList<AgendaSubtask>(orderedIds.size)
        for (id in orderedIds) {
            val loc = localById[id]
            val rem = remoteById[id]
            val winner = when {
                loc == null -> rem!!
                rem == null -> loc
                else -> {
                    val locTime = loc.updatedAt.takeIf { it > 0L } ?: localParentUpdatedAt
                    val remTime = rem.updatedAt.takeIf { it > 0L } ?: remoteParentUpdatedAt
                    val takeRemote = when {
                        remTime > locTime -> true
                        remTime < locTime -> false
                        rem.deletedAt != null && loc.deletedAt == null -> true
                        loc.deletedAt != null && rem.deletedAt == null -> false
                        else -> remoteIsNewer
                    }
                    if (takeRemote) rem else loc
                }
            }
            merged += winner
        }
        return encode(merged)
    }

    fun completionPercent(items: List<AgendaSubtask>): Int? {
        if (items.isEmpty()) return null
        val doneCount = items.count { it.done }
        return ((doneCount * 100f) / items.size).roundToInt().coerceIn(0, 100)
    }

    fun reorderByIds(items: List<AgendaSubtask>, orderedIds: List<String>): List<AgendaSubtask> {
        if (items.size <= 1 || orderedIds.isEmpty()) return items
        val byId = items.associateBy { it.id }
        val seen = HashSet<String>(items.size)
        val result = ArrayList<AgendaSubtask>(items.size)
        for (id in orderedIds) {
            val item = byId[id] ?: continue
            if (seen.add(id)) result += item
        }
        for (item in items) {
            if (seen.add(item.id)) result += item
        }
        return result
    }

    fun reorderByInsertionSlot(
        items: List<AgendaSubtask>,
        subtaskId: String,
        insertionSlot: Int,
    ): List<AgendaSubtask> {
        val fromIndex = items.indexOfFirst { it.id == subtaskId }
        if (fromIndex < 0) return items
        val clampedSlot = insertionSlot.coerceIn(0, items.size)
        if (clampedSlot == fromIndex || clampedSlot == fromIndex + 1) return items
        val targetIndex = if (clampedSlot > fromIndex) clampedSlot - 1 else clampedSlot
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(targetIndex, moved)
        return mutable
    }
}

@Entity(
    tableName = AGENDA_TASK_TABLE,
    indices = [
        Index(value = ["spaceId"]),
        Index(value = ["spaceId", "dateIso"]),
        Index(value = ["spaceId", "weekIso"]),
    ],
)
data class AgendaTaskEntity(
    @PrimaryKey val uuid: String,
    val spaceId: Long,
    val dateIso: String? = null,
    val weekIso: String? = null,
    val title: String,
    @ColumnInfo(defaultValue = "0")
    val done: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val priority: Boolean = false,
    val linkedNoteUuid: String? = null,
    val linkedAttachmentName: String? = null,
    val linkedEventCalendarId: String? = null,
    val linkedEventId: String? = null,
    val linkedTaskUuid: String? = null,
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val boardStatus: String? = null,
    val dueDateIso: String? = null,
    val completedAt: Long? = null,
    val subtasksJson: String? = null,
    @ColumnInfo(defaultValue = "0")
    val remindersEnabled: Boolean = false,
)

@Entity(
    tableName = AGENDA_WEEK_META_TABLE,
    primaryKeys = ["spaceId", "weekIso"],
)
data class AgendaWeekMetaEntity(
    val spaceId: Long,
    val weekIso: String,
    @ColumnInfo(defaultValue = "")
    val goalText: String = "",
    @ColumnInfo(defaultValue = "0")
    val rolloverDismissed: Boolean = false,
    val updatedAt: Long = 0L,
)

@Entity(
    tableName = AGENDA_PINNED_NOTE_TABLE,
    indices = [
        Index(value = ["spaceId"]),
        Index(value = ["spaceId", "dateIso"]),
    ],
)
data class AgendaPinnedNoteEntity(
    @PrimaryKey val uuid: String,
    val spaceId: Long,
    val noteUuid: String,
    val dateIso: String? = null,
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = AGENDA_CALENDAR_EVENT_CACHE_TABLE,
    primaryKeys = ["accountEmail", "calendarId", "eventId"],
    indices = [Index(value = ["spaceId"])],
)
data class AgendaCalendarEventCacheEntity(
    val accountEmail: String,
    val calendarId: String,
    val eventId: String,
    val spaceId: Long,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    @ColumnInfo(defaultValue = "0")
    val allDay: Boolean = false,
    val timeZone: String = "UTC",
    val colorHex: String? = null,
    val location: String? = null,
    val etag: String? = null,
    val dirtyOp: String? = null,
    val updatedAt: Long = 0L,
    val recurrenceRule: String? = null,
    @ColumnInfo(defaultValue = "0")
    val remindersEnabled: Boolean = false,
)

@Entity(
    tableName = AGENDA_EVENT_NOTE_LINK_TABLE,
    indices = [Index(value = ["spaceId"])],
)
data class AgendaEventNoteLinkEntity(
    @PrimaryKey val uuid: String,
    val spaceId: Long,
    val calendarId: String,
    val eventId: String,
    val noteUuid: String,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = AGENDA_GOOGLE_TASK_SYNC_TABLE,
    primaryKeys = ["accountEmail", "localKey"],
    indices = [
        Index(value = ["accountEmail", "googleTaskId"]),
        Index(value = ["spaceId"]),
    ],
)
data class AgendaGoogleTaskSyncEntity(
    val accountEmail: String,
    val localKey: String,
    val spaceId: Long,
    val taskUuid: String,
    val subtaskId: String? = null,
    val taskListId: String = "@default",
    val googleTaskId: String,
    val lastSyncedTitle: String = "",
    val lastSyncedDueIso: String? = null,
    val lastSyncedDone: Boolean = false,
    val lastSyncedLocalUpdatedAt: Long = 0L,
    val lastSyncedRemoteUpdatedAt: Long = 0L,
)
