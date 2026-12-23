package com.melanoxy.noteelus.core.platform.clipboard

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

class ClipboardHistoryStore(
    private val baseDir: File,
    private val maxUnpinnedItems: () -> Int = { 200 },
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    deferInitialLoad: Boolean = false,
    private val onEntriesRemoved: (removed: List<ClipboardEntry>, remaining: List<ClipboardEntry>) -> Unit = { _, _ -> },
) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }
    private val indexFile = File(baseDir, "index.json")
    private val mediaDir = File(baseDir, "media")

    private val entries = mutableListOf<ClipboardEntry>()
    private val _entriesFlow = MutableStateFlow<List<ClipboardEntry>>(emptyList())
    val entriesFlow: StateFlow<List<ClipboardEntry>> = _entriesFlow.asStateFlow()

    @Volatile
    private var loaded = false

    val isLoaded: Boolean
        get() = loaded

    init {
        if (!deferInitialLoad) {
            ensureLoaded()
        }
    }

    fun ensureLoaded() {
        var removed: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            if (loaded) return
            loaded = true
            removed = loadFromDiskLocked()
            if (removed.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(removed, remaining)
    }

    fun recordText(
        rawText: String,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        if (rawText.isEmpty()) return null
        ensureLoaded()
        val trimmed = rawText.trim()
        val kind = if (isSingleHttpUrl(trimmed)) ClipboardItemKind.URL else ClipboardItemKind.TEXT
        val hash = sha256("text:$rawText")
        var result: ClipboardEntry? = null
        var evicted: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            val (entry, removed) = upsertLocked(
                contentHash = hash,
                buildNew = {
                    ClipboardEntry(
                        id = UUID.randomUUID().toString(),
                        kind = kind,
                        text = rawText,
                        sourceApp = sourceApp,
                        sourceBundleId = sourceBundleId,
                        createdAtMs = nowMs(),
                        isPinned = false,
                        contentHash = hash,
                    )
                },
                sourceApp = sourceApp,
                sourceBundleId = sourceBundleId,
            )
            result = entry
            evicted = removed
            if (evicted.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(evicted, remaining)
        return result
    }

    fun recordImage(
        pngBytes: ByteArray,
        width: Int,
        height: Int,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        if (pngBytes.isEmpty()) return null
        ensureLoaded()
        val hash = sha256Bytes(pngBytes)
        var result: ClipboardEntry? = null
        var evicted: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            val existing = entries.firstOrNull { it.contentHash == hash }
            val imageName = existing?.imageFileName ?: "${UUID.randomUUID()}.png"
            if (existing == null || !File(mediaDir, imageName).isFile) {
                mediaDir.mkdirs()
                atomicWriteBytes(File(mediaDir, imageName), pngBytes)
            }
            val (entry, removed) = upsertLocked(
                contentHash = hash,
                buildNew = {
                    ClipboardEntry(
                        id = UUID.randomUUID().toString(),
                        kind = ClipboardItemKind.IMAGE,
                        imageFileName = imageName,
                        imageWidth = width,
                        imageHeight = height,
                        sourceApp = sourceApp,
                        sourceBundleId = sourceBundleId,
                        createdAtMs = nowMs(),
                        isPinned = false,
                        contentHash = hash,
                    )
                },
                sourceApp = sourceApp,
                sourceBundleId = sourceBundleId,
            )
            result = entry
            evicted = removed
            if (evicted.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(evicted, remaining)
        return result
    }

    fun recordFiles(
        paths: List<String>,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        val normalized = paths.map { it.trim() }.filter { it.isNotEmpty() }
        if (normalized.isEmpty()) return null
        ensureLoaded()
        val hash = sha256("files:" + normalized.joinToString("\n"))
        var result: ClipboardEntry? = null
        var evicted: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            val (entry, removed) = upsertLocked(
                contentHash = hash,
                buildNew = {
                    ClipboardEntry(
                        id = UUID.randomUUID().toString(),
                        kind = ClipboardItemKind.FILES,
                        filePaths = normalized,
                        sourceApp = sourceApp,
                        sourceBundleId = sourceBundleId,
                        createdAtMs = nowMs(),
                        isPinned = false,
                        contentHash = hash,
                    )
                },
                sourceApp = sourceApp,
                sourceBundleId = sourceBundleId,
            )
            result = entry
            evicted = removed
            if (evicted.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(evicted, remaining)
        return result
    }

    fun togglePin(entryId: String): ClipboardEntry? {
        ensureLoaded()
        var updated: ClipboardEntry? = null
        var evicted: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            val idx = entries.indexOfFirst { it.id == entryId }
            if (idx < 0) return null
            val toggled = entries[idx].copy(isPinned = !entries[idx].isPinned)
            entries[idx] = toggled
            evicted = sortAndTrimLocked()
            persistLocked()
            updated = toggled
            if (evicted.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(evicted, remaining)
        return updated
    }

    fun delete(entryId: String): Boolean {
        ensureLoaded()
        var removedEntry: ClipboardEntry? = null
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            val idx = entries.indexOfFirst { it.id == entryId }
            if (idx < 0) return false
            val removed = entries.removeAt(idx)
            deleteMediaIfUnusedLocked(removed.imageFileName)
            persistLocked()
            removedEntry = removed
            remaining = entries.toList()
        }
        removedEntry?.let { notifyEntriesRemoved(listOf(it), remaining) }
        return true
    }

    fun clearUnpinned() {
        ensureLoaded()
        var removed: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            removed = entries.filter { !it.isPinned }
            entries.removeAll { !it.isPinned }
            removed.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
            persistLocked()
            if (removed.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(removed, remaining)
    }

    fun clearAll() {
        ensureLoaded()
        var removed: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            removed = entries.toList()
            entries.clear()
            removed.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
            persistLocked()
        }
        notifyEntriesRemoved(removed, emptyList())
    }

    fun enforceLimit() {
        var evicted: List<ClipboardEntry> = emptyList()
        var remaining: List<ClipboardEntry> = emptyList()
        synchronized(lock) {
            evicted = sortAndTrimLocked()
            persistLocked()
            if (evicted.isNotEmpty()) {
                remaining = entries.toList()
            }
        }
        notifyEntriesRemoved(evicted, remaining)
    }

    fun imageFileOf(entry: ClipboardEntry): File? {
        val name = entry.imageFileName ?: return null
        return File(mediaDir, name).takeIf { it.isFile }
    }

    fun search(query: String, list: List<ClipboardEntry> = entriesFlow.value): List<ClipboardEntry> {
        val q = query.trim()
        if (q.isEmpty()) return list
        return list.mapNotNull { entry ->
            val score = fuzzyScore(entry, q) ?: return@mapNotNull null
            entry to score
        }.sortedWith(
            compareByDescending<Pair<ClipboardEntry, Int>> { it.first.isPinned }
                .thenByDescending { it.second }
                .thenByDescending { it.first.createdAtMs }
        ).map { it.first }
    }

    private fun notifyEntriesRemoved(
        removed: List<ClipboardEntry>,
        remaining: List<ClipboardEntry>,
    ) {
        if (removed.isEmpty()) return
        runCatching { onEntriesRemoved(removed, remaining) }
    }

    private fun upsertLocked(
        contentHash: String,
        buildNew: () -> ClipboardEntry,
        sourceApp: String?,
        sourceBundleId: String?,
    ): Pair<ClipboardEntry, List<ClipboardEntry>> {
        val now = nowMs()
        val idx = entries.indexOfFirst { it.contentHash == contentHash }
        val result = if (idx >= 0) {
            val prev = entries.removeAt(idx)
            prev.copy(
                createdAtMs = now,
                sourceApp = sourceApp ?: prev.sourceApp,
                sourceBundleId = sourceBundleId ?: prev.sourceBundleId,
            )
        } else {
            buildNew()
        }
        entries.add(0, result)
        val evicted = sortAndTrimLocked()
        persistLocked()
        return result to evicted
    }

    private fun sortAndTrimLocked(): List<ClipboardEntry> {
        val pinned = entries.filter { it.isPinned }.sortedByDescending { it.createdAtMs }
        val unpinnedAll = entries.filter { !it.isPinned }.sortedByDescending { it.createdAtMs }
        val cap = maxUnpinnedItems().coerceIn(10, 5000)
        val keptUnpinned = unpinnedAll.take(cap)
        val evicted = if (unpinnedAll.size > cap) unpinnedAll.drop(cap) else emptyList()
        entries.clear()
        entries.addAll(pinned)
        entries.addAll(keptUnpinned)
        evicted.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
        return evicted
    }

    private fun deleteMediaIfUnusedLocked(imageFileName: String?) {
        if (imageFileName.isNullOrBlank()) return
        if (entries.none { it.imageFileName == imageFileName }) {
            runCatching { File(mediaDir, imageFileName).delete() }
        }
    }

    private fun pruneOrphanMediaFilesLocked() {
        if (!mediaDir.isDirectory) return
        val referenced = entries.mapNotNullTo(HashSet()) { it.imageFileName }
        for (file in mediaDir.listFiles().orEmpty()) {
            val isOrphan = runCatching {
                file.isFile && !Files.isSymbolicLink(file.toPath()) && file.name !in referenced
            }.getOrDefault(false)
            if (isOrphan) {
                runCatching { file.delete() }
            }
        }
    }

    private fun loadFromDiskLocked(): List<ClipboardEntry> {
        if (!indexFile.isFile) {
            pruneOrphanMediaFilesLocked()
            return emptyList()
        }
        val loaded = runCatching {
            json.decodeFromString<List<ClipboardEntry>>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()
        entries.clear()
        entries.addAll(loaded)
        val evicted = sortAndTrimLocked()
        pruneOrphanMediaFilesLocked()
        _entriesFlow.value = entries.toList()
        return evicted
    }

    private fun persistLocked() {
        _entriesFlow.value = entries.toList()
        runCatching {
            baseDir.mkdirs()
            val encoded = json.encodeToString(entries.toList())
            atomicWriteBytes(indexFile, encoded.toByteArray(Charsets.UTF_8))
        }
    }

    private fun atomicWriteBytes(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun isSingleHttpUrl(s: String): Boolean {
        if (s.isEmpty() || '\n' in s || '\r' in s || ' ' in s) return false
        return s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)
    }

    private fun fuzzyScore(entry: ClipboardEntry, query: String): Int? {
        val haystack = buildString {
            entry.text?.let { append(it) }
            if (entry.filePaths.isNotEmpty()) {
                if (isNotEmpty()) append(' ')
                append(entry.filePaths.joinToString(" "))
            }
            entry.sourceApp?.let {
                if (isNotEmpty()) append(' ')
                append(it)
            }
            if (entry.kind == ClipboardItemKind.IMAGE) {
                if (isNotEmpty()) append(' ')
                append("image ${entry.imageWidth}x${entry.imageHeight}")
            }
        }
        if (haystack.isEmpty()) return null
        val qLower = query.lowercase()
        val hLower = haystack.lowercase()
        val directIdx = hLower.indexOf(qLower)
        if (directIdx >= 0) {
            return 10_000 - directIdx.coerceAtMost(5_000)
        }
        // Fuzzy subsequence match
        var qi = 0
        var lastMatch = -1
        var gapPenalty = 0
        for (hi in hLower.indices) {
            if (hLower[hi] == qLower[qi]) {
                if (lastMatch >= 0) gapPenalty += (hi - lastMatch - 1)
                lastMatch = hi
                qi++
                if (qi == qLower.length) {
                    return (2_000 - gapPenalty).coerceAtLeast(1)
                }
            }
        }
        return null
    }

    private fun sha256(s: String): String = sha256Bytes(s.toByteArray(Charsets.UTF_8))

    private fun sha256Bytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
