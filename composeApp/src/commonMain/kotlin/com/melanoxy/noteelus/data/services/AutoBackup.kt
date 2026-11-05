package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.local.domain.model.AUTO_BACKUP_KEPT
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

// Where the backups go: the folder the user chose on the Mac, a fixed folder the Files app shows
// on the phones. folder is the chosen one, null on the phones
interface BackupFolder {
    val isChosenByTheUser: Boolean
    suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean
    suspend fun list(folder: String?): List<String> // the names of the files there
    suspend fun delete(fileName: String, folder: String?)
}

// The name a backup goes by: the export's own, « Noteelus-2026-11-05.zip ». Only files named so are
// ever deleted, the oldest first: anything else in the folder is the user's
internal val BACKUP_FILE_NAME = Regex("""^Noteelus-\d{4}-\d{2}-\d{2}\.zip$""")

// Réglages' auto backup: once a day at most, every note in a zip, the last AUTO_BACKUP_KEPT kept
class AutoBackup(
    private val preferences: UserPreferencesRepository,
    private val notes: NoteRepository,
    private val folder: BackupFolder,
    private val untitled: suspend () -> String, // the name of a note without a title, in the user's language
) {

    // true when it wrote a backup. Nothing is written while the switch is off, before the user has
    // chosen a folder where one is needed, or within a day of the last backup
    suspend fun runIfDue(now: Instant = Clock.System.now()): Boolean {
        val settings = preferences.userPreferencesFlow.first()
        if (!settings.autoBackupEnabled) return false
        val chosen = settings.autoBackupFolder
        if (folder.isChosenByTheUser && chosen == null) return false
        val last = settings.lastAutoBackupMillis
        if (last != null && now - Instant.fromEpochMilliseconds(last) < 24.hours) return false

        val bytes = zipOf(notes.exportAllEntries(untitled()))
        if (!folder.write("${exportFileBaseName(now)}.zip", bytes, chosen)) return false
        preferences.setLastAutoBackupMillis(now.toEpochMilliseconds())

        folder.list(chosen).filter { BACKUP_FILE_NAME.matches(it) }
            .sortedDescending() // the date in the name sorts them, newest first
            .drop(AUTO_BACKUP_KEPT)
            .forEach { folder.delete(it, chosen) }
        return true
    }
}
