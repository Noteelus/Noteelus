package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.data.drive.ComicContinueIgnoreSyncBridge
import com.melanoxy.noteelus.data.drive.ComicReadingOrderSyncBridge
import com.melanoxy.noteelus.data.lan.COMIC_LAN_DEFAULT_PORT
import com.melanoxy.noteelus.data.lan.ComicLanEndpoint
import com.melanoxy.noteelus.data.lan.generateComicLanAccessCode
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicContinueIgnoreDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val KEY_LAYOUT_MODE = "comic.reader.layout_mode"
private const val KEY_PER_COMIC_VIEW_MODES = "comic.reader.per_comic_view_modes"
private const val MAX_PER_COMIC_VIEW_MODES = 500
private const val KEY_BACKDROP = "comic.reader.backdrop"
private const val KEY_COVER_SOLO = "comic.reader.cover_solo"
private const val KEY_LOUPE_ZOOM = "comic.reader.loupe_zoom"
private const val KEY_LOUPE_WIDTH = "comic.reader.loupe_width"
private const val KEY_LOUPE_HEIGHT = "comic.reader.loupe_height"
private const val KEY_BRIGHTNESS = "comic.reader.brightness"
private const val KEY_CONTRAST = "comic.reader.contrast"
private const val KEY_GAMMA = "comic.reader.gamma"
private const val KEY_LIBRARY_VIEW_MODE = "comic.library.view_mode"
private const val KEY_LIBRARY_DISPLAY_LAYOUT = "comic.library.display_layout"
private const val KEY_LIBRARY_SORT_ORDER = "comic.library.sort_order"
private const val KEY_LIBRARY_EXTERNAL_REFRESH_MODE = "comic.library.external_refresh_mode"
private const val KEY_LIBRARY_CONTINUE_DISMISSED = "comic.library.continue_dismissed"
private const val KEY_LIBRARY_CONTINUE_IGNORED = "comic.library.continue_ignored"
private const val KEY_LIBRARY_CONTINUE_IGNORED_SYNC = "comic.library.continue_ignored.sync"
private const val KEY_LIBRARY_HIDDEN_RULES_SYNC = "comic.library.hidden_rules.sync"
private const val KEY_LIBRARY_CLOUD_AUTO_BACK = "comic.library.cloud.auto_back"
private const val KEY_LIBRARY_CLOUD_REQUESTS_SYNC = "comic.library.cloud.requests.sync"
private const val KEY_LIBRARY_CLOUD_FILES_CACHE = "comic.library.cloud.files.cache"
private const val KEY_READING_ORDERS_JSON = "comic_reading_orders_json"
private const val KEY_LIBRARY_SEMANTIC_INTERIOR_PAGES = "comic.library.semantic_interior_pages"
private const val KEY_LIBRARY_SEMANTIC_AUTO_INDEX = "comic.library.semantic_auto_index"
private const val KEY_LIBRARY_METADATA_CHECKED_SERIES = "comic.library.metadata_checked_series"
private const val KEY_LIBRARY_METADATA_AUTO_ENRICH = "comic.library.metadata_auto_enrich"
private const val KEY_LIBRARY_LAN_SERVER_ENABLED = "comic.library.lan.server_enabled"
private const val KEY_LIBRARY_LAN_ACCESS_CODE = "comic.library.lan.access_code"
private const val KEY_LIBRARY_LAN_CLIENT_HOST = "comic.library.lan.client_host"
private const val KEY_LIBRARY_LAN_CLIENT_PORT = "comic.library.lan.client_port"
private const val KEY_LIBRARY_LAN_CLIENT_CODE = "comic.library.lan.client_code"
private const val KEY_LIBRARY_LAN_CLIENT_NAME = "comic.library.lan.client_name"
private const val MAX_METADATA_CHECKED_SERIES = 10_000
private const val MAX_CONTINUE_DISMISSED_ENTRIES = 200
private const val MAX_CONTINUE_IGNORED_ENTRIES = 500
private const val KEY_LOCAL_PROGRESS_PREFIX = "comic.local.progress."

enum class ComicExternalRefreshMode {
    MANUAL,
    ON_OPEN,
    ON_CLOSE,
    ON_OPEN_AND_CLOSE,
}
private const val KEY_LOCAL_BOOKMARKS_PREFIX = "comic.local.bookmarks."

/**
 * Per-device screen comfort settings for the Comic Reader (never synced across devices so desktop
 * monitors and mobile screens each keep comfortable defaults), plus local reading progress fallback
 * for external files opened in Tiny Noteelus.
 */
class ComicReaderPreferences(
    private val settings: DeviceSettings,
) {
    fun loadLayoutMode(): ComicLayoutMode =
        settings.string(KEY_LAYOUT_MODE)?.let { raw ->
            ComicLayoutMode.entries.firstOrNull { it.name == raw }
        } ?: ComicLayoutMode.SINGLE

    fun saveLayoutMode(mode: ComicLayoutMode) = settings.setString(KEY_LAYOUT_MODE, mode.name)

    private data class PerComicViewMode(
        val fitMode: ComicFitMode = ComicFitMode.FIT_PAGE,
        val manualTransform: ComicManualViewTransform = ComicManualViewTransform(),
        val updatedAt: Long = 0L,
    )

    private fun sanitizeManual(transform: ComicManualViewTransform): ComicManualViewTransform =
        ComicManualViewTransform(
            scale = if (transform.scale.isFinite()) {
                transform.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
            } else {
                1f
            },
            offsetXNorm = if (transform.offsetXNorm.isFinite()) transform.offsetXNorm.coerceIn(-4f, 4f) else 0f,
            offsetYNorm = if (transform.offsetYNorm.isFinite()) transform.offsetYNorm.coerceIn(-4f, 4f) else 0f,
        )

    private fun loadPerComicViewModes(): LinkedHashMap<String, PerComicViewMode> {
        val raw = settings.string(KEY_PER_COMIC_VIEW_MODES) ?: return LinkedHashMap()
        if (raw.isBlank()) return LinkedHashMap()
        val result = LinkedHashMap<String, PerComicViewMode>()
        for (line in raw.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size < 6) continue
            val hashedKey = parts[0].trim()
            if (hashedKey.isEmpty()) continue
            val fit = ComicFitMode.entries.firstOrNull { it.name == parts[1] } ?: ComicFitMode.FIT_PAGE
            val scale = parts[2].toFloatOrNull() ?: 1f
            val offsetX = parts[3].toFloatOrNull() ?: 0f
            val offsetY = parts[4].toFloatOrNull() ?: 0f
            val updatedAt = parts[5].toLongOrNull() ?: 0L
            val transform = sanitizeManual(
                ComicManualViewTransform(scale = scale, offsetXNorm = offsetX, offsetYNorm = offsetY),
            )
            result[hashedKey] = PerComicViewMode(
                fitMode = fit,
                manualTransform = transform,
                updatedAt = updatedAt,
            )
        }
        return result
    }

    private fun savePerComicViewModes(map: Map<String, PerComicViewMode>) {
        if (map.isEmpty()) {
            settings.setString(KEY_PER_COMIC_VIEW_MODES, "")
            return
        }
        val encoded = map.entries
            .sortedByDescending { it.value.updatedAt }
            .take(MAX_PER_COMIC_VIEW_MODES)
            .joinToString("\n") { (key, value) ->
                val t = sanitizeManual(value.manualTransform)
                "$key\t${value.fitMode.name}\t${t.scale}\t${t.offsetXNorm}\t${t.offsetYNorm}\t${value.updatedAt}"
            }
        settings.setString(KEY_PER_COMIC_VIEW_MODES, encoded)
    }

    private fun updatePerComicViewMode(
        comicKey: String,
        transform: (PerComicViewMode) -> PerComicViewMode,
    ) {
        if (comicKey.isBlank()) return
        val hashed = hashKey(comicKey)
        val map = loadPerComicViewModes()
        val prev = map[hashed] ?: PerComicViewMode()
        val next = transform(prev)
        val safeTransform = sanitizeManual(next.manualTransform)
        if (next.fitMode == ComicFitMode.FIT_PAGE && safeTransform.isIdentity) {
            if (map.remove(hashed) != null) {
                savePerComicViewModes(map)
            }
        } else {
            map[hashed] = PerComicViewMode(
                fitMode = next.fitMode,
                manualTransform = safeTransform,
                updatedAt = Clock.System.now().toEpochMilliseconds(),
            )
            savePerComicViewModes(map)
        }
    }

    fun loadFitMode(comicKey: String): ComicFitMode {
        if (comicKey.isBlank()) return ComicFitMode.FIT_PAGE
        return loadPerComicViewModes()[hashKey(comicKey)]?.fitMode ?: ComicFitMode.FIT_PAGE
    }

    fun saveFitMode(comicKey: String, mode: ComicFitMode) {
        updatePerComicViewMode(comicKey) { it.copy(fitMode = mode) }
    }

    fun loadManualTransform(comicKey: String): ComicManualViewTransform {
        if (comicKey.isBlank()) return ComicManualViewTransform()
        return loadPerComicViewModes()[hashKey(comicKey)]?.manualTransform ?: ComicManualViewTransform()
    }

    fun saveManualTransform(comicKey: String, transform: ComicManualViewTransform) {
        updatePerComicViewMode(comicKey) { it.copy(manualTransform = sanitizeManual(transform)) }
    }

    fun loadBackdrop(): ComicBackdropPreset =
        settings.string(KEY_BACKDROP)?.let { raw ->
            ComicBackdropPreset.entries.firstOrNull { it.name == raw }
        } ?: ComicBackdropPreset.CHARCOAL

    fun saveBackdrop(preset: ComicBackdropPreset) = settings.setString(KEY_BACKDROP, preset.name)

    fun loadCoverAlone(): Boolean = settings.boolean(KEY_COVER_SOLO) ?: true

    fun saveCoverAlone(alone: Boolean) = settings.setBoolean(KEY_COVER_SOLO, alone)

    fun loadLoupeConfig(): ComicLoupeConfig = ComicLoupeConfig(
        zoom = settings.float(KEY_LOUPE_ZOOM)?.coerceIn(1.5f, 4.0f) ?: 2.2f,
        widthDp = settings.int(KEY_LOUPE_WIDTH)?.coerceIn(160, 360) ?: 240,
        heightDp = settings.int(KEY_LOUPE_HEIGHT)?.coerceIn(120, 260) ?: 165,
    )

    fun saveLoupeConfig(config: ComicLoupeConfig) {
        settings.batch {
            setFloat(KEY_LOUPE_ZOOM, config.zoom.coerceIn(1.5f, 4.0f))
            setInt(KEY_LOUPE_WIDTH, config.widthDp.coerceIn(160, 360))
            setInt(KEY_LOUPE_HEIGHT, config.heightDp.coerceIn(120, 260))
        }
    }

    fun loadImageAdjustments(): ComicImageAdjustments = ComicImageAdjustments(
        brightness = settings.float(KEY_BRIGHTNESS)?.coerceIn(0.6f, 1.5f) ?: 1f,
        contrast = settings.float(KEY_CONTRAST)?.coerceIn(0.6f, 1.6f) ?: 1f,
        gamma = settings.float(KEY_GAMMA)?.coerceIn(0.7f, 1.4f) ?: 1f,
        rotationDegrees = 0,
    )

    fun saveImageAdjustments(adj: ComicImageAdjustments) {
        settings.batch {
            setFloat(KEY_BRIGHTNESS, adj.brightness.coerceIn(0.6f, 1.5f))
            setFloat(KEY_CONTRAST, adj.contrast.coerceIn(0.6f, 1.6f))
            setFloat(KEY_GAMMA, adj.gamma.coerceIn(0.7f, 1.4f))
        }
    }

    fun loadLibraryViewMode(): ComicLibraryViewMode =
        settings.string(KEY_LIBRARY_VIEW_MODE)?.let { raw ->
            ComicLibraryViewMode.entries.firstOrNull { it.name == raw }
        } ?: ComicLibraryViewMode.SERIES

    fun saveLibraryViewMode(mode: ComicLibraryViewMode) =
        settings.setString(KEY_LIBRARY_VIEW_MODE, mode.name)

    fun loadLibraryDisplayLayout(): ComicLibraryDisplayLayout =
        settings.string(KEY_LIBRARY_DISPLAY_LAYOUT)?.let { raw ->
            ComicLibraryDisplayLayout.entries.firstOrNull { it.name == raw }
        } ?: ComicLibraryDisplayLayout.GRID

    fun saveLibraryDisplayLayout(layout: ComicLibraryDisplayLayout) =
        settings.setString(KEY_LIBRARY_DISPLAY_LAYOUT, layout.name)

    fun loadLibrarySortOrder(): ComicLibrarySort =
        settings.string(KEY_LIBRARY_SORT_ORDER)?.let { raw ->
            ComicLibrarySort.entries.firstOrNull { it.name == raw }
        } ?: ComicLibrarySort.RECENT

    fun saveLibrarySortOrder(sort: ComicLibrarySort) =
        settings.setString(KEY_LIBRARY_SORT_ORDER, sort.name)

    fun loadExternalRefreshMode(): ComicExternalRefreshMode =
        settings.string(KEY_LIBRARY_EXTERNAL_REFRESH_MODE)?.let { raw ->
            ComicExternalRefreshMode.entries.firstOrNull { it.name == raw }
        } ?: ComicExternalRefreshMode.ON_OPEN

    fun saveExternalRefreshMode(mode: ComicExternalRefreshMode) =
        settings.setString(KEY_LIBRARY_EXTERNAL_REFRESH_MODE, mode.name)

    fun loadContinueDismissed(): Map<String, Long> {
        val raw = settings.string(KEY_LIBRARY_CONTINUE_DISMISSED) ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, Long>()
        for (line in raw.lineSequence()) {
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) continue
            val id = line.substring(0, tab)
            val ts = line.substring(tab + 1).toLongOrNull() ?: continue
            result[id] = ts
        }
        return result
    }

    fun saveContinueDismissed(map: Map<String, Long>) {
        if (map.isEmpty()) {
            settings.setString(KEY_LIBRARY_CONTINUE_DISMISSED, "")
            return
        }
        val bounded = map.entries
            .sortedByDescending { it.value }
            .take(MAX_CONTINUE_DISMISSED_ENTRIES)
            .joinToString("\n") { (id, ts) -> "${id.replace('\t', ' ').replace('\n', ' ')}\t$ts" }
        settings.setString(KEY_LIBRARY_CONTINUE_DISMISSED, bounded)
    }

    fun loadContinueIgnored(): Set<String> {
        val raw = settings.string(KEY_LIBRARY_CONTINUE_IGNORED) ?: return emptySet()
        if (raw.isBlank()) return emptySet()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toCollection(LinkedHashSet())
    }

    fun saveContinueIgnored(keys: Set<String>) {
        if (keys.isEmpty()) {
            settings.setString(KEY_LIBRARY_CONTINUE_IGNORED, "")
            return
        }
        val bounded = keys.asSequence()
            .map { it.replace('\n', ' ').trim() }
            .filter { it.isNotEmpty() }
            .toList()
            .takeLast(MAX_CONTINUE_IGNORED_ENTRIES)
            .joinToString("\n")
        settings.setString(KEY_LIBRARY_CONTINUE_IGNORED, bounded)
    }

    fun loadContinueIgnoredSyncJson(): String? =
        settings.string(KEY_LIBRARY_CONTINUE_IGNORED_SYNC)?.takeIf { it.isNotBlank() }

    fun saveContinueIgnoredSyncJson(json: String) =
        settings.setString(KEY_LIBRARY_CONTINUE_IGNORED_SYNC, json)

    fun loadHiddenRulesSyncJson(): String? =
        settings.string(KEY_LIBRARY_HIDDEN_RULES_SYNC)?.takeIf { it.isNotBlank() }

    fun saveHiddenRulesSyncJson(json: String) =
        settings.setString(KEY_LIBRARY_HIDDEN_RULES_SYNC, json)

    fun loadAutoBackOngoingReading(): Boolean =
        settings.boolean(KEY_LIBRARY_CLOUD_AUTO_BACK) ?: true

    fun saveAutoBackOngoingReading(enabled: Boolean) =
        settings.setBoolean(KEY_LIBRARY_CLOUD_AUTO_BACK, enabled)

    fun loadCloudRequestsSyncJson(): String? =
        settings.string(KEY_LIBRARY_CLOUD_REQUESTS_SYNC)?.takeIf { it.isNotBlank() }

    fun saveCloudRequestsSyncJson(raw: String) =
        settings.setString(KEY_LIBRARY_CLOUD_REQUESTS_SYNC, raw)

    fun loadCloudFilesCacheJson(): String? =
        settings.string(KEY_LIBRARY_CLOUD_FILES_CACHE)?.takeIf { it.isNotBlank() }

    fun saveCloudFilesCacheJson(raw: String) =
        settings.setString(KEY_LIBRARY_CLOUD_FILES_CACHE, raw)

    fun loadReadingOrdersJson(): String? =
        settings.string(KEY_READING_ORDERS_JSON)?.takeIf { it.isNotBlank() }

    fun saveReadingOrdersJson(raw: String) =
        settings.setString(KEY_READING_ORDERS_JSON, raw)

    fun loadSemanticIncludeInteriorPages(): Boolean =
        settings.boolean(KEY_LIBRARY_SEMANTIC_INTERIOR_PAGES) ?: false

    fun saveSemanticIncludeInteriorPages(include: Boolean) =
        settings.setBoolean(KEY_LIBRARY_SEMANTIC_INTERIOR_PAGES, include)

    fun loadAutoSemanticIndex(): Boolean =
        settings.boolean(KEY_LIBRARY_SEMANTIC_AUTO_INDEX) ?: true

    fun saveAutoSemanticIndex(enabled: Boolean) =
        settings.setBoolean(KEY_LIBRARY_SEMANTIC_AUTO_INDEX, enabled)

    fun loadMetadataCheckedSeries(): Set<String> {
        val raw = settings.string(KEY_LIBRARY_METADATA_CHECKED_SERIES) ?: return emptySet()
        if (raw.isBlank()) return emptySet()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toCollection(LinkedHashSet())
    }

    fun saveMetadataCheckedSeries(keys: Set<String>) {
        if (keys.isEmpty()) {
            settings.setString(KEY_LIBRARY_METADATA_CHECKED_SERIES, "")
            return
        }
        val bounded = keys.asSequence()
            .map { it.replace('\n', ' ').trim() }
            .filter { it.isNotEmpty() }
            .toList()
            .takeLast(MAX_METADATA_CHECKED_SERIES)
            .joinToString("\n")
        settings.setString(KEY_LIBRARY_METADATA_CHECKED_SERIES, bounded)
    }

    fun loadAutoMetadataEnrich(): Boolean =
        settings.boolean(KEY_LIBRARY_METADATA_AUTO_ENRICH) ?: false

    fun saveAutoMetadataEnrich(enabled: Boolean) =
        settings.setBoolean(KEY_LIBRARY_METADATA_AUTO_ENRICH, enabled)

    fun loadLanServerEnabled(): Boolean =
        settings.boolean(KEY_LIBRARY_LAN_SERVER_ENABLED) ?: false

    fun saveLanServerEnabled(enabled: Boolean) =
        settings.setBoolean(KEY_LIBRARY_LAN_SERVER_ENABLED, enabled)

    fun loadOrCreateLanAccessCode(): String {
        val existing = settings.string(KEY_LIBRARY_LAN_ACCESS_CODE)?.trim()
        if (!existing.isNullOrEmpty() && existing.length == 6 && existing.all { it in '0'..'9' }) {
            return existing
        }
        val created = generateComicLanAccessCode()
        settings.setString(KEY_LIBRARY_LAN_ACCESS_CODE, created)
        return created
    }

    fun saveLanAccessCode(code: String) {
        settings.setString(KEY_LIBRARY_LAN_ACCESS_CODE, code.trim())
    }

    fun loadLanClientEndpoint(): ComicLanEndpoint? {
        val host = settings.string(KEY_LIBRARY_LAN_CLIENT_HOST)?.trim().orEmpty()
        val code = settings.string(KEY_LIBRARY_LAN_CLIENT_CODE)?.trim().orEmpty()
        if (host.isEmpty() || code.isEmpty()) return null
        val port = settings.int(KEY_LIBRARY_LAN_CLIENT_PORT)?.takeIf { it in 1..65535 } ?: COMIC_LAN_DEFAULT_PORT
        val serverName = settings.string(KEY_LIBRARY_LAN_CLIENT_NAME)?.trim().orEmpty()
        return ComicLanEndpoint(host = host, port = port, accessCode = code, serverName = serverName)
    }

    fun saveLanClientEndpoint(endpoint: ComicLanEndpoint?) {
        settings.batch {
            if (endpoint == null) {
                setString(KEY_LIBRARY_LAN_CLIENT_HOST, "")
                setString(KEY_LIBRARY_LAN_CLIENT_CODE, "")
                setString(KEY_LIBRARY_LAN_CLIENT_NAME, "")
            } else {
                setString(KEY_LIBRARY_LAN_CLIENT_HOST, endpoint.host.trim())
                setInt(KEY_LIBRARY_LAN_CLIENT_PORT, endpoint.port.coerceIn(1, 65535))
                setString(KEY_LIBRARY_LAN_CLIENT_CODE, endpoint.accessCode.trim())
                setString(KEY_LIBRARY_LAN_CLIENT_NAME, endpoint.serverName.trim())
            }
        }
    }

    fun loadLocalExternalPage(key: String): Int =
        settings.int(KEY_LOCAL_PROGRESS_PREFIX + hashKey(key))?.coerceAtLeast(0) ?: 0

    fun saveLocalExternalPage(key: String, pageIndex: Int) {
        settings.setInt(KEY_LOCAL_PROGRESS_PREFIX + hashKey(key), pageIndex.coerceAtLeast(0))
    }

    fun loadLocalExternalBookmarks(key: String): List<Int> =
        settings.string(KEY_LOCAL_BOOKMARKS_PREFIX + hashKey(key))
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { idx -> idx >= 0 } }
            ?.distinct()
            ?.sorted()
            ?: emptyList()

    fun saveLocalExternalBookmarks(key: String, bookmarks: List<Int>) {
        val encoded = bookmarks.filter { it >= 0 }.distinct().sorted().joinToString(",")
        settings.setString(KEY_LOCAL_BOOKMARKS_PREFIX + hashKey(key), encoded)
    }

    private fun hashKey(raw: String): String {
        // Stable FNV-1a 64-bit hash so local settings never store raw paths or sealed filenames in plaintext
        var hash = -3750763034362895579L // 0xcbf29ce484222325
        for (ch in raw) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L
        }
        return hash.toULong().toString(16)
    }
}

private val comicContinueIgnoreJson = Json { ignoreUnknownKeys = true }

/**
 * Holds excluded/hidden « Continue Reading » entries with LWW timestamps and syncs them through
 * Google Drive (`comics-state.json`) via [ComicContinueIgnoreSyncBridge].
 */
class ComicContinueIgnoreStore(
    private val preferences: ComicReaderPreferences?,
    private val clock: Clock = Clock.System,
    private val onChanged: () -> Unit = {},
) : ComicContinueIgnoreSyncBridge {

    private val entriesState = MutableStateFlow(loadInitialEntries())
    private val ignoredKeysState = MutableStateFlow(activeKeysOf(entriesState.value))
    val ignoredKeys: StateFlow<Set<String>> = ignoredKeysState

    private fun loadInitialEntries(): Map<String, ComicContinueIgnoreDto> {
        val prefs = preferences ?: return emptyMap()
        val map = LinkedHashMap<String, ComicContinueIgnoreDto>()
        val syncedRaw = prefs.loadContinueIgnoredSyncJson()
        if (syncedRaw != null) {
            val decoded = runCatching {
                comicContinueIgnoreJson.decodeFromString(
                    ListSerializer(ComicContinueIgnoreDto.serializer()),
                    syncedRaw,
                )
            }.getOrDefault(emptyList())
            for (dto in decoded) {
                if (dto.key.isNotBlank()) map[dto.key] = dto
            }
        }
        val legacyKeys = prefs.loadContinueIgnored()
        if (legacyKeys.isNotEmpty()) {
            val now = clock.now().toEpochMilliseconds()
            var migrated = false
            for (key in legacyKeys) {
                if (key !in map) {
                    map[key] = ComicContinueIgnoreDto(
                        key = key,
                        ignored = true,
                        updatedAt = now,
                    )
                    migrated = true
                }
            }
            if (migrated) {
                persistEntries(map, prefs)
            }
        }
        return map
    }

    private fun activeKeysOf(map: Map<String, ComicContinueIgnoreDto>): Set<String> =
        map.values.asSequence().filter { it.ignored }.map { it.key }.toCollection(LinkedHashSet())

    private fun persistEntries(
        map: Map<String, ComicContinueIgnoreDto>,
        prefs: ComicReaderPreferences?,
    ) {
        if (prefs == null) return
        val sorted = map.values.sortedBy { it.key }
        val encoded = runCatching {
            comicContinueIgnoreJson.encodeToString(
                ListSerializer(ComicContinueIgnoreDto.serializer()),
                sorted,
            )
        }.getOrNull()
        if (encoded != null) prefs.saveContinueIgnoredSyncJson(encoded)
        prefs.saveContinueIgnored(activeKeysOf(map))
    }

    fun setIgnoredKeys(next: Set<String>) {
        val current = entriesState.value
        val activeBefore = activeKeysOf(current)
        if (next == activeBefore) return
        val now = clock.now().toEpochMilliseconds()
        val updated = LinkedHashMap(current)
        for (added in next - activeBefore) {
            if (added.isBlank()) continue
            updated[added] = ComicContinueIgnoreDto(
                key = added,
                ignored = true,
                updatedAt = now,
            )
        }
        val removed = activeBefore - next
        if (removed.isNotEmpty()) {
            val removedSuffixes = removed.mapNotNull(::externalSeriesRelativeSuffix).toSet()
            for (rem in removed) {
                updated[rem] = ComicContinueIgnoreDto(
                    key = rem,
                    ignored = false,
                    updatedAt = now,
                )
            }
            if (removedSuffixes.isNotEmpty()) {
                for ((k, dto) in current) {
                    if (dto.ignored && externalSeriesRelativeSuffix(k) in removedSuffixes) {
                        updated[k] = ComicContinueIgnoreDto(
                            key = k,
                            ignored = false,
                            updatedAt = now,
                        )
                    }
                }
            }
        }
        entriesState.value = updated
        ignoredKeysState.value = activeKeysOf(updated)
        persistEntries(updated, preferences)
        onChanged()
    }

    override suspend fun exportLocalContinueIgnored(): List<ComicContinueIgnoreDto> =
        entriesState.value.values.sortedBy { it.key }

    override suspend fun applyMergedContinueIgnored(
        merged: List<ComicContinueIgnoreDto>,
    ): Boolean {
        val nextMap = LinkedHashMap<String, ComicContinueIgnoreDto>(merged.size)
        for (dto in merged.sortedBy { it.key }) {
            if (dto.key.isNotBlank()) nextMap[dto.key] = dto
        }
        if (nextMap == entriesState.value) return false
        entriesState.value = nextMap
        ignoredKeysState.value = activeKeysOf(nextMap)
        persistEntries(nextMap, preferences)
        return true
    }
}

private val comicReadingOrdersJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Holds saved comic reading orders with LWW timestamps and deletion tombstones, persisted in
 * [ComicReaderPreferences] and synced through Google Drive (`comics-state.json`) via
 * [ComicReadingOrderSyncBridge].
 */
class ComicReadingOrderStore(
    private val preferences: ComicReaderPreferences?,
    private val clock: Clock = Clock.System,
    private val onChanged: () -> Unit = {},
) : ComicReadingOrderSyncBridge {

    private val allOrdersState = MutableStateFlow(loadInitialOrders())
    private val liveOrdersState = MutableStateFlow(liveOrdersOf(allOrdersState.value))
    val readingOrders: StateFlow<List<ComicReadingOrderDto>> = liveOrdersState

    private fun loadInitialOrders(): Map<String, ComicReadingOrderDto> {
        val raw = preferences?.loadReadingOrdersJson() ?: return emptyMap()
        val decoded = runCatching {
            comicReadingOrdersJson.decodeFromString(
                ListSerializer(ComicReadingOrderDto.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
        val map = LinkedHashMap<String, ComicReadingOrderDto>(decoded.size)
        for (order in decoded) {
            if (order.id.isNotBlank()) map[order.id] = order
        }
        return map
    }

    private fun liveOrdersOf(map: Map<String, ComicReadingOrderDto>): List<ComicReadingOrderDto> =
        map.values
            .filter { it.deletedAt == null }
            .sortedWith(
                compareByDescending<ComicReadingOrderDto> { it.updatedAt }
                    .thenBy { it.title.lowercase() },
            )

    private fun persist(map: Map<String, ComicReadingOrderDto>) {
        val prefs = preferences ?: return
        val encoded = runCatching {
            comicReadingOrdersJson.encodeToString(
                ListSerializer(ComicReadingOrderDto.serializer()),
                map.values.sortedBy { it.id },
            )
        }.getOrNull() ?: return
        prefs.saveReadingOrdersJson(encoded)
    }

    private fun updateMap(next: Map<String, ComicReadingOrderDto>) {
        allOrdersState.value = next
        liveOrdersState.value = liveOrdersOf(next)
        persist(next)
        onChanged()
    }

    fun upsertOrder(order: ComicReadingOrderDto) {
        if (order.id.isBlank()) return
        val now = clock.now().toEpochMilliseconds()
        val stamped = order.copy(updatedAt = now, deletedAt = null)
        val next = LinkedHashMap(allOrdersState.value)
        next[stamped.id] = stamped
        updateMap(next)
    }

    fun deleteOrder(orderId: String) {
        val existing = allOrdersState.value[orderId] ?: return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap(allOrdersState.value)
        next[orderId] = existing.copy(entries = emptyList(), updatedAt = now, deletedAt = now)
        updateMap(next)
    }

    fun setEntryMarkedRead(orderId: String, entryUid: String, isRead: Boolean) {
        val existing = allOrdersState.value[orderId] ?: return
        if (existing.deletedAt != null) return
        val updatedEntries = existing.entries.map { entry ->
            if (entry.uid == entryUid) entry.copy(markedRead = isRead) else entry
        }
        if (updatedEntries == existing.entries) return
        val now = clock.now().toEpochMilliseconds()
        val next = LinkedHashMap(allOrdersState.value)
        next[orderId] = existing.copy(entries = updatedEntries, updatedAt = now)
        updateMap(next)
    }

    override suspend fun exportLocalReadingOrders(): List<ComicReadingOrderDto> =
        allOrdersState.value.values.sortedBy { it.id }

    override suspend fun applyMergedReadingOrders(merged: List<ComicReadingOrderDto>): Boolean {
        val nextMap = LinkedHashMap<String, ComicReadingOrderDto>(merged.size)
        for (order in merged.sortedBy { it.id }) {
            if (order.id.isNotBlank()) nextMap[order.id] = order
        }
        if (nextMap == allOrdersState.value) return false
        allOrdersState.value = nextMap
        liveOrdersState.value = liveOrdersOf(nextMap)
        persist(nextMap)
        return true
    }
}
