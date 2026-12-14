package com.melanoxy.noteelus.data.capture.clipboard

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

    init {
        if (!deferInitialLoad) {
            ensureLoaded()
        }
    }

    fun ensureLoaded() = synchronized(lock) {
        if (loaded) return
        loaded = true
        loadFromDiskLocked()
    }

    fun recordText(
        rawText: String,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        if (rawText.isEmpty()) return null
        val trimmed = rawText.trim()
        val kind = if (isSingleHttpUrl(trimmed)) ClipboardItemKind.URL else ClipboardItemKind.TEXT
        val hash = sha256("text:$rawText")
        return synchronized(lock) {
            ensureLoaded()
            upsertLocked(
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
        }
    }

    fun recordImage(
        pngBytes: ByteArray,
        width: Int,
        height: Int,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        if (pngBytes.isEmpty()) return null
        val hash = sha256Bytes(pngBytes)
        return synchronized(lock) {
            ensureLoaded()
            val existing = entries.firstOrNull { it.contentHash == hash }
            val imageName = existing?.imageFileName ?: "${UUID.randomUUID()}.png"
            if (existing == null || !File(mediaDir, imageName).isFile) {
                mediaDir.mkdirs()
                atomicWriteBytes(File(mediaDir, imageName), pngBytes)
            }
            upsertLocked(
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
        }
    }

    fun recordFiles(
        paths: List<String>,
        sourceApp: String? = null,
        sourceBundleId: String? = null,
    ): ClipboardEntry? {
        val normalized = paths.map { it.trim() }.filter { it.isNotEmpty() }
        if (normalized.isEmpty()) return null
        val hash = sha256("files:" + normalized.joinToString("\n"))
        return synchronized(lock) {
            ensureLoaded()
            upsertLocked(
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
        }
    }

    fun togglePin(entryId: String): ClipboardEntry? = synchronized(lock) {
        ensureLoaded()
        val idx = entries.indexOfFirst { it.id == entryId }
        if (idx < 0) return null
        val updated = entries[idx].copy(isPinned = !entries[idx].isPinned)
        entries[idx] = updated
        sortAndTrimLocked()
        persistLocked()
        updated
    }

    fun delete(entryId: String): Boolean = synchronized(lock) {
        ensureLoaded()
        val idx = entries.indexOfFirst { it.id == entryId }
        if (idx < 0) return false
        val removed = entries.removeAt(idx)
        deleteMediaIfUnusedLocked(removed.imageFileName)
        persistLocked()
        true
    }

    fun clearUnpinned() = synchronized(lock) {
        ensureLoaded()
        val removed = entries.filter { !it.isPinned }
        entries.removeAll { !it.isPinned }
        removed.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
        persistLocked()
    }

    fun clearAll() = synchronized(lock) {
        ensureLoaded()
        val removed = entries.toList()
        entries.clear()
        removed.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
        persistLocked()
    }

    fun enforceLimit() = synchronized(lock) {
        sortAndTrimLocked()
        persistLocked()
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

    private fun upsertLocked(
        contentHash: String,
        buildNew: () -> ClipboardEntry,
        sourceApp: String?,
        sourceBundleId: String?,
    ): ClipboardEntry {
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
        sortAndTrimLocked()
        persistLocked()
        return result
    }

    private fun sortAndTrimLocked() {
        val pinned = entries.filter { it.isPinned }.sortedByDescending { it.createdAtMs }
        val unpinnedAll = entries.filter { !it.isPinned }.sortedByDescending { it.createdAtMs }
        val cap = maxUnpinnedItems().coerceIn(10, 5000)
        val keptUnpinned = unpinnedAll.take(cap)
        val evicted = if (unpinnedAll.size > cap) unpinnedAll.drop(cap) else emptyList()
        entries.clear()
        entries.addAll(pinned)
        entries.addAll(keptUnpinned)
        evicted.forEach { deleteMediaIfUnusedLocked(it.imageFileName) }
    }

    private fun deleteMediaIfUnusedLocked(imageFileName: String?) {
        if (imageFileName.isNullOrBlank()) return
        if (entries.none { it.imageFileName == imageFileName }) {
            runCatching { File(mediaDir, imageFileName).delete() }
        }
    }

    private fun loadFromDiskLocked() {
        if (!indexFile.isFile) return
        val loaded = runCatching {
            json.decodeFromString<List<ClipboardEntry>>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return
        entries.clear()
        entries.addAll(loaded)
        sortAndTrimLocked()
        _entriesFlow.value = entries.toList()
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
