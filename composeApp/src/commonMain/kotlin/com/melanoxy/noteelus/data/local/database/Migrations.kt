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
