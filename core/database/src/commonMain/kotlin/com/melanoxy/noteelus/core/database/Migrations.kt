package com.melanoxy.noteelus.core.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.core.database.entities.space.DEFAULT_SPACE_UUID

val MIGRATION_10_11 = object : Migration(10, 11) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // 1. Create Space table and insert default Space 1 preserving all existing v10 data.
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `space` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `accentColor` TEXT, `driveAccountEmail` TEXT, `lastOpenNoteId` INTEGER, `position` INTEGER NOT NULL DEFAULT 0, `uuid` TEXT NOT NULL, `creationInstant` INTEGER NOT NULL, `updatedInstant` INTEGER NOT NULL, `deletedAt` INTEGER)"
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_space_uuid` ON `space` (`uuid`)")

        val isEnglish = connection.prepare("SELECT language FROM `userPreferences` ORDER BY id LIMIT 1").use { st ->
            if (st.step()) st.getText(0) == "English" else false
        }
        val defaultSpaceName = if (isEnglish) "Personal" else "Personnel"
        connection.execSQL(
            "INSERT INTO `space` (`id`, `name`, `accentColor`, `driveAccountEmail`, `lastOpenNoteId`, `position`, `uuid`, `creationInstant`, `updatedInstant`, `deletedAt`) " +
                "VALUES (1, '$defaultSpaceName', NULL, NULL, NULL, 0, '$DEFAULT_SPACE_UUID', 0, 0, NULL)"
        )

        // 2. Attach existing containers and root folders to Space 1 without dropping tables (preserving sealed triggers).
        connection.execSQL(
            "ALTER TABLE `container` ADD COLUMN `spaceId` INTEGER REFERENCES `space`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_container_spaceId` ON `container` (`spaceId`)")
        connection.execSQL("UPDATE `container` SET `spaceId` = 1 WHERE `spaceId` IS NULL")

        connection.execSQL(
            "ALTER TABLE `folder` ADD COLUMN `spaceId` INTEGER REFERENCES `space`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_folder_spaceId` ON `folder` (`spaceId`)")
        connection.execSQL("UPDATE `folder` SET `spaceId` = 1 WHERE `containerId` IS NULL AND `spaceId` IS NULL")

        // 3. Migrate Drive sync tables to composite (accountKey, ...) primary keys and multi-account roots.
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `spaceSync` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL, `position` INTEGER NOT NULL DEFAULT 0, `deleted` INTEGER NOT NULL, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `uuid`))"
        )

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `driveAccountRoot` (`accountKey` TEXT NOT NULL, `rootFolderId` TEXT NOT NULL, PRIMARY KEY(`accountKey`))"
        )
        connection.execSQL(
            "INSERT OR REPLACE INTO `driveAccountRoot` (`accountKey`, `rootFolderId`) SELECT '', `rootFolderId` FROM `driveState` WHERE `id` = 1"
        )
        connection.execSQL("DROP TABLE IF EXISTS `driveState`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `noteSync_new` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `revision` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `folderUuid` TEXT NOT NULL, `deleted` INTEGER NOT NULL, `version` TEXT NOT NULL, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `uuid`))"
        )
        connection.execSQL(
            "INSERT INTO `noteSync_new` (`uuid`, `fileId`, `revision`, `title`, `content`, `folderUuid`, `deleted`, `version`, `accountKey`) " +
                "SELECT `uuid`, `fileId`, `revision`, `title`, `content`, `folderUuid`, `deleted`, `version`, '' FROM `noteSync`"
        )
        connection.execSQL("DROP TABLE `noteSync`")
        connection.execSQL("ALTER TABLE `noteSync_new` RENAME TO `noteSync`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `folderSync_new` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `name` TEXT NOT NULL, `deleted` INTEGER NOT NULL, `containerUuid` TEXT, `spaceUuid` TEXT, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `uuid`))"
        )
        connection.execSQL(
            "INSERT INTO `folderSync_new` (`uuid`, `fileId`, `name`, `deleted`, `containerUuid`, `spaceUuid`, `accountKey`) " +
                "SELECT `uuid`, `fileId`, `name`, `deleted`, `containerUuid`, CASE WHEN `containerUuid` IS NULL THEN '$DEFAULT_SPACE_UUID' ELSE NULL END, '' FROM `folderSync`"
        )
        connection.execSQL("DROP TABLE `folderSync`")
        connection.execSQL("ALTER TABLE `folderSync_new` RENAME TO `folderSync`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `containerSync_new` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL, `deleted` INTEGER NOT NULL, `spaceUuid` TEXT, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `uuid`))"
        )
        connection.execSQL(
            "INSERT INTO `containerSync_new` (`uuid`, `fileId`, `name`, `color`, `deleted`, `spaceUuid`, `accountKey`) " +
                "SELECT `uuid`, `fileId`, `name`, `color`, `deleted`, '$DEFAULT_SPACE_UUID', '' FROM `containerSync`"
        )
        connection.execSQL("DROP TABLE `containerSync`")
        connection.execSQL("ALTER TABLE `containerSync_new` RENAME TO `containerSync`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `driveConflict_new` (`noteUuid` TEXT NOT NULL, `localTitle` TEXT NOT NULL, `localText` TEXT NOT NULL, `localDeleted` INTEGER NOT NULL, `localMillis` INTEGER NOT NULL, `driveFileId` TEXT, `driveRevision` TEXT NOT NULL, `driveTitle` TEXT NOT NULL, `driveText` TEXT NOT NULL, `driveFolderUuid` TEXT NOT NULL, `driveDeleted` INTEGER NOT NULL, `driveMillis` INTEGER, `mergingByHand` INTEGER NOT NULL, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `noteUuid`))"
        )
        connection.execSQL(
            "INSERT INTO `driveConflict_new` (`noteUuid`, `localTitle`, `localText`, `localDeleted`, `localMillis`, `driveFileId`, `driveRevision`, `driveTitle`, `driveText`, `driveFolderUuid`, `driveDeleted`, `driveMillis`, `mergingByHand`, `accountKey`) " +
                "SELECT `noteUuid`, `localTitle`, `localText`, `localDeleted`, `localMillis`, `driveFileId`, `driveRevision`, `driveTitle`, `driveText`, `driveFolderUuid`, `driveDeleted`, `driveMillis`, `mergingByHand`, '' FROM `driveConflict`"
        )
        connection.execSQL("DROP TABLE `driveConflict`")
        connection.execSQL("ALTER TABLE `driveConflict_new` RENAME TO `driveConflict`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sealedSync_new` (`uuid` TEXT NOT NULL, `kind` TEXT NOT NULL, `containerUuid` TEXT NOT NULL, `parentUuid` TEXT, `fileId` TEXT, `revision` TEXT, `bytesSha256` TEXT, `deleted` INTEGER NOT NULL, `isOldPlainFile` INTEGER NOT NULL, `name` TEXT, `color` TEXT, `plainVersion` TEXT, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `kind`, `uuid`))"
        )
        connection.execSQL(
            "INSERT INTO `sealedSync_new` (`uuid`, `kind`, `containerUuid`, `parentUuid`, `fileId`, `revision`, `bytesSha256`, `deleted`, `isOldPlainFile`, `name`, `color`, `plainVersion`, `accountKey`) " +
                "SELECT `uuid`, `kind`, `containerUuid`, `parentUuid`, `fileId`, `revision`, `bytesSha256`, `deleted`, `isOldPlainFile`, `name`, `color`, `plainVersion`, '' FROM `sealedSync`"
        )
        connection.execSQL("DROP TABLE `sealedSync`")
        connection.execSQL("ALTER TABLE `sealedSync_new` RENAME TO `sealedSync`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sealedConflict_new` (`noteUuid` TEXT NOT NULL, `containerUuid` TEXT NOT NULL, `driveFileId` TEXT, `driveRevision` TEXT, `driveSha256` TEXT, `driveParentUuid` TEXT, `driveDeleted` INTEGER NOT NULL, `theirHead` BLOB NOT NULL, `theirBody` BLOB NOT NULL, `theirParentUuid` TEXT, `theirDeleted` INTEGER NOT NULL, `mergingByHand` INTEGER NOT NULL DEFAULT 0, `plainBase` INTEGER NOT NULL DEFAULT 0, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `noteUuid`))"
        )
        connection.execSQL(
            "INSERT INTO `sealedConflict_new` (`noteUuid`, `containerUuid`, `driveFileId`, `driveRevision`, `driveSha256`, `driveParentUuid`, `driveDeleted`, `theirHead`, `theirBody`, `theirParentUuid`, `theirDeleted`, `mergingByHand`, `plainBase`, `accountKey`) " +
                "SELECT `noteUuid`, `containerUuid`, `driveFileId`, `driveRevision`, `driveSha256`, `driveParentUuid`, `driveDeleted`, `theirHead`, `theirBody`, `theirParentUuid`, `theirDeleted`, `mergingByHand`, `plainBase`, '' FROM `sealedConflict`"
        )
        connection.execSQL("DROP TABLE `sealedConflict`")
        connection.execSQL("ALTER TABLE `sealedConflict_new` RENAME TO `sealedConflict`")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `driveDeleteForGood_new` (`fileId` TEXT NOT NULL, `containerUuid` TEXT, `uuid` TEXT, `kind` TEXT, `revision` TEXT, `bytesSha256` TEXT, `plainVersion` TEXT, `accountKey` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`accountKey`, `fileId`))"
        )
        connection.execSQL(
            "INSERT INTO `driveDeleteForGood_new` (`fileId`, `containerUuid`, `uuid`, `kind`, `revision`, `bytesSha256`, `plainVersion`, `accountKey`) " +
                "SELECT `fileId`, `containerUuid`, `uuid`, `kind`, `revision`, `bytesSha256`, `plainVersion`, '' FROM `driveDeleteForGood`"
        )
        connection.execSQL("DROP TABLE `driveDeleteForGood`")
        connection.execSQL("ALTER TABLE `driveDeleteForGood_new` RENAME TO `driveDeleteForGood`")
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sharedOut` (" +
                "`accountKey` TEXT NOT NULL, " +
                "`itemKind` TEXT NOT NULL, " +
                "`itemUuid` TEXT NOT NULL, " +
                "`driveFileId` TEXT NOT NULL, " +
                "`manifestFileId` TEXT NOT NULL, " +
                "`shareUrl` TEXT NOT NULL, " +
                "`sharedAttachmentIdsCsv` TEXT NOT NULL, " +
                "`sharedAtMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`accountKey`, `itemKind`, `itemUuid`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sharedLink` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`manifestFileId` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`ownerEmail` TEXT, " +
                "`localContainerId` INTEGER, " +
                "`localFolderId` INTEGER, " +
                "`localNoteId` INTEGER, " +
                "`lastSyncedAtMillis` INTEGER, " +
                "`lastError` TEXT)"
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sharedLink_manifestFileId` ON `sharedLink` (`manifestFileId`)")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sharedRemoteItem` (" +
                "`sharedLinkId` INTEGER NOT NULL, " +
                "`remoteKey` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`localId` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`revision` TEXT NOT NULL, " +
                "`updatedAtMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`sharedLinkId`, `remoteKey`))"
        )
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `sharedOut` ADD COLUMN `accessMode` TEXT NOT NULL DEFAULT 'read_only'")
        connection.execSQL("ALTER TABLE `sharedOut` ADD COLUMN `collaboratorManifestIdsCsv` TEXT NOT NULL DEFAULT ''")
        connection.execSQL("ALTER TABLE `sharedLink` ADD COLUMN `accessMode` TEXT NOT NULL DEFAULT 'read_only'")
        connection.execSQL("ALTER TABLE `sharedLink` ADD COLUMN `contributorManifestFileId` TEXT")
        connection.execSQL("ALTER TABLE `sharedRemoteItem` ADD COLUMN `baseContentMd5` TEXT NOT NULL DEFAULT ''")
        connection.execSQL("ALTER TABLE `sharedRemoteItem` ADD COLUMN `baseContent` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `container` ADD COLUMN `isKeychain` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `note` ADD COLUMN `mediaStorage` TEXT NOT NULL DEFAULT 'LOCAL'")
        connection.execSQL("ALTER TABLE `noteSync` ADD COLUMN `mediaStorage` TEXT NOT NULL DEFAULT 'LOCAL'")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `driveAccountRoot` ADD COLUMN `changePageToken` TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE `driveAccountRoot` ADD COLUMN `lastFullSyncMillis` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `driveAccountRoot` ADD COLUMN `attachmentsCacheSeeded` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `driveAccountRoot` ADD COLUMN `accountEmail` TEXT DEFAULT NULL")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `driveRemoteFile` (" +
                "`accountKey` TEXT NOT NULL, " +
                "`fileId` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`parentsJson` TEXT NOT NULL, " +
                "`trashed` INTEGER NOT NULL, " +
                "`revision` TEXT NOT NULL, " +
                "`version` TEXT NOT NULL, " +
                "`md5Checksum` TEXT NOT NULL, " +
                "`modifiedMillis` INTEGER NOT NULL, " +
                "`createdMillis` INTEGER NOT NULL, " +
                "`appPropertiesJson` TEXT NOT NULL, " +
                "`size` INTEGER, " +
                "`thumbnailLink` TEXT, " +
                "PRIMARY KEY(`accountKey`, `fileId`))"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_driveRemoteFile_accountKey_kind` ON `driveRemoteFile` (`accountKey`, `kind`)"
        )
    }
}

val MIGRATION_16_17 = object : Migration(16, 17) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `note` ADD COLUMN `icon` TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE `note` ADD COLUMN `iconColor` TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE `noteSync` ADD COLUMN `icon` TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE `noteSync` ADD COLUMN `iconColor` TEXT DEFAULT NULL")
    }
}

val MIGRATION_17_18 = object : Migration(17, 18) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `space` ADD COLUMN `remoteUuid` TEXT DEFAULT NULL")
        connection.execSQL("UPDATE `folder` SET `spaceId` = NULL WHERE `containerId` IS NOT NULL AND `spaceId` IS NOT NULL")
    }
}

val MIGRATION_18_19 = object : Migration(18, 19) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_magnet_template` (" +
                "`uuid` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`label` TEXT NOT NULL, " +
                "`iconKey` TEXT NOT NULL, " +
                "`color` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL DEFAULT 0, " +
                "`defaultRecurrenceMask` INTEGER NOT NULL DEFAULT 0, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`uuid`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_magnet_template_spaceId` ON `agenda_magnet_template` (`spaceId`)")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_magnet_instance` (" +
                "`uuid` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`templateUuid` TEXT NOT NULL, " +
                "`dateIso` TEXT NOT NULL, " +
                "`detail` TEXT NOT NULL DEFAULT '', " +
                "`done` INTEGER NOT NULL DEFAULT 0, " +
                "`recurrenceMask` INTEGER NOT NULL DEFAULT 0, " +
                "`promotedGoogleEventId` TEXT, " +
                "`position` INTEGER NOT NULL DEFAULT 0, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`uuid`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_magnet_instance_spaceId` ON `agenda_magnet_instance` (`spaceId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_magnet_instance_spaceId_dateIso` ON `agenda_magnet_instance` (`spaceId`, `dateIso`)")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_task` (" +
                "`uuid` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`dateIso` TEXT, " +
                "`weekIso` TEXT, " +
                "`title` TEXT NOT NULL, " +
                "`done` INTEGER NOT NULL DEFAULT 0, " +
                "`priority` INTEGER NOT NULL DEFAULT 0, " +
                "`linkedNoteUuid` TEXT, " +
                "`position` INTEGER NOT NULL DEFAULT 0, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`uuid`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_task_spaceId` ON `agenda_task` (`spaceId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_task_spaceId_dateIso` ON `agenda_task` (`spaceId`, `dateIso`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_task_spaceId_weekIso` ON `agenda_task` (`spaceId`, `weekIso`)")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_week_meta` (" +
                "`spaceId` INTEGER NOT NULL, " +
                "`weekIso` TEXT NOT NULL, " +
                "`goalText` TEXT NOT NULL DEFAULT '', " +
                "`rolloverDismissed` INTEGER NOT NULL DEFAULT 0, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`spaceId`, `weekIso`))"
        )

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_pinned_note` (" +
                "`uuid` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`noteUuid` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL DEFAULT 0, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`uuid`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_pinned_note_spaceId` ON `agenda_pinned_note` (`spaceId`)")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_calendar_event_cache` (" +
                "`accountEmail` TEXT NOT NULL, " +
                "`calendarId` TEXT NOT NULL, " +
                "`eventId` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`startEpochMs` INTEGER NOT NULL, " +
                "`endEpochMs` INTEGER NOT NULL, " +
                "`allDay` INTEGER NOT NULL DEFAULT 0, " +
                "`timeZone` TEXT NOT NULL, " +
                "`colorHex` TEXT, " +
                "`location` TEXT, " +
                "`etag` TEXT, " +
                "`dirtyOp` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`accountEmail`, `calendarId`, `eventId`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_calendar_event_cache_spaceId` ON `agenda_calendar_event_cache` (`spaceId`)")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_event_note_link` (" +
                "`uuid` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`calendarId` TEXT NOT NULL, " +
                "`eventId` TEXT NOT NULL, " +
                "`noteUuid` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`uuid`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_event_note_link_spaceId` ON `agenda_event_note_link` (`spaceId`)")
    }
}

val MIGRATION_19_20 = object : Migration(19, 20) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_pinned_note` ADD COLUMN `dateIso` TEXT")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_pinned_note_spaceId_dateIso` ON `agenda_pinned_note` (`spaceId`, `dateIso`)")
    }
}

val MIGRATION_20_21 = object : Migration(20, 21) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_calendar_event_cache` ADD COLUMN `recurrenceRule` TEXT")
    }
}

val MIGRATION_21_22 = object : Migration(21, 22) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `boardStatus` TEXT")
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `dueDateIso` TEXT")
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `completedAt` INTEGER")
        connection.execSQL(
            "UPDATE `agenda_task` " +
                "SET `boardStatus` = CASE WHEN `done` = 1 THEN 'DONE' ELSE 'TODO' END, " +
                "`completedAt` = CASE WHEN `done` = 1 THEN `updatedAt` ELSE NULL END " +
                "WHERE `dateIso` IS NULL AND `boardStatus` IS NULL"
        )
    }
}

val MIGRATION_22_23 = object : Migration(22, 23) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `subtasksJson` TEXT")
    }
}

val MIGRATION_23_24 = object : Migration(23, 24) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `semantic_vector` (" +
                "`itemKey` TEXT NOT NULL, " +
                "`ownerKind` TEXT NOT NULL, " +
                "`ownerUuid` TEXT NOT NULL, " +
                "`containerUuid` TEXT, " +
                "`spaceUuid` TEXT, " +
                "`modality` TEXT NOT NULL, " +
                "`modelId` TEXT NOT NULL, " +
                "`modelVersion` TEXT NOT NULL, " +
                "`dims` INTEGER NOT NULL, " +
                "`contentHash` TEXT NOT NULL, " +
                "`vectorBytes` BLOB, " +
                "`snippet` TEXT, " +
                "`lineNumber` INTEGER, " +
                "`sealedPayload` BLOB, " +
                "`updatedAt` INTEGER NOT NULL DEFAULT 0, " +
                "`deletedAt` INTEGER, " +
                "PRIMARY KEY(`itemKey`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_semantic_vector_ownerKind_ownerUuid` ON `semantic_vector` (`ownerKind`, `ownerUuid`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_semantic_vector_containerUuid` ON `semantic_vector` (`containerUuid`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_semantic_vector_spaceUuid` ON `semantic_vector` (`spaceUuid`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_semantic_vector_modelId_modelVersion` ON `semantic_vector` (`modelId`, `modelVersion`)")
    }
}

val MIGRATION_24_25 = object : Migration(24, 25) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `linkedAttachmentName` TEXT")
    }
}

val MIGRATION_25_26 = object : Migration(25, 26) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `linkedEventCalendarId` TEXT")
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `linkedEventId` TEXT")
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `linkedTaskUuid` TEXT")
    }
}

val MIGRATION_26_27 = object : Migration(26, 27) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `agenda_google_task_sync` (" +
                "`accountEmail` TEXT NOT NULL, " +
                "`localKey` TEXT NOT NULL, " +
                "`spaceId` INTEGER NOT NULL, " +
                "`taskUuid` TEXT NOT NULL, " +
                "`subtaskId` TEXT, " +
                "`taskListId` TEXT NOT NULL, " +
                "`googleTaskId` TEXT NOT NULL, " +
                "`lastSyncedTitle` TEXT NOT NULL, " +
                "`lastSyncedDueIso` TEXT, " +
                "`lastSyncedDone` INTEGER NOT NULL, " +
                "`lastSyncedLocalUpdatedAt` INTEGER NOT NULL, " +
                "`lastSyncedRemoteUpdatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`accountEmail`, `localKey`)" +
            ")"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_google_task_sync_accountEmail_googleTaskId` ON `agenda_google_task_sync` (`accountEmail`, `googleTaskId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_agenda_google_task_sync_spaceId` ON `agenda_google_task_sync` (`spaceId`)")
    }
}

val MIGRATION_27_28 = object : Migration(27, 28) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `agenda_task` ADD COLUMN `remindersEnabled` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `agenda_calendar_event_cache` ADD COLUMN `remindersEnabled` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_28_29 = object : Migration(28, 29) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            UPDATE `agenda_task`
            SET `dueDateIso` = COALESCE(`dueDateIso`, `dateIso`),
                `boardStatus` = COALESCE(`boardStatus`, CASE WHEN `done` = 1 THEN 'DONE' ELSE 'TODO' END),
                `dateIso` = NULL,
                `weekIso` = NULL
            WHERE `boardStatus` IS NULL OR `dateIso` IS NOT NULL OR `weekIso` IS NOT NULL
            """.trimIndent()
        )
    }
}

val MIGRATION_29_30 = object : Migration(29, 30) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `comic_reading_state` (
                `storedName` TEXT NOT NULL,
                `currentPage` INTEGER NOT NULL DEFAULT 0,
                `pageCount` INTEGER NOT NULL DEFAULT 0,
                `isRead` INTEGER NOT NULL DEFAULT 0,
                `lastReadAt` INTEGER NOT NULL DEFAULT 0,
                `bookmarksJson` TEXT NOT NULL DEFAULT '[]',
                `isComicPdf` INTEGER NOT NULL DEFAULT 0,
                `titleOverride` TEXT,
                `seriesOverride` TEXT,
                `issueNumberOverride` TEXT,
                `readingDirectionOverride` TEXT,
                `doublePageOffsetOverride` INTEGER,
                `updatedAt` INTEGER NOT NULL DEFAULT 0,
                `deletedAt` INTEGER,
                PRIMARY KEY(`storedName`)
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_30_31 = object : Migration(30, 31) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `summaryOverride` TEXT")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `writerOverride` TEXT")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `pencillerOverride` TEXT")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `publisherOverride` TEXT")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `yearOverride` INTEGER")
        connection.execSQL("ALTER TABLE `comic_reading_state` ADD COLUMN `genreOverride` TEXT")
    }
}

val MIGRATION_31_32 = object : Migration(31, 32) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `explorerOrderSync` (
                `accountKey` TEXT NOT NULL,
                `fileId` TEXT NOT NULL,
                `revision` TEXT NOT NULL,
                `snapshotJson` TEXT NOT NULL,
                PRIMARY KEY(`accountKey`)
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_32_33 = object : Migration(32, 33) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `comic_reading_activity` (
                `dateIso` TEXT NOT NULL,
                `deviceId` TEXT NOT NULL,
                `pagesRead` INTEGER NOT NULL,
                `volumesFinished` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`dateIso`, `deviceId`)
            )
            """.trimIndent()
        )
    }
}
