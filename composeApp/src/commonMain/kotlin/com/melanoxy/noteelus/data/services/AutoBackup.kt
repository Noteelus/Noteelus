package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.platform.zipOf
import kotlin.time.Duration
import com.melanoxy.noteelus.core.database.model.AUTO_BACKUP_KEPT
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
    // Android before 10 keeps them in the app's own folder, which Réglages then names instead
    val isInTheAppsOwnFolder: Boolean get() = false
    suspend fun write(fileName: String, bytes: ByteArray, folder: String?): Boolean
    suspend fun list(folder: String?): List<String> // the names of the files there
    suspend fun delete(fileName: String, folder: String?)
}

// The name a backup goes by, « Noteelus-auto-2026-11-05.zip »: never the name of « Tout exporter »,
// so a zip the user exported is never taken for a backup. Only files named so are ever deleted, the
// oldest first: anything else in the folder is the user's
internal val BACKUP_FILE_NAME = Regex("""^Noteelus-auto-\d{4}-\d{2}-\d{2}\.zip$""")

internal fun backupFileName(at: Instant): String =
    exportFileBaseName(at).replaceFirst("Noteelus-", "Noteelus-auto-") + ".zip"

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
        // A last backup in the future (the clock was set back) does not hold the next one up
        if (last != null) {
            val elapsed = now - Instant.fromEpochMilliseconds(last)
            if (elapsed >= Duration.ZERO && elapsed < 24.hours) return false
        }

        val bytes = zipOf(notes.exportAllEntries(untitled()))
        if (!folder.write(backupFileName(now), bytes, chosen)) return false
        preferences.setLastAutoBackupMillis(now.toEpochMilliseconds())

        folder.list(chosen).filter { BACKUP_FILE_NAME.matches(it) }
            .sortedDescending() // the date in the name sorts them, newest first
            .drop(AUTO_BACKUP_KEPT)
            .forEach { folder.delete(it, chosen) }
        return true
    }

    // « Supprimer les sauvegardes automatiques faites avant », once a container is encrypted: every
    // backup the app made holds it in clear. Only the files named as the app names them; the user's
    // own zips stay. How many went
    suspend fun deleteEveryBackup(): Int {
        val settings = preferences.userPreferencesFlow.first()
        val chosen = settings.autoBackupFolder
        if (folder.isChosenByTheUser && chosen == null) return 0
        val made = folder.list(chosen).filter { BACKUP_FILE_NAME.matches(it) }
        made.forEach { folder.delete(it, chosen) }
        return made.size
    }
}
