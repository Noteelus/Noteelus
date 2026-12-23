package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.notes.keychain.KeychainCodec
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock

data class KeychainRecord(
    val noteId: Long,
    val noteUuid: String,
    val containerId: Long,
    val containerUuid: String,
    val containerName: String,
    val folderId: Long?,
    val isFavorite: Boolean,
    val entry: KeychainEntry,
    val updatedAtMillis: Long,
)

data class CsvImportResult(
    val format: CsvSourceFormat,
    val importedCount: Int,
    val skippedCount: Int,
)

/**
 * Facade over [ContainerVault] and [NoteRepository] for Keychain ("Trousseau") entries.
 * All entries are sealed inside `isKeychain = true` encrypted containers; plaintext storage
 * is structurally impossible.
 */
class KeychainRepository(
    private val vault: ContainerVault,
    private val noteRepository: NoteRepository,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    suspend fun keychainContainers(): List<ContainerEntity> = vault.keychainContainers()

    fun keychainContainersFlow(): Flow<List<ContainerEntity>> = vault.keychainContainersFlow()

    suspend fun hasAnyKeychain(): Boolean = vault.keychainContainers().isNotEmpty()

    suspend fun entriesInContainer(containerId: Long): List<KeychainRecord> {
        val container = vault.keychainContainers().firstOrNull { it.id == containerId } ?: return emptyList()
        if (!vault.isOpen(container.uuid)) return emptyList()
        val notes = vault.openKeychainNotes(containerId).orEmpty()
        return notes.map { note ->
            KeychainRecord(
                noteId = note.id,
                noteUuid = note.uuid,
                containerId = container.id,
                containerUuid = container.uuid,
                containerName = container.name,
                folderId = note.folderId,
                isFavorite = note.isFavorite,
                entry = KeychainCodec.decode(note.content, fallbackTitle = note.title),
                updatedAtMillis = note.updatedInstant.toEpochMilliseconds(),
            )
        }.sortedWith(
            compareByDescending<KeychainRecord> { it.isFavorite }
                .thenBy { it.entry.title.lowercase() }
        )
    }

    suspend fun allUnlockedEntries(): List<KeychainRecord> {
        val containers = vault.keychainContainers().filter { vault.isOpen(it.uuid) }
        return containers.flatMap { entriesInContainer(it.id) }
    }

    suspend fun findMatches(
        webDomain: String? = null,
        androidPackage: String? = null,
        query: String? = null,
    ): List<KeychainRecord> = KeychainUrlMatcher.filterAndRank(
        records = allUnlockedEntries(),
        webDomain = webDomain,
        androidPackage = androidPackage,
        query = query,
    )

    suspend fun loadEntry(noteId: Long): KeychainRecord? {
        val (container, note) = vault.openKeychainNote(noteId) ?: return null
        return KeychainRecord(
            noteId = note.id,
            noteUuid = note.uuid,
            containerId = container.id,
            containerUuid = container.uuid,
            containerName = container.name,
            folderId = note.folderId,
            isFavorite = note.isFavorite,
            entry = KeychainCodec.decode(note.content, fallbackTitle = note.title),
            updatedAtMillis = note.updatedInstant.toEpochMilliseconds(),
        )
    }

    suspend fun saveEntry(
        containerId: Long,
        folderId: Long? = null,
        existingNoteId: Long? = null,
        entry: KeychainEntry,
    ): Long? {
        val cleaned = entry.copy(
            title = entry.title.trim().ifBlank { "Untitled" },
            urls = entry.urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            androidPackages = entry.androidPackages.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        )
        val payload = if (existingNoteId != null) {
            val previous = loadEntry(existingNoteId)?.entry ?: return null
            KeychainCodec.withUpdatedPassword(previous, cleaned, nowMillis())
        } else {
            cleaned
        }
        return vault.saveKeychainEntry(
            containerId = containerId,
            folderId = folderId,
            existingNoteId = existingNoteId,
            title = payload.title,
            content = KeychainCodec.encode(payload),
        )
    }

    suspend fun deleteEntry(noteId: Long) {
        noteRepository.deleteNote(noteId)
    }

    suspend fun importCsv(
        containerId: Long,
        csvText: String,
        folderId: Long? = null,
    ): CsvImportResult {
        val parsed = KeychainCsvCodec.parse(csvText)
        var imported = 0
        for (entry in parsed.entries) {
            val id = saveEntry(containerId = containerId, folderId = folderId, existingNoteId = null, entry = entry)
            if (id != null) imported++
        }
        return CsvImportResult(
            format = parsed.format,
            importedCount = imported,
            skippedCount = parsed.skippedRows,
        )
    }
}
