package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.drive.ComicCloudBackingBridge
import com.melanoxy.noteelus.data.drive.ComicCloudFileRef
import com.melanoxy.noteelus.data.drive.ComicCloudTransferState
import com.melanoxy.noteelus.data.drive.LocalComicUploadSource
import com.melanoxy.noteelus.data.drive.comicCloudTempFileName
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private val cloudBackingJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Holds Google Drive cloud-backing requests (synced via `comics-state.json`), cached Drive file
 * availability, per-comic upload/delete transfer states, and the local auto-backing preference.
 */
class ComicCloudBackingStore(
    private val preferences: ComicReaderPreferences?,
    private val storage: FileStorageManager?,
    private val openLocalForUpload: suspend (String) -> LocalComicUploadSource?,
    private val ignoredOngoingKeysProvider: suspend () -> Set<String> = { emptySet() },
    private val clock: Clock = Clock.System,
    private val onChanged: () -> Unit = {},
) : ComicCloudBackingBridge {

    private val requestEntriesState = MutableStateFlow(loadInitialRequests())
    private val requestedKeysState = MutableStateFlow(activeRequestedKeysOf(requestEntriesState.value))
    val requestedKeys: StateFlow<Set<String>> = requestedKeysState.asStateFlow()

    private val availableCloudFilesState = MutableStateFlow(loadInitialCloudFiles())
    val availableCloudFiles: StateFlow<Map<String, ComicCloudFileRef>> = availableCloudFilesState.asStateFlow()

    private val transferStatesFlow = MutableStateFlow<Map<String, ComicCloudTransferState>>(emptyMap())
    val transferStates: StateFlow<Map<String, ComicCloudTransferState>> = transferStatesFlow.asStateFlow()

    private val autoBackState = MutableStateFlow(preferences?.loadAutoBackOngoingReading() ?: true)
    val autoBackOngoingReading: StateFlow<Boolean> = autoBackState.asStateFlow()

    private fun loadInitialRequests(): Map<String, ComicCloudRequestDto> {
        val raw = preferences?.loadCloudRequestsSyncJson() ?: return emptyMap()
        val decoded = runCatching {
            cloudBackingJson.decodeFromString(
                ListSerializer(ComicCloudRequestDto.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
        return LinkedHashMap<String, ComicCloudRequestDto>(decoded.size).apply {
            for (dto in decoded) {
                if (dto.comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                    put(dto.comicKey, dto)
                }
            }
        }
    }

    private fun loadInitialCloudFiles(): Map<String, ComicCloudFileRef> {
        val raw = preferences?.loadCloudFilesCacheJson() ?: return emptyMap()
        val decoded = runCatching {
            cloudBackingJson.decodeFromString(
                ListSerializer(ComicCloudFileRef.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
        return LinkedHashMap<String, ComicCloudFileRef>(decoded.size).apply {
            for (ref in decoded) {
                if (ref.comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) && ref.fileId.isNotBlank()) {
                    put(ref.comicKey, ref)
                }
            }
        }
    }

    private fun activeRequestedKeysOf(map: Map<String, ComicCloudRequestDto>): Set<String> =
        map.values.asSequence()
            .filter { it.requested }
            .map { it.comicKey }
            .toCollection(LinkedHashSet())

    private fun persistRequests(map: Map<String, ComicCloudRequestDto>) {
        val prefs = preferences ?: return
        val encoded = runCatching {
            cloudBackingJson.encodeToString(
                ListSerializer(ComicCloudRequestDto.serializer()),
                map.values.sortedBy { it.comicKey },
            )
        }.getOrNull() ?: return
        prefs.saveCloudRequestsSyncJson(encoded)
    }

    private fun persistCloudFiles(map: Map<String, ComicCloudFileRef>) {
        val prefs = preferences ?: return
        val encoded = runCatching {
            cloudBackingJson.encodeToString(
                ListSerializer(ComicCloudFileRef.serializer()),
                map.values.sortedBy { it.comicKey },
            )
        }.getOrNull() ?: return
        prefs.saveCloudFilesCacheJson(encoded)
    }

    fun setRequested(comicKey: String, requested: Boolean) {
        if (!comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) return
        val current = requestEntriesState.value
        val existing = current[comicKey]
        if (existing != null && existing.requested == requested) return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap(current)
        next[comicKey] = ComicCloudRequestDto(
            comicKey = comicKey,
            requested = requested,
            updatedAt = maxOf(now, (existing?.updatedAt ?: 0L) + 1L),
        )
        requestEntriesState.value = next
        requestedKeysState.value = activeRequestedKeysOf(next)
        persistRequests(next)
        onChanged()
    }

    fun clearRequestIfPresent(comicKey: String) {
        val existing = requestEntriesState.value[comicKey] ?: return
        if (!existing.requested) return
        setRequested(comicKey, requested = false)
    }

    fun clearAllRequests() {
        val current = requestEntriesState.value
        val active = current.values.filter { it.requested }
        if (active.isEmpty()) return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap(current)
        for (req in active) {
            next[req.comicKey] = ComicCloudRequestDto(
                comicKey = req.comicKey,
                requested = false,
                updatedAt = maxOf(now, req.updatedAt + 1L),
            )
        }
        requestEntriesState.value = next
        requestedKeysState.value = emptySet()
        persistRequests(next)
        onChanged()
    }

    fun setAutoBackOngoingReading(enabled: Boolean) {
        if (autoBackState.value == enabled) return
        autoBackState.value = enabled
        preferences?.saveAutoBackOngoingReading(enabled)
        onChanged()
    }

    override suspend fun exportLocalCloudRequests(): List<ComicCloudRequestDto> =
        requestEntriesState.value.values.sortedBy { it.comicKey }

    override suspend fun applyMergedCloudRequests(merged: List<ComicCloudRequestDto>): Boolean {
        val nextMap = LinkedHashMap<String, ComicCloudRequestDto>(merged.size)
        for (dto in merged.sortedBy { it.comicKey }) {
            if (dto.comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                nextMap[dto.comicKey] = dto
            }
        }
        if (nextMap == requestEntriesState.value) return false
        requestEntriesState.value = nextMap
        requestedKeysState.value = activeRequestedKeysOf(nextMap)
        persistRequests(nextMap)
        return true
    }

    override suspend fun clearCompletedCloudRequests(completedAtByKey: Map<String, Long>): Boolean {
        if (completedAtByKey.isEmpty()) return false
        val current = requestEntriesState.value
        var changed = false
        val next = LinkedHashMap(current)
        val now = clock.now().toEpochMilliseconds()
        for ((comicKey, readUpdatedAt) in completedAtByKey) {
            val existing = next[comicKey] ?: continue
            if (!existing.requested) continue
            if (readUpdatedAt >= existing.updatedAt) {
                next[comicKey] = ComicCloudRequestDto(
                    comicKey = comicKey,
                    requested = false,
                    updatedAt = maxOf(now, readUpdatedAt, existing.updatedAt + 1L),
                )
                changed = true
            }
        }
        if (!changed) return false
        requestEntriesState.value = next
        requestedKeysState.value = activeRequestedKeysOf(next)
        persistRequests(next)
        return true
    }

    override fun isAutoBackOngoingReadingEnabled(): Boolean = autoBackState.value

    override suspend fun ignoredOngoingComicKeys(): Set<String> = ignoredOngoingKeysProvider()

    override suspend fun openLocalFileForUpload(comicKey: String): LocalComicUploadSource? =
        openLocalForUpload(comicKey)

    override fun updateAvailableCloudFiles(files: Map<String, ComicCloudFileRef>) {
        if (availableCloudFilesState.value == files) return
        val copy = LinkedHashMap(files)
        availableCloudFilesState.value = copy
        persistCloudFiles(copy)
    }

    override fun currentAvailableCloudFiles(): Map<String, ComicCloudFileRef> =
        availableCloudFilesState.value

    override fun updateTransferState(comicKey: String, state: ComicCloudTransferState?) {
        transferStatesFlow.update { current ->
            if (state == null) {
                if (comicKey !in current) current else current - comicKey
            } else {
                if (current[comicKey] == state) current else current + (comicKey to state)
            }
        }
    }

    override suspend fun deleteLocalTempCopy(comicKey: String, ext: String) {
        val localStorage = storage ?: return
        runCatching { localStorage.deleteTempFile(comicCloudTempFileName(comicKey, ext)) }
    }
}
