package com.melanoxy.noteelus.data.local.database

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL

// The rule of encrypted containers that the database itself keeps (docs/design/encrypted-
// containers.md, §3): a row of an encrypted container never has a title, a name, a text or a date
// in clear, and no plain row ever lands in one. A path of the app that forgets the cipher then fails
// on its write instead of leaving text readable on the disk. A sealed row also stays in an encrypted
// container: one moved to a plain place could no longer be opened there. Kept aside by Drive
// (waitsForSeal, a note or a folder) is the one plain row allowed in one, until the first unlock
// (lot K5)
private const val ENCRYPTED_CONTAINER_OF_NOTE =
    "EXISTS (SELECT 1 FROM container WHERE isEncrypted = 1 AND id = COALESCE((SELECT containerId FROM folder WHERE id = NEW.folderId), NEW.containerId))"

private const val NOTE_RULE =
    "(NEW.sealedHead IS NULL) != (NEW.sealedBody IS NULL) " +
        "OR (NEW.sealedHead IS NOT NULL AND (NEW.title != '' OR NEW.content != '' OR NEW.creationInstant != 0 OR NEW.updatedInstant != 0 " +
        "OR NOT $ENCRYPTED_CONTAINER_OF_NOTE)) " +
        "OR (NEW.sealedHead IS NULL AND NEW.waitsForSeal = 0 AND $ENCRYPTED_CONTAINER_OF_NOTE)"

private const val ENCRYPTED_CONTAINER_OF_FOLDER = "EXISTS (SELECT 1 FROM container WHERE isEncrypted = 1 AND id = NEW.containerId)"

private const val FOLDER_RULE =
    "(NEW.sealedHead IS NOT NULL AND (NEW.name != '' OR NEW.creationInstant != 0 OR NEW.updatedInstant != 0 OR NOT $ENCRYPTED_CONTAINER_OF_FOLDER)) " +
        "OR (NEW.sealedHead IS NULL AND NEW.waitsForSeal = 0 AND $ENCRYPTED_CONTAINER_OF_FOLDER)"

// The message holds no text of the row
private const val REFUSAL = "SELECT RAISE(ABORT, 'noteelus: a row of an encrypted container written in clear')"
private const val KEYCHAIN_REFUSAL = "SELECT RAISE(ABORT, 'noteelus: a keychain container must be encrypted')"
private const val SEMANTIC_SEALED_REFUSAL = "SELECT RAISE(ABORT, 'noteelus: a semantic vector of an encrypted container must be sealed')"
private const val SEMANTIC_PLAIN_REFUSAL = "SELECT RAISE(ABORT, 'noteelus: a plain semantic vector cannot carry a sealed payload')"

private const val SEMANTIC_SEALED_RULE =
    "NEW.containerUuid IS NOT NULL AND NEW.deletedAt IS NULL AND (" +
        "NEW.vectorBytes IS NOT NULL OR NEW.snippet IS NOT NULL OR NEW.lineNumber IS NOT NULL OR " +
        "NEW.modality != 'SEALED' OR NEW.sealedPayload IS NULL)"

private const val SEMANTIC_PLAIN_RULE =
    "NEW.containerUuid IS NULL AND NEW.deletedAt IS NULL AND NEW.sealedPayload IS NOT NULL"

internal val SEALED_ROW_TRIGGERS = listOf(
    "CREATE TRIGGER IF NOT EXISTS sealedNoteInsert BEFORE INSERT ON note WHEN $NOTE_RULE BEGIN $REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedNoteUpdate BEFORE UPDATE ON note WHEN $NOTE_RULE BEGIN $REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedFolderInsert BEFORE INSERT ON folder WHEN $FOLDER_RULE BEGIN $REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedFolderUpdate BEFORE UPDATE ON folder WHEN $FOLDER_RULE BEGIN $REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedKeychainInsert BEFORE INSERT ON container WHEN NEW.isKeychain = 1 AND NEW.isEncrypted = 0 BEGIN $KEYCHAIN_REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedKeychainUpdate BEFORE UPDATE ON container WHEN NEW.isKeychain = 1 AND NEW.isEncrypted = 0 BEGIN $KEYCHAIN_REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedSemanticInsert BEFORE INSERT ON semantic_vector WHEN $SEMANTIC_SEALED_RULE BEGIN $SEMANTIC_SEALED_REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS sealedSemanticUpdate BEFORE UPDATE ON semantic_vector WHEN $SEMANTIC_SEALED_RULE BEGIN $SEMANTIC_SEALED_REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS plainSemanticInsert BEFORE INSERT ON semantic_vector WHEN $SEMANTIC_PLAIN_RULE BEGIN $SEMANTIC_PLAIN_REFUSAL; END",
    "CREATE TRIGGER IF NOT EXISTS plainSemanticUpdate BEFORE UPDATE ON semantic_vector WHEN $SEMANTIC_PLAIN_RULE BEGIN $SEMANTIC_PLAIN_REFUSAL; END",
)

// Made each time the database opens: Room's schema does not hold triggers, and a file made empty
// by a destructive migration has none
internal object SealedRowsGuard : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) {
        SEALED_ROW_TRIGGERS.forEach { connection.execSQL(it) }
    }
}

// Every connection zeroes the pages it frees (PRAGMA secure_delete), so that a text sealed over or
// deleted leaves no copy in the file's free pages. Per connection: SQLite forgets it with each one
internal class SecureDeleteDriver(private val driver: SQLiteDriver) : SQLiteDriver {
    override val hasConnectionPool: Boolean get() = driver.hasConnectionPool

    override fun open(fileName: String): SQLiteConnection =
        driver.open(fileName).also { it.execSQL("PRAGMA secure_delete = ON") }
}
