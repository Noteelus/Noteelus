package com.melanoxy.noteelus.data.local.database

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

// The tables change in place. Rebuilding folder would delete every note: a migration runs in a
// transaction, where the foreign keys cannot be turned off, and DROP TABLE folder cascades
val MIGRATION_2_3 = Migration(2, 3) { connection ->
    // Until now the rows came in id order, the order of creation: it becomes the manual order
    connection.execSQL("ALTER TABLE note ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
    connection.execSQL("ALTER TABLE note ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
    connection.execSQL(
        "UPDATE note SET position = " +
            "(SELECT COUNT(*) FROM note AS earlier WHERE earlier.folderId = note.folderId AND earlier.id < note.id)"
    )

    // No folder kept its creation date. It is no later than its last change, nor than its oldest note
    connection.execSQL("ALTER TABLE folder ADD COLUMN creationInstant INTEGER NOT NULL DEFAULT 0")
    connection.execSQL("ALTER TABLE folder ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
    connection.execSQL(
        "UPDATE folder SET " +
            "position = (SELECT COUNT(*) FROM folder AS earlier WHERE earlier.id < folder.id), " +
            "creationInstant = MIN(updatedInstant, " +
            "COALESCE((SELECT MIN(creationInstant) FROM note WHERE note.folderId = folder.id), updatedInstant))"
    )
    // Nothing ever set or showed it
    connection.execSQL("ALTER TABLE folder DROP COLUMN color")

    // Decision 1A: no anchors. Nothing ever wrote one
    connection.execSQL("DROP TABLE hook")

    connection.execSQL("ALTER TABLE userPreferences ADD COLUMN sortMode TEXT NOT NULL DEFAULT 'Manual'")
    connection.execSQL("ALTER TABLE userPreferences ADD COLUMN reopenLastNoteAtLaunch INTEGER NOT NULL DEFAULT 1")
    connection.execSQL("ALTER TABLE userPreferences ADD COLUMN lastOpenNoteId INTEGER")
}

// The text size of Réglages, 1 as the text was until now
val MIGRATION_3_4 = Migration(3, 4) { connection ->
    connection.execSQL("ALTER TABLE userPreferences ADD COLUMN textScale REAL NOT NULL DEFAULT 1.0")
}

// Réglages version 2. Every default is the app as it was: light (Graphite waiting for the dark
// theme), coral, the system's language, JetBrains Mono at today's spacing, and every new switch off
val MIGRATION_4_5 = Migration(4, 5) { connection ->
    listOf(
        "themeMode TEXT NOT NULL DEFAULT 'Light'",
        "darkBackground TEXT NOT NULL DEFAULT 'Graphite'",
        "accentColor TEXT NOT NULL DEFAULT 'Coral'",
        "language TEXT NOT NULL DEFAULT 'System'",
        "trashAutoEmpty INTEGER NOT NULL DEFAULT 0",
        "editorFont TEXT NOT NULL DEFAULT 'Mono'",
        "editorLineSpacing REAL NOT NULL DEFAULT 1.0",
        "typewriterMode INTEGER NOT NULL DEFAULT 0",
        "autoBackupEnabled INTEGER NOT NULL DEFAULT 0",
        "autoBackupFolder TEXT",
        "lastAutoBackupMillis INTEGER",
        "explorerFavouritesOnly INTEGER NOT NULL DEFAULT 0",
        "explorerOpenFolderIds TEXT NOT NULL DEFAULT ''",
    ).forEach { connection.execSQL("ALTER TABLE userPreferences ADD COLUMN $it") }
}

// Google Drive sync: what each note and folder was at its last sync, the conflicts, the « Noteelus »
// folder. New tables only, empty until the first sync: no note or folder changes
val MIGRATION_5_6 = Migration(5, 6) { connection ->
    listOf(
        "CREATE TABLE IF NOT EXISTS `noteSync` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `revision` TEXT NOT NULL, " +
            "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `folderUuid` TEXT NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`uuid`))",
        "CREATE TABLE IF NOT EXISTS `folderSync` (`uuid` TEXT NOT NULL, `fileId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
            "`deleted` INTEGER NOT NULL, PRIMARY KEY(`uuid`))",
        "CREATE TABLE IF NOT EXISTS `driveConflict` (`noteUuid` TEXT NOT NULL, `localTitle` TEXT NOT NULL, `localText` TEXT NOT NULL, " +
            "`localDeleted` INTEGER NOT NULL, `localMillis` INTEGER NOT NULL, `driveFileId` TEXT, `driveRevision` TEXT NOT NULL, " +
            "`driveTitle` TEXT NOT NULL, `driveText` TEXT NOT NULL, `driveFolderUuid` TEXT NOT NULL, `driveDeleted` INTEGER NOT NULL, " +
            "`driveMillis` INTEGER, `mergingByHand` INTEGER NOT NULL, PRIMARY KEY(`noteUuid`))",
        "CREATE TABLE IF NOT EXISTS `driveState` (`id` INTEGER NOT NULL, `rootFolderId` TEXT NOT NULL, PRIMARY KEY(`id`))",
    ).forEach { connection.execSQL(it) }
}

// Réglages' « Défilement synchronisé », on as the app comes
val MIGRATION_6_7 = Migration(6, 7) { connection ->
    connection.execSQL("ALTER TABLE userPreferences ADD COLUMN scrollSync INTEGER NOT NULL DEFAULT 1")
}
