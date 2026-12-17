package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_CALENDAR_EVENT_CACHE_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_EVENT_NOTE_LINK_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_GOOGLE_TASK_SYNC_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_MAGNET_INSTANCE_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_MAGNET_TEMPLATE_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_PINNED_NOTE_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_TASK_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AGENDA_WEEK_META_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaWeekMetaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AgendaDao {

    // ---- Magnet Templates ----
    @Query("SELECT * FROM $AGENDA_MAGNET_TEMPLATE_TABLE WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL ORDER BY position, updatedAt")
    fun observeTemplates(spaceIds: List<Long>): Flow<List<AgendaMagnetTemplateEntity>>

    @Query("SELECT * FROM $AGENDA_MAGNET_TEMPLATE_TABLE WHERE spaceId = :spaceId")
    suspend fun allTemplatesForSpace(spaceId: Long): List<AgendaMagnetTemplateEntity>

    @Query("SELECT COUNT(*) FROM $AGENDA_MAGNET_TEMPLATE_TABLE WHERE spaceId = :spaceId")
    suspend fun templateCountForSpace(spaceId: Long): Int

    @Query("SELECT * FROM $AGENDA_MAGNET_TEMPLATE_TABLE WHERE uuid = :uuid")
    suspend fun templateByUuid(uuid: String): AgendaMagnetTemplateEntity?

    @Upsert
    suspend fun upsertTemplate(template: AgendaMagnetTemplateEntity)

    @Upsert
    suspend fun upsertTemplates(templates: List<AgendaMagnetTemplateEntity>)

    @Query("DELETE FROM $AGENDA_MAGNET_TEMPLATE_TABLE WHERE spaceId = :spaceId AND deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeDeletedTemplates(spaceId: Long, cutoffMs: Long)

    // ---- Magnet Instances ----
    @Query(
        "SELECT * FROM $AGENDA_MAGNET_INSTANCE_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND dateIso >= :startIso AND dateIso <= :endIso " +
            "ORDER BY dateIso, position, updatedAt"
    )
    fun observeMagnetInstancesInRange(spaceIds: List<Long>, startIso: String, endIso: String): Flow<List<AgendaMagnetInstanceEntity>>

    @Query("SELECT * FROM $AGENDA_MAGNET_INSTANCE_TABLE WHERE spaceId = :spaceId")
    suspend fun allMagnetInstancesForSpace(spaceId: Long): List<AgendaMagnetInstanceEntity>

    @Query("SELECT * FROM $AGENDA_MAGNET_INSTANCE_TABLE WHERE uuid = :uuid")
    suspend fun magnetInstanceByUuid(uuid: String): AgendaMagnetInstanceEntity?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $AGENDA_MAGNET_INSTANCE_TABLE WHERE spaceId = :spaceId AND dateIso = :dateIso")
    suspend fun nextMagnetInstancePosition(spaceId: Long, dateIso: String): Int

    @Upsert
    suspend fun upsertMagnetInstance(instance: AgendaMagnetInstanceEntity)

    @Upsert
    suspend fun upsertMagnetInstances(instances: List<AgendaMagnetInstanceEntity>)

    @Query("DELETE FROM $AGENDA_MAGNET_INSTANCE_TABLE WHERE spaceId = :spaceId AND deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeDeletedMagnetInstances(spaceId: Long, cutoffMs: Long)

    // ---- Agenda Tasks ----
    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND dateIso IS NOT NULL AND dateIso >= :startIso AND dateIso <= :endIso " +
            "ORDER BY dateIso, done, priority DESC, position, updatedAt"
    )
    fun observeDayTasksInRange(spaceIds: List<Long>, startIso: String, endIso: String): Flow<List<AgendaTaskEntity>>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND dateIso IS NULL AND weekIso = :weekIso " +
            "ORDER BY done, priority DESC, position, updatedAt"
    )
    fun observeWeeklyTasks(spaceIds: List<Long>, weekIso: String): Flow<List<AgendaTaskEntity>>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND (boardStatus IS NOT NULL OR dateIso IS NULL) " +
            "ORDER BY priority DESC, position, updatedAt"
    )
    fun observeBoardTasks(spaceIds: List<Long>): Flow<List<AgendaTaskEntity>>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL " +
            "AND (boardStatus = 'DONE' OR (dateIso IS NULL AND done = 1))"
    )
    suspend fun activeDoneBoardTasks(spaceIds: List<Long>): List<AgendaTaskEntity>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND done = 0 " +
            "AND ((dateIso IS NOT NULL AND dateIso >= :prevStartIso AND dateIso <= :prevEndIso) " +
            "OR (dateIso IS NULL AND weekIso = :prevWeekIso)) " +
            "ORDER BY priority DESC, position, updatedAt"
    )
    fun observeOpenTasksInWeek(
        spaceIds: List<Long>,
        prevStartIso: String,
        prevEndIso: String,
        prevWeekIso: String,
    ): Flow<List<AgendaTaskEntity>>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND done = 0 " +
            "AND ((dateIso IS NOT NULL AND dateIso >= :prevStartIso AND dateIso <= :prevEndIso) " +
            "OR (dateIso IS NULL AND weekIso = :prevWeekIso))"
    )
    suspend fun openTasksInWeek(
        spaceIds: List<Long>,
        prevStartIso: String,
        prevEndIso: String,
        prevWeekIso: String,
    ): List<AgendaTaskEntity>

    @Query("SELECT * FROM $AGENDA_TASK_TABLE WHERE spaceId = :spaceId")
    suspend fun allTasksForSpace(spaceId: Long): List<AgendaTaskEntity>

    @Query("SELECT * FROM $AGENDA_TASK_TABLE WHERE spaceId = :spaceId AND deletedAt IS NULL")
    suspend fun allActiveTasksForSpace(spaceId: Long): List<AgendaTaskEntity>

    @Query(
        "SELECT * FROM $AGENDA_TASK_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL " +
            "ORDER BY done, priority DESC, updatedAt DESC"
    )
    fun observeAllActiveTasks(spaceIds: List<Long>): Flow<List<AgendaTaskEntity>>

    @Query("SELECT * FROM $AGENDA_TASK_TABLE WHERE uuid = :uuid")
    suspend fun taskByUuid(uuid: String): AgendaTaskEntity?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $AGENDA_TASK_TABLE WHERE spaceId = :spaceId")
    suspend fun nextTaskPosition(spaceId: Long): Int

    @Upsert
    suspend fun upsertTask(task: AgendaTaskEntity)

    @Upsert
    suspend fun upsertTasks(tasks: List<AgendaTaskEntity>)

    @Query("DELETE FROM $AGENDA_TASK_TABLE WHERE spaceId = :spaceId AND deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeDeletedTasks(spaceId: Long, cutoffMs: Long)

    // ---- Week Meta ----
    @Query("SELECT * FROM $AGENDA_WEEK_META_TABLE WHERE spaceId IN (:spaceIds) AND weekIso = :weekIso")
    fun observeWeekMeta(spaceIds: List<Long>, weekIso: String): Flow<List<AgendaWeekMetaEntity>>

    @Query("SELECT * FROM $AGENDA_WEEK_META_TABLE WHERE spaceId = :spaceId AND weekIso = :weekIso")
    suspend fun weekMeta(spaceId: Long, weekIso: String): AgendaWeekMetaEntity?

    @Query("SELECT * FROM $AGENDA_WEEK_META_TABLE WHERE spaceId = :spaceId")
    suspend fun allWeekMetasForSpace(spaceId: Long): List<AgendaWeekMetaEntity>

    @Upsert
    suspend fun upsertWeekMeta(meta: AgendaWeekMetaEntity)

    @Upsert
    suspend fun upsertWeekMetas(metas: List<AgendaWeekMetaEntity>)

    // ---- Pinned Notes & Day Notes ----
    @Query("SELECT * FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND dateIso IS NULL ORDER BY position, updatedAt")
    fun observePinnedNotes(spaceIds: List<Long>): Flow<List<AgendaPinnedNoteEntity>>

    @Query(
        "SELECT * FROM $AGENDA_PINNED_NOTE_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL AND dateIso IS NOT NULL AND dateIso >= :startIso AND dateIso <= :endIso " +
            "ORDER BY dateIso, position, updatedAt"
    )
    fun observeDayNotesInRange(spaceIds: List<Long>, startIso: String, endIso: String): Flow<List<AgendaPinnedNoteEntity>>

    @Query("SELECT * FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId = :spaceId")
    suspend fun allPinnedNotesForSpace(spaceId: Long): List<AgendaPinnedNoteEntity>

    @Query("SELECT * FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId = :spaceId AND noteUuid = :noteUuid AND dateIso IS NULL AND deletedAt IS NULL")
    suspend fun activePinnedNote(spaceId: Long, noteUuid: String): AgendaPinnedNoteEntity?

    @Query("SELECT * FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId = :spaceId AND dateIso = :dateIso AND noteUuid = :noteUuid AND deletedAt IS NULL")
    suspend fun activeDayNote(spaceId: Long, dateIso: String, noteUuid: String): AgendaPinnedNoteEntity?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId = :spaceId AND dateIso = :dateIso")
    suspend fun nextDayNotePosition(spaceId: Long, dateIso: String): Int

    @Query("SELECT * FROM $AGENDA_PINNED_NOTE_TABLE WHERE uuid = :uuid")
    suspend fun pinnedNoteByUuid(uuid: String): AgendaPinnedNoteEntity?

    @Upsert
    suspend fun upsertPinnedNote(pinned: AgendaPinnedNoteEntity)

    @Upsert
    suspend fun upsertPinnedNotes(pinned: List<AgendaPinnedNoteEntity>)

    @Query("DELETE FROM $AGENDA_PINNED_NOTE_TABLE WHERE spaceId = :spaceId AND deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeDeletedPinnedNotes(spaceId: Long, cutoffMs: Long)

    // ---- Google Calendar Event Cache ----
    @Query(
        "SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND (dirtyOp IS NULL OR dirtyOp != 'DELETE') " +
            "AND ((endEpochMs >= :startMs AND startEpochMs <= :endMs) " +
            "OR (accountEmail = '' AND recurrenceRule IS NOT NULL AND startEpochMs <= :endMs)) " +
            "ORDER BY allDay DESC, startEpochMs, title"
    )
    fun observeCalendarEventsInRange(spaceIds: List<Long>, startMs: Long, endMs: Long): Flow<List<AgendaCalendarEventCacheEntity>>

    @Query("SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail)")
    suspend fun calendarEventsForAccount(accountEmail: String): List<AgendaCalendarEventCacheEntity>

    @Query("SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND calendarId = :calendarId")
    suspend fun calendarEventsForCalendar(accountEmail: String, calendarId: String): List<AgendaCalendarEventCacheEntity>

    @Query(
        "SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND (dirtyOp IS NULL OR dirtyOp != 'DELETE') " +
            "ORDER BY startEpochMs, title"
    )
    fun observeAllCalendarEvents(spaceIds: List<Long>): Flow<List<AgendaCalendarEventCacheEntity>>

    @Query(
        "SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE " +
            "WHERE spaceId IN (:spaceIds) AND (dirtyOp IS NULL OR dirtyOp != 'DELETE') " +
            "ORDER BY startEpochMs, title"
    )
    suspend fun activeCalendarEventsForSpaces(spaceIds: List<Long>): List<AgendaCalendarEventCacheEntity>

    @Query("SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND dirtyOp IS NOT NULL")
    suspend fun dirtyCalendarEventsForAccount(accountEmail: String): List<AgendaCalendarEventCacheEntity>

    @Query("SELECT * FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND calendarId = :calendarId AND eventId = :eventId")
    suspend fun calendarEventByKey(accountEmail: String, calendarId: String, eventId: String): AgendaCalendarEventCacheEntity?

    @Upsert
    suspend fun upsertCalendarEvent(event: AgendaCalendarEventCacheEntity)

    @Upsert
    suspend fun upsertCalendarEvents(events: List<AgendaCalendarEventCacheEntity>)

    @Query("DELETE FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND calendarId = :calendarId AND eventId = :eventId")
    suspend fun deleteCalendarEventByKey(accountEmail: String, calendarId: String, eventId: String)

    @Query("DELETE FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND calendarId = :calendarId")
    suspend fun deleteCalendarEventsForCalendar(accountEmail: String, calendarId: String)

    @Query("DELETE FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND calendarId = :calendarId AND dirtyOp IS NULL")
    suspend fun deleteCleanCalendarEventsForCalendar(accountEmail: String, calendarId: String)

    @Query("DELETE FROM $AGENDA_CALENDAR_EVENT_CACHE_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail)")
    suspend fun deleteAllCalendarEventsForAccount(accountEmail: String)

    // ---- Event Note Links ----
    @Query("SELECT * FROM $AGENDA_EVENT_NOTE_LINK_TABLE WHERE spaceId IN (:spaceIds) AND deletedAt IS NULL")
    fun observeEventNoteLinks(spaceIds: List<Long>): Flow<List<AgendaEventNoteLinkEntity>>

    @Query("SELECT * FROM $AGENDA_EVENT_NOTE_LINK_TABLE WHERE spaceId = :spaceId")
    suspend fun allEventNoteLinksForSpace(spaceId: Long): List<AgendaEventNoteLinkEntity>

    @Query("SELECT * FROM $AGENDA_EVENT_NOTE_LINK_TABLE WHERE spaceId = :spaceId AND calendarId = :calendarId AND eventId = :eventId AND deletedAt IS NULL")
    suspend fun activeEventNoteLink(spaceId: Long, calendarId: String, eventId: String): AgendaEventNoteLinkEntity?

    @Query("SELECT * FROM $AGENDA_EVENT_NOTE_LINK_TABLE WHERE spaceId = :spaceId AND eventId = :eventId AND deletedAt IS NULL")
    suspend fun activeEventNoteLinksByEventId(spaceId: Long, eventId: String): List<AgendaEventNoteLinkEntity>

    @Upsert
    suspend fun upsertEventNoteLink(link: AgendaEventNoteLinkEntity)

    @Upsert
    suspend fun upsertEventNoteLinks(links: List<AgendaEventNoteLinkEntity>)

    @Query("DELETE FROM $AGENDA_EVENT_NOTE_LINK_TABLE WHERE spaceId = :spaceId AND deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeDeletedEventNoteLinks(spaceId: Long, cutoffMs: Long)

    // ---- Google Tasks Sync Mapping ----
    @Query("SELECT * FROM $AGENDA_GOOGLE_TASK_SYNC_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail)")
    suspend fun googleTaskSyncsForAccount(accountEmail: String): List<AgendaGoogleTaskSyncEntity>

    @Query("SELECT * FROM $AGENDA_GOOGLE_TASK_SYNC_TABLE WHERE spaceId = :spaceId")
    suspend fun googleTaskSyncsForSpace(spaceId: Long): List<AgendaGoogleTaskSyncEntity>

    @Upsert
    suspend fun upsertGoogleTaskSync(item: AgendaGoogleTaskSyncEntity)

    @Upsert
    suspend fun upsertGoogleTaskSyncs(items: List<AgendaGoogleTaskSyncEntity>)

    @Query("DELETE FROM $AGENDA_GOOGLE_TASK_SYNC_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail) AND localKey = :localKey")
    suspend fun deleteGoogleTaskSync(accountEmail: String, localKey: String)

    @Query("DELETE FROM $AGENDA_GOOGLE_TASK_SYNC_TABLE WHERE spaceId = :spaceId AND taskUuid = :taskUuid")
    suspend fun deleteGoogleTaskSyncsForTask(spaceId: Long, taskUuid: String)

    @Query("DELETE FROM $AGENDA_GOOGLE_TASK_SYNC_TABLE WHERE LOWER(accountEmail) = LOWER(:accountEmail)")
    suspend fun deleteGoogleTaskSyncsForAccount(accountEmail: String)
}
