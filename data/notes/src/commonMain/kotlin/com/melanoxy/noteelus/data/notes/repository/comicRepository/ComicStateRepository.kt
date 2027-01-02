package com.melanoxy.noteelus.data.notes.repository.comicRepository

import com.melanoxy.noteelus.core.database.dao.ComicReadingStateDao
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.EXTERNAL_COMIC_KEY_PREFIX
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val SEALED_COMICS_STATE_FILE = "comics-state.nstate"
private const val SEALED_COMICS_STATE_ID = "comic-reading-state-v1"

@Serializable
data class ComicReadingStateDto(
    val storedName: String,
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val isRead: Boolean = false,
    val lastReadAt: Long = 0L,
    val bookmarks: List<Int> = emptyList(),
    val isComicPdf: Boolean = false,
    val titleOverride: String? = null,
    val seriesOverride: String? = null,
    val issueNumberOverride: String? = null,
    val readingDirectionOverride: String? = null,
    val doublePageOffsetOverride: Int? = null,
    val isFavorite: Boolean = false,
    val summaryOverride: String? = null,
    val writerOverride: String? = null,
    val pencillerOverride: String? = null,
    val publisherOverride: String? = null,
    val yearOverride: Int? = null,
    val genreOverride: String? = null,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class ComicContinueIgnoreDto(
    val key: String,
    val ignored: Boolean = true,
    val updatedAt: Long = 0L,
)

@Serializable
data class ComicHiddenRuleDto(
    val key: String,
    val label: String = "",
    val hidden: Boolean = true,
    val updatedAt: Long = 0L,
)

@Serializable
data class ComicCloudRequestDto(
    val comicKey: String,
    val requested: Boolean = true,
    val updatedAt: Long = 0L,
)

@Serializable
data class ComicStatesPayload(
    val schemaVersion: Int = 1,
    val items: List<ComicReadingStateDto> = emptyList(),
    val continueIgnored: List<ComicContinueIgnoreDto> = emptyList(),
    val readingOrders: List<ComicReadingOrderDto> = emptyList(),
    val cloudRequests: List<ComicCloudRequestDto> = emptyList(),
    val hiddenRules: List<ComicHiddenRuleDto> = emptyList(),
)

/**
 * Deterministic per-key Last-Write-Wins merge for portable external comic Drive backing requests.
 * Only `fp_`-prefixed content-addressed keys are accepted; tie-break favors `requested = true`.
 */
fun mergeComicCloudRequestDtos(
    local: List<ComicCloudRequestDto>,
    remote: List<ComicCloudRequestDto>,
): List<ComicCloudRequestDto> {
    val byKey = LinkedHashMap<String, ComicCloudRequestDto>()
    for (entry in local + remote) {
        if (entry.comicKey.isBlank() || !entry.comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) continue
        val prev = byKey[entry.comicKey]
        if (prev == null || entry.updatedAt > prev.updatedAt ||
            (entry.updatedAt == prev.updatedAt && entry.requested && !prev.requested)
        ) {
            byKey[entry.comicKey] = entry
        }
    }
    return byKey.values.sortedBy { it.comicKey }
}

/**
 * Deterministic per-key Last-Write-Wins merge for excluded/hidden « Continue Reading » entries.
 * Tie-break favors `ignored = true` so hides win concurrent same-millisecond updates.
 */
fun mergeComicContinueIgnoreDtos(
    local: List<ComicContinueIgnoreDto>,
    remote: List<ComicContinueIgnoreDto>,
): List<ComicContinueIgnoreDto> {
    val byKey = LinkedHashMap<String, ComicContinueIgnoreDto>()
    for (entry in local + remote) {
        if (entry.key.isBlank()) continue
        val prev = byKey[entry.key]
        if (prev == null || entry.updatedAt > prev.updatedAt ||
            (entry.updatedAt == prev.updatedAt && entry.ignored && !prev.ignored)
        ) {
            byKey[entry.key] = entry
        }
    }
    return byKey.values.sortedBy { it.key }
}

/**
 * Deterministic per-key Last-Write-Wins merge for hidden collections, series, and comics.
 * Tie-break favors `hidden = true` so hides win concurrent same-millisecond updates.
 */
fun mergeComicHiddenRuleDtos(
    local: List<ComicHiddenRuleDto>,
    remote: List<ComicHiddenRuleDto>,
): List<ComicHiddenRuleDto> {
    val byKey = LinkedHashMap<String, ComicHiddenRuleDto>()
    for (entry in local + remote) {
        if (entry.key.isBlank()) continue
        val prev = byKey[entry.key]
        if (prev == null || entry.updatedAt > prev.updatedAt ||
            (entry.updatedAt == prev.updatedAt && entry.hidden && !prev.hidden)
        ) {
            val keptLabel = entry.label.ifBlank { prev?.label.orEmpty() }
            byKey[entry.key] = entry.copy(label = keptLabel)
        } else if (prev.label.isBlank() && entry.label.isNotBlank()) {
            byKey[entry.key] = prev.copy(label = entry.label)
        }
    }
    return byKey.values.sortedBy { it.key }
}

private val comicStateJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private val comicStateBackupJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

fun encodeComicBookmarks(bookmarks: List<Int>): String =
    comicStateJson.encodeToString(bookmarks.filter { it >= 0 }.distinct().sorted())

fun decodeComicBookmarks(json: String): List<Int> =
    runCatching { comicStateJson.decodeFromString<List<Int>>(json) }
        .getOrDefault(emptyList())
        .filter { it >= 0 }
        .distinct()
        .sorted()

fun ComicReadingStateEntity.toDto(): ComicReadingStateDto = ComicReadingStateDto(
    storedName = storedName,
    currentPage = currentPage,
    pageCount = pageCount,
    isRead = isRead,
    lastReadAt = lastReadAt,
    bookmarks = decodeComicBookmarks(bookmarksJson),
    isComicPdf = isComicPdf,
    titleOverride = titleOverride,
    seriesOverride = seriesOverride,
    issueNumberOverride = issueNumberOverride,
    readingDirectionOverride = readingDirectionOverride,
    doublePageOffsetOverride = doublePageOffsetOverride,
    isFavorite = isFavorite,
    summaryOverride = summaryOverride,
    writerOverride = writerOverride,
    pencillerOverride = pencillerOverride,
    publisherOverride = publisherOverride,
    yearOverride = yearOverride,
    genreOverride = genreOverride,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun ComicReadingStateDto.toEntity(): ComicReadingStateEntity = ComicReadingStateEntity(
    storedName = storedName,
    currentPage = currentPage.coerceAtLeast(0),
    pageCount = pageCount.coerceAtLeast(0),
    isRead = isRead,
    lastReadAt = lastReadAt,
    bookmarksJson = encodeComicBookmarks(bookmarks),
    isComicPdf = isComicPdf,
    titleOverride = titleOverride?.takeIf { it.isNotBlank() },
    seriesOverride = seriesOverride?.takeIf { it.isNotBlank() },
    issueNumberOverride = issueNumberOverride?.takeIf { it.isNotBlank() },
    readingDirectionOverride = readingDirectionOverride?.takeIf { it == "LTR" || it == "RTL" },
    doublePageOffsetOverride = doublePageOffsetOverride?.let { it and 1 },
    isFavorite = isFavorite,
    summaryOverride = summaryOverride?.trim()?.takeIf { it.isNotEmpty() },
    writerOverride = writerOverride?.trim()?.takeIf { it.isNotEmpty() },
    pencillerOverride = pencillerOverride?.trim()?.takeIf { it.isNotEmpty() },
    publisherOverride = publisherOverride?.trim()?.takeIf { it.isNotEmpty() },
    yearOverride = yearOverride?.takeIf { it in 1800..2200 },
    genreOverride = genreOverride?.trim()?.takeIf { it.isNotEmpty() },
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

/**
 * Deterministic per-file Last-Write-Wins merge (`updatedAt` descending; ties prefer higher
 * `lastReadAt` / `currentPage` / `isRead`).
 */
fun mergeComicStateDtos(
    local: List<ComicReadingStateDto>,
    remote: List<ComicReadingStateDto>,
): List<ComicReadingStateDto> {
    val byName = linkedMapOf<String, ComicReadingStateDto>()
    for (item in local) {
        byName[item.storedName] = item
    }
    for (item in remote) {
        val prev = byName[item.storedName]
        if (prev == null || item.updatedAt > prev.updatedAt ||
            (item.updatedAt == prev.updatedAt && (item.lastReadAt > prev.lastReadAt || (item.isRead && !prev.isRead)))
        ) {
            byName[item.storedName] = item
        }
    }
    return byName.values.sortedBy { it.storedName }
}

/**
 * Stores and synchronizes comic reading progress, bookmarks, manual PDF comic-library flags, and
 * metadata overrides:
 * - Non-sealed attachments live in Room (`comic_reading_state`) and sync over Drive / LAN.
 * - Sealed encrypted container attachments live ONLY in an AES-GCM encrypted sidecar file inside
 *   the container's sealed directory (`comics-state.nstate`), never touching plaintext SQLite, and
 *   are evicted from RAM whenever the container locks.
 */
class ComicStateRepository(
    private val dao: ComicReadingStateDao,
    private val scope: CoroutineScope,
    private val vault: () -> ContainerVault? = { null },
    private val clock: Clock = Clock.System,
    private val onPlainStateChanged: () -> Unit = {},
    private val onPlainProgressChanged: (() -> Unit)? = null,
) {
    private val mutex = Mutex()
    private val sealedByContainer = MutableStateFlow<Map<String, Map<String, ComicReadingStateEntity>>>(emptyMap())
    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    val states: StateFlow<Map<String, ComicReadingStateEntity>> = combine(
        dao.observeActive(),
        sealedByContainer,
    ) { plainRows, sealedMaps ->
        val merged = LinkedHashMap<String, ComicReadingStateEntity>(plainRows.size + 16)
        for (row in plainRows) {
            merged[row.storedName] = row
        }
        for ((_, map) in sealedMaps) {
            for ((name, row) in map) {
                if (row.deletedAt == null) merged[name] = row
            }
        }
        _isLoaded.value = true
        merged
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    fun currentStateOf(storedName: String): ComicReadingStateEntity? = states.value[storedName]

    /** Loads decrypted comic states for an unlocked encrypted container into memory. */
    suspend fun loadSealedContainer(containerUuid: String) = mutex.withLock {
        val v = vault() ?: return@withLock
        val open = v.openContainer(containerUuid) ?: return@withLock
        val raw = v.sealedFiles?.readAuxiliary(containerUuid, SEALED_COMICS_STATE_FILE) ?: return@withLock
        val plain = runCatching { open.openAuxiliary(SEALED_COMICS_STATE_ID, raw) }.getOrNull() ?: return@withLock
        val payload = runCatching {
            comicStateJson.decodeFromString<ComicStatesPayload>(plain.decodeToString())
        }.getOrNull() ?: return@withLock
        val map = payload.items.associate { it.storedName to it.toEntity() }
        sealedByContainer.value = sealedByContainer.value + (containerUuid to map)
    }

    /** Evicts decrypted comic states from memory when a container locks. */
    fun evictSealedContainer(containerUuid: String) {
        if (containerUuid in sealedByContainer.value) {
            sealedByContainer.value = sealedByContainer.value - containerUuid
        }
    }

    fun evictAllSealed() {
        sealedByContainer.value = emptyMap()
    }

    suspend fun updateProgress(
        storedName: String,
        currentPage: Int,
        pageCount: Int,
        isRead: Boolean,
        bookmarks: List<Int>,
        directionOverride: String? = null,
        offsetOverride: Int? = null,
        sealedContainerUuid: String? = null,
    ) {
        if (storedName.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        upsertScoped(storedName, sealedContainerUuid, isProgressOnly = true) { prev ->
            (prev ?: ComicReadingStateEntity(storedName = storedName)).copy(
                currentPage = currentPage.coerceAtLeast(0),
                pageCount = maxOf(pageCount, prev?.pageCount ?: 0),
                isRead = isRead || (prev?.isRead == true),
                lastReadAt = now,
                bookmarksJson = encodeComicBookmarks(bookmarks),
                readingDirectionOverride = directionOverride ?: prev?.readingDirectionOverride,
                doublePageOffsetOverride = offsetOverride ?: prev?.doublePageOffsetOverride,
                updatedAt = now,
                deletedAt = null,
            )
        }
    }

    suspend fun markRead(
        storedName: String,
        isRead: Boolean,
        pageCount: Int = 0,
        sealedContainerUuid: String? = null,
    ) {
        if (storedName.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        upsertScoped(storedName, sealedContainerUuid) { prev ->
            val base = prev ?: ComicReadingStateEntity(storedName = storedName)
            val effectivePages = maxOf(pageCount, base.pageCount)
            base.copy(
                isRead = isRead,
                currentPage = if (isRead && effectivePages > 0) effectivePages - 1 else if (!isRead) 0 else base.currentPage,
                pageCount = effectivePages,
                lastReadAt = if (isRead) now else 0L,
                updatedAt = now,
                deletedAt = null,
            )
        }
    }

    suspend fun setPdfInComicLibrary(
        storedName: String,
        included: Boolean,
        sealedContainerUuid: String? = null,
    ) {
        if (storedName.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        upsertScoped(storedName, sealedContainerUuid) { prev ->
            (prev ?: ComicReadingStateEntity(storedName = storedName)).copy(
                isComicPdf = included,
                updatedAt = now,
                deletedAt = null,
            )
        }
    }

    suspend fun toggleFavorite(
        storedName: String,
        isFavorite: Boolean,
        sealedContainerUuid: String? = null,
    ) {
        if (storedName.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        upsertScoped(storedName, sealedContainerUuid) { prev ->
            (prev ?: ComicReadingStateEntity(storedName = storedName)).copy(
                isFavorite = isFavorite,
                updatedAt = now,
                deletedAt = null,
            )
        }
    }

    suspend fun updateMetadataOverrides(
        storedName: String,
        titleOverride: String?,
        seriesOverride: String?,
        issueNumberOverride: String?,
        readingDirectionOverride: String?,
        sealedContainerUuid: String? = null,
        isFavorite: Boolean? = null,
        summaryOverride: String? = null,
        writerOverride: String? = null,
        pencillerOverride: String? = null,
        publisherOverride: String? = null,
        yearOverride: Int? = null,
        genreOverride: String? = null,
        updateExtendedMetadata: Boolean = false,
    ) {
        if (storedName.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        upsertScoped(storedName, sealedContainerUuid) { prev ->
            val base = prev ?: ComicReadingStateEntity(storedName = storedName)
            base.copy(
                titleOverride = titleOverride?.trim()?.takeIf { it.isNotEmpty() },
                seriesOverride = seriesOverride?.trim()?.takeIf { it.isNotEmpty() },
                issueNumberOverride = issueNumberOverride?.trim()?.takeIf { it.isNotEmpty() },
                readingDirectionOverride = readingDirectionOverride?.takeIf { it == "LTR" || it == "RTL" },
                isFavorite = isFavorite ?: base.isFavorite,
                summaryOverride = if (updateExtendedMetadata) summaryOverride?.trim()?.takeIf { it.isNotEmpty() } else base.summaryOverride,
                writerOverride = if (updateExtendedMetadata) writerOverride?.trim()?.takeIf { it.isNotEmpty() } else base.writerOverride,
                pencillerOverride = if (updateExtendedMetadata) pencillerOverride?.trim()?.takeIf { it.isNotEmpty() } else base.pencillerOverride,
                publisherOverride = if (updateExtendedMetadata) publisherOverride?.trim()?.takeIf { it.isNotEmpty() } else base.publisherOverride,
                yearOverride = if (updateExtendedMetadata) yearOverride?.takeIf { it in 1800..2200 } else base.yearOverride,
                genreOverride = if (updateExtendedMetadata) genreOverride?.trim()?.takeIf { it.isNotEmpty() } else base.genreOverride,
                updatedAt = now,
                deletedAt = null,
            )
        }
    }

    /**
     * Migrates a plain reading-state row (e.g. legacy `ext_...` path hash to volume-independent
     * `fp_...` content fingerprint). Merges with any existing target row using LWW and removes
     * the old key so no duplicates remain.
     */
    suspend fun migrateKey(oldKey: String, newKey: String): Boolean {
        if (oldKey.isBlank() || newKey.isBlank() || oldKey == newKey) return false
        val changed = mutex.withLock {
            val oldRow = dao.getByStoredName(oldKey) ?: return@withLock false
            val existingNew = dao.getByStoredName(newKey)
            val now = clock.now().toEpochMilliseconds()
            val candidate = oldRow.copy(
                storedName = newKey,
                updatedAt = maxOf(oldRow.updatedAt, now),
                deletedAt = null,
            )
            val target = if (existingNew == null) {
                candidate
            } else {
                mergeComicStateDtos(
                    local = listOf(existingNew.toDto()),
                    remote = listOf(candidate.toDto()),
                ).first().toEntity()
            }
            dao.upsert(target)
            dao.deleteByStoredName(oldKey)
            true
        }
        if (changed) onPlainStateChanged()
        return changed
    }

    suspend fun exportBackupJson(): String {
        val items = dao.getAll()
            .filter { it.deletedAt == null }
            .map { it.toDto() }
            .sortedBy { it.storedName }
        return comicStateBackupJson.encodeToString(
            ComicStatesPayload.serializer(),
            ComicStatesPayload(schemaVersion = 1, items = items),
        )
    }

    /**
     * Imports a portable JSON backup produced by [exportBackupJson], merging with existing rows via
     * LWW. Returns `null` if [rawJson] is invalid, or the count of added/updated entries (`>= 0`).
     */
    suspend fun importBackupJson(rawJson: String): Int? {
        val payload = runCatching {
            comicStateBackupJson.decodeFromString(ComicStatesPayload.serializer(), rawJson)
        }.getOrNull() ?: return null
        val imported = payload.items.filter { it.storedName.isNotBlank() }
        if (imported.isEmpty()) return 0

        val changedCount = mutex.withLock {
            val local = dao.getAll().map { it.toDto() }
            val localByName = local.associateBy { it.storedName }
            val merged = mergeComicStateDtos(local, imported)
            val toUpsert = merged.filter { dto -> localByName[dto.storedName] != dto }
            if (toUpsert.isNotEmpty()) {
                dao.upsertAll(toUpsert.map { it.toEntity() })
            }
            toUpsert.size
        }
        if (changedCount > 0) onPlainStateChanged()
        return changedCount
    }

    suspend fun exportPlainDtos(): List<ComicReadingStateDto> =
        dao.getAll()
            .filterNot { it.storedName.startsWith(EXTERNAL_COMIC_KEY_PREFIX) }
            .map { it.toDto() }
            .sortedBy { it.storedName }

    suspend fun mergeRemoteDtos(remote: List<ComicReadingStateDto>): Boolean {
        if (remote.isEmpty()) return false
        return mutex.withLock {
            val local = dao.getAll().map { it.toDto() }
            val localByName = local.associateBy { it.storedName }
            val merged = mergeComicStateDtos(local, remote)
            val toUpsert = merged.filter { dto -> localByName[dto.storedName] != dto }
            if (toUpsert.isEmpty()) return@withLock false
            dao.upsertAll(toUpsert.map { it.toEntity() })
            true
        }
    }

    private suspend fun upsertScoped(
        storedName: String,
        sealedContainerUuid: String?,
        isProgressOnly: Boolean = false,
        transform: (ComicReadingStateEntity?) -> ComicReadingStateEntity,
    ) {
        if (sealedContainerUuid != null) {
            mutex.withLock {
                val currentMap = sealedByContainer.value[sealedContainerUuid].orEmpty()
                val updated = transform(currentMap[storedName])
                val nextMap = currentMap + (storedName to updated)
                sealedByContainer.value = sealedByContainer.value + (sealedContainerUuid to nextMap)
                persistSealedContainerLocked(sealedContainerUuid, nextMap)
            }
        } else {
            val notifyProgressOnly = mutex.withLock {
                val prev = dao.getByStoredName(storedName)
                val updated = transform(prev)
                dao.upsert(updated)
                isProgressOnly &&
                    prev != null &&
                    updated.isRead == prev.isRead &&
                    updated.bookmarksJson == prev.bookmarksJson &&
                    updated.readingDirectionOverride == prev.readingDirectionOverride &&
                    updated.doublePageOffsetOverride == prev.doublePageOffsetOverride
            }
            if (notifyProgressOnly) {
                (onPlainProgressChanged ?: onPlainStateChanged)()
            } else {
                onPlainStateChanged()
            }
        }
    }

    private suspend fun persistSealedContainerLocked(
        containerUuid: String,
        map: Map<String, ComicReadingStateEntity>,
    ) {
        val v = vault() ?: return
        val open = v.openContainer(containerUuid) ?: return
        val payload = ComicStatesPayload(items = map.values.map { it.toDto() }.sortedBy { it.storedName })
        val plainBytes = comicStateJson.encodeToString(ComicStatesPayload.serializer(), payload).encodeToByteArray()
        val sealedBytes = runCatching { open.sealAuxiliary(SEALED_COMICS_STATE_ID, plainBytes) }.getOrNull() ?: return
        runCatching { v.sealedFiles?.writeAuxiliary(containerUuid, SEALED_COMICS_STATE_FILE, sealedBytes) }
    }
}
