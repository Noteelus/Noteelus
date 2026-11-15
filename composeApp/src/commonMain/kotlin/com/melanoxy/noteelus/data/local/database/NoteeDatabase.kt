package com.melanoxy.noteelus.data.local.database

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import com.melanoxy.noteelus.data.local.dao.ContainerDao
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.dao.ExplorerOrderDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.dao.SealedDao
import com.melanoxy.noteelus.data.local.dao.TrashDao
import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveStateEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity

@Database(
    entities = [
        UserPreferencesEntity::class,
        FolderEntity::class,
        NoteEntity::class,
        DocumentFileEntity::class,
        NoteSyncEntity::class,
        FolderSyncEntity::class,
        DriveConflictEntity::class,
        DriveStateEntity::class,
        ContainerEntity::class,
        ContainerSyncEntity::class,
        ContainerKeyEntity::class,
        SealedSyncEntity::class,
        SealedConflictEntity::class,
        DriveDeleteForGoodEntity::class,
    ],
    // 8: the encrypted containers. Everything kept until then was test data (the owner, 11 and 12
    // November 2026): older files start empty and the notes come back from Drive. 9: their Google
    // Drive sync (lot K5), the same way. 10: the Drive `version` of a plain note's last sync (the
    // review of K5), the same way.
    // From v10 onward (the owner, 15 November 2026): preserve user notes and data across every
    // update by adding a forward Migration that converts them (never wipe); backward compatibility
    // is not required.
    version = 10,
    //exportSchema = false
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class NoteeDatabase : RoomDatabase() {

    abstract fun userPreferencesDao() : UserPreferencesDao
    abstract fun folderDao() : FolderDao
    abstract fun noteDao() : NoteDao
    abstract fun explorerOrderDao() : ExplorerOrderDao
    abstract fun documentFileDao() : DocumentFileDao
    abstract fun trashDao() : TrashDao
    abstract fun driveDao() : DriveDao
    abstract fun containerDao() : ContainerDao
    abstract fun sealedDao() : SealedDao
    abstract fun borderDao() : com.melanoxy.noteelus.data.local.dao.BorderDao


}

// The Room compiler generates the `actual` implementations.
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<NoteeDatabase> {
    override fun initialize(): NoteeDatabase
}

