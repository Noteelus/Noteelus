package com.melanoxy.noteelus.core.database

import androidx.room3.ColumnTypeConverters
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import com.melanoxy.noteelus.core.database.converters.AccentColorConverter
import com.melanoxy.noteelus.core.database.converters.ContainerColorConverter
import com.melanoxy.noteelus.core.database.dao.AgendaDao
import com.melanoxy.noteelus.core.database.dao.BorderDao
import com.melanoxy.noteelus.core.database.dao.ComicReadingActivityDao
import com.melanoxy.noteelus.core.database.dao.ComicReadingStateDao
import com.melanoxy.noteelus.core.database.dao.ContainerDao
import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.dao.ExplorerOrderDao
import com.melanoxy.noteelus.core.database.dao.FolderDao
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.core.database.dao.SealedDao
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.dao.SharedDriveDao
import com.melanoxy.noteelus.core.database.dao.SpaceDao
import com.melanoxy.noteelus.core.database.dao.TrashDao
import com.melanoxy.noteelus.core.database.dao.UserPreferencesDao
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaWeekMetaEntity
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveAccountRootEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity
import com.melanoxy.noteelus.core.database.entities.drive.ExplorerOrderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedRemoteItemEntity
import com.melanoxy.noteelus.core.database.entities.drive.SpaceSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.core.database.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity

@Database(
    entities = [
        UserPreferencesEntity::class,
        SpaceEntity::class,
        FolderEntity::class,
        NoteEntity::class,
        DocumentFileEntity::class,
        NoteSyncEntity::class,
        FolderSyncEntity::class,
        DriveConflictEntity::class,
        DriveAccountRootEntity::class,
        DriveRemoteFileEntity::class,
        ExplorerOrderSyncEntity::class,
        ContainerEntity::class,
        ContainerSyncEntity::class,
        SpaceSyncEntity::class,
        ContainerKeyEntity::class,
        SealedSyncEntity::class,
        SealedConflictEntity::class,
        DriveDeleteForGoodEntity::class,
        SharedOutEntity::class,
        SharedLinkEntity::class,
        SharedRemoteItemEntity::class,
        AgendaMagnetTemplateEntity::class,
        AgendaMagnetInstanceEntity::class,
        AgendaTaskEntity::class,
        AgendaWeekMetaEntity::class,
        AgendaPinnedNoteEntity::class,
        AgendaCalendarEventCacheEntity::class,
        AgendaEventNoteLinkEntity::class,
        AgendaGoogleTaskSyncEntity::class,
        SemanticVectorEntity::class,
        ComicReadingStateEntity::class,
        ComicReadingActivityEntity::class,
    ],
    // 11: Spaces above containers + multi-account Drive sync scoping, migrated forward from v10 via MIGRATION_10_11.
    // 12: Public Drive share manifests + read-only « Partagés avec moi » sync tables, migrated via MIGRATION_11_12.
    // 13: Collaborative read/write Drive mirror columns & 3-way auto-merge baseline, migrated via MIGRATION_12_13.
    // 14: Dedicated Keychain containers (`container.isKeychain`), migrated via MIGRATION_13_14.
    // 15: Per-note Drive attachment storage mode (`note.mediaStorage` / `noteSync.mediaStorage`), migrated via MIGRATION_14_15.
    // 16: Persistent Drive Changes API token & remote file metadata cache (`driveAccountRoot` + `driveRemoteFile`), migrated via MIGRATION_15_16.
    // 17: Per-note custom icon & tint (note.icon, note.iconColor, noteSync.icon, noteSync.iconColor), migrated via MIGRATION_16_17.
    // 18: Space.remoteUuid for multi-account DEFAULT_SPACE_UUID disambiguation & folder.spaceId invariant cleanup, migrated via MIGRATION_17_18.
    // 19: Weekly Agenda tables (magnets, tasks, week meta, pinned notes, calendar cache & links), migrated via MIGRATION_18_19.
    // 20: Standalone day-attached notes (`agenda_pinned_note.dateIso`), migrated via MIGRATION_19_20.
    // 21: Event recurrence rule (`agenda_calendar_event_cache.recurrenceRule`), migrated via MIGRATION_20_21.
    // 22: Continuous GTD agenda board fields (`agenda_task.boardStatus`, `dueDateIso`, `completedAt`), migrated via MIGRATION_21_22.
    // 23: Task substeps checklist (`agenda_task.subtasksJson`), migrated via MIGRATION_22_23.
    // 24: Local & synced semantic search vectors (`semantic_vector`), migrated via MIGRATION_23_24.
    // 25: Task linked attachment (`agenda_task.linkedAttachmentName`), migrated via MIGRATION_24_25.
    // 26: Task linked event/task (`agenda_task.linkedEventCalendarId`, `linkedEventId`, `linkedTaskUuid`), migrated via MIGRATION_25_26.
    // 27: Google Tasks sync mapping (`agenda_google_task_sync`), migrated via MIGRATION_26_27.
    // 28: Explicit per-item reminder opt-in (`agenda_task.remindersEnabled`, `agenda_calendar_event_cache.remindersEnabled`), migrated via MIGRATION_27_28.
    // 29: Unify day/weekly tasks into board tasks (`boardStatus` + optional `dueDateIso`), migrated via MIGRATION_28_29.
    // 30: Synced comic reading progress, bookmarks, PDF comic-library opt-in, and metadata overrides (`comic_reading_state`), migrated via MIGRATION_29_30.
    // 31: Comic favorites and rich French metadata overrides (`isFavorite`, `summaryOverride`, `writerOverride`, `pencillerOverride`, `publisherOverride`, `yearOverride`, `genreOverride`), migrated via MIGRATION_30_31.
    // 32: Synced manual explorer order manifest tracking (`explorerOrderSync`), migrated via MIGRATION_31_32.
    // 33: Synced per-day per-device comic reading activity log (`comic_reading_activity`), migrated via MIGRATION_32_33.
    version = 33,
)
@ConstructedBy(AppDatabaseConstructor::class)
@ColumnTypeConverters(AccentColorConverter::class, ContainerColorConverter::class)
abstract class NoteeDatabase : RoomDatabase() {

    abstract fun userPreferencesDao(): UserPreferencesDao
    abstract fun spaceDao(): SpaceDao
    abstract fun folderDao(): FolderDao
    abstract fun noteDao(): NoteDao
    abstract fun explorerOrderDao(): ExplorerOrderDao
    abstract fun documentFileDao(): DocumentFileDao
    abstract fun trashDao(): TrashDao
    abstract fun driveDao(): DriveDao
    abstract fun containerDao(): ContainerDao
    abstract fun sealedDao(): SealedDao
    abstract fun borderDao(): BorderDao
    abstract fun sharedDriveDao(): SharedDriveDao
    abstract fun agendaDao(): AgendaDao
    abstract fun semanticVectorDao(): SemanticVectorDao
    abstract fun comicReadingStateDao(): ComicReadingStateDao
    abstract fun comicReadingActivityDao(): ComicReadingActivityDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<NoteeDatabase> {
    override fun initialize(): NoteeDatabase
}
