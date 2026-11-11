package com.melanoxy.noteelus.data.local.database

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.dao.ExplorerOrderDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.dao.TrashDao
import com.melanoxy.noteelus.data.local.dao.UserPreferencesDao
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveStateEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity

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
    ],
    version = 7,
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


}

// The Room compiler generates the `actual` implementations.
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<NoteeDatabase> {
    override fun initialize(): NoteeDatabase
}

