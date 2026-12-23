package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class NoteSnapshotReason {
    DRIVE_PULL,
    INBOX_UPDATE,
    CONFLICT_DRIVE,
    CONFLICT_MERGE,
    BEFORE_RESTORE,
    MCP_EDIT,
    WHITEBOARD_EDIT,
}

@Serializable
data class NoteVersionSnapshot(
    val id: String,
    val noteUuid: String,
    val title: String,
    val content: String,
    val savedAtMillis: Long,
    val noteUpdatedMillis: Long,
    val reason: NoteSnapshotReason,
)

@Serializable
data class ExternalConflictMeta(
    val externalEdit: Boolean,
    val driveNotPushed: Boolean = false,
)

const val MAX_SNAPSHOTS_PER_NOTE = 10

private const val EXTERNAL_CONFLICTS_KEY = "_external_conflicts"

/**
 * Device-local store for pre-overwrite note snapshots and external-conflict markers.
 * Backed by [FileStorageManager] (or an in-memory map when null) so no Room DB migration is required.
 */
class NoteVersionHistoryStore(
    private val storage: FileStorageManager? = null,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val snapshotCache = LinkedHashMap<String, List<NoteVersionSnapshot>>()
    private var externalConflictsCache: MutableMap<String, ExternalConflictMeta>? = null

    private val versionMutable = MutableStateFlow(0L)
    val versionFlow: StateFlow<Long> = versionMutable.asStateFlow()

    suspend fun recordSnapshot(
        noteUuid: String,
        title: String,
        content: String,
        noteUpdatedMillis: Long,
        savedAtMillis: Long,
        reason: NoteSnapshotReason,
    ) {
        val key = safeSnapshotKey(noteUuid)
        mutex.withLock {
            val current = loadSnapshotsLocked(key)
            val newest = current.firstOrNull()
            val updated = if (newest != null && newest.title == title && newest.content == content) {
                listOf(newest.copy(savedAtMillis = savedAtMillis, noteUpdatedMillis = noteUpdatedMillis, reason = reason)) +
                    current.drop(1)
            } else {
                val entry = NoteVersionSnapshot(
                    id = randomUUID,
                    noteUuid = noteUuid,
                    title = title,
                    content = content,
                    savedAtMillis = savedAtMillis,
                    noteUpdatedMillis = noteUpdatedMillis,
                    reason = reason,
                )
                (listOf(entry) + current).take(MAX_SNAPSHOTS_PER_NOTE)
            }
            snapshotCache[key] = updated
            storage?.writeNoteSnapshotsJson(key, json.encodeToString(updated))
            versionMutable.update { it + 1 }
        }
    }

    suspend fun snapshotsFor(noteUuid: String): List<NoteVersionSnapshot> {
        val key = safeSnapshotKey(noteUuid)
        return mutex.withLock { loadSnapshotsLocked(key) }
    }

    suspend fun latestSnapshotFor(noteUuid: String): NoteVersionSnapshot? =
        snapshotsFor(noteUuid).firstOrNull()

    suspend fun hasSnapshots(noteUuid: String): Boolean =
        snapshotsFor(noteUuid).isNotEmpty()

    suspend fun deleteForNote(noteUuid: String) {
        val key = safeSnapshotKey(noteUuid)
        mutex.withLock {
            val hadAny = snapshotCache.remove(key)?.isNotEmpty() == true ||
                storage?.readNoteSnapshotsJson(key) != null
            storage?.deleteNoteSnapshots(key)
            if (hadAny) versionMutable.update { it + 1 }
        }
    }

    suspend fun markExternalConflict(
        accountKey: String,
        noteUuid: String,
        driveNotPushed: Boolean = false,
    ) {
        val mapKey = conflictMapKey(accountKey, noteUuid)
        mutex.withLock {
            val map = loadExternalConflictsLocked()
            val next = ExternalConflictMeta(externalEdit = true, driveNotPushed = driveNotPushed)
            if (map[mapKey] == next) return
            map[mapKey] = next
            persistExternalConflictsLocked(map)
            versionMutable.update { it + 1 }
        }
    }

    suspend fun externalConflictMeta(accountKey: String, noteUuid: String): ExternalConflictMeta? {
        val mapKey = conflictMapKey(accountKey, noteUuid)
        return mutex.withLock { loadExternalConflictsLocked()[mapKey] }
    }

    suspend fun clearExternalConflict(accountKey: String, noteUuid: String) {
        val mapKey = conflictMapKey(accountKey, noteUuid)
        mutex.withLock {
            val map = loadExternalConflictsLocked()
            if (map.remove(mapKey) != null) {
                persistExternalConflictsLocked(map)
                versionMutable.update { it + 1 }
            }
        }
    }

    suspend fun clearExternalConflictsForNote(noteUuid: String) {
        val suffix = ":${noteUuid.trim().lowercase()}"
        mutex.withLock {
            val map = loadExternalConflictsLocked()
            val keys = map.keys.filter { it.endsWith(suffix) }
            if (keys.isNotEmpty()) {
                keys.forEach { map.remove(it) }
                persistExternalConflictsLocked(map)
                versionMutable.update { it + 1 }
            }
        }
    }

    private suspend fun loadSnapshotsLocked(key: String): List<NoteVersionSnapshot> {
        snapshotCache[key]?.let { return it }
        val raw = storage?.readNoteSnapshotsJson(key)
        val parsed = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<NoteVersionSnapshot>>(raw) }.getOrElse { emptyList() }
        }
        snapshotCache[key] = parsed
        return parsed
    }

    private suspend fun loadExternalConflictsLocked(): MutableMap<String, ExternalConflictMeta> {
        externalConflictsCache?.let { return it }
        val raw = storage?.readNoteSnapshotsJson(EXTERNAL_CONFLICTS_KEY)
        val parsed = if (raw.isNullOrBlank()) {
            linkedMapOf()
        } else {
            runCatching {
                json.decodeFromString<Map<String, ExternalConflictMeta>>(raw).toMutableMap()
            }.getOrElse { linkedMapOf() }
        }
        externalConflictsCache = parsed
        return parsed
    }

    private suspend fun persistExternalConflictsLocked(map: Map<String, ExternalConflictMeta>) {
        if (map.isEmpty()) {
            storage?.deleteNoteSnapshots(EXTERNAL_CONFLICTS_KEY)
        } else {
            storage?.writeNoteSnapshotsJson(EXTERNAL_CONFLICTS_KEY, json.encodeToString(map))
        }
    }

    private fun conflictMapKey(accountKey: String, noteUuid: String): String =
        "${accountKey.trim().lowercase()}:${noteUuid.trim().lowercase()}"

    private fun safeSnapshotKey(noteUuid: String): String {
        val sanitized = noteUuid.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        return sanitized.ifEmpty { "note" }.takeIf { it != "." && ".." !in it } ?: "note"
    }
}
