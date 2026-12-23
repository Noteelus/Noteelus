package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val VECTORS_BIN_MAGIC = 0x4E434C56 // 'NCLV'
private const val VECTORS_BIN_FORMAT = 1

private data class ClipboardVectorRecord(
    val entryId: String,
    val contentHash: String,
    val modelVersion: String,
    val vectorBytes: ByteArray,
)

/**
 * Strictly local semantic vector store for Maccy clipboard history (`<appDataDir>/clipboard-history/vectors.bin`).
 * Never synced to Google Drive; pruned immediately when clipboard entries expire or are cleared.
 */
class ClipboardSemanticIndex(
    private val baseDir: File,
    private val storeProvider: () -> ClipboardHistoryStore?,
    private val imageFileProvider: (ClipboardEntry) -> File?,
    private val settingsStore: SemanticSettingsStore,
    private val modelManager: SemanticModelManager,
    private val engine: OnnxEmbeddingGemmaEngine,
    private val scope: CoroutineScope,
    deferInitialLoad: Boolean = false,
) {
    private val mutex = Mutex()
    private val vectorsFile = File(baseDir, "vectors.bin")
    private val records = LinkedHashMap<String, ClipboardVectorRecord>()
    private var observerJob: Job? = null
    private var indexJob: Job? = null

    @Volatile
    private var loaded = false

    init {
        if (!deferInitialLoad) {
            loadFromDisk()
            loaded = true
        }
    }

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (!loaded) {
                withContext(Dispatchers.IO) { loadFromDisk() }
                loaded = true
            }
        }
    }

    fun start() {
        observerJob?.cancel()
        val store = storeProvider() ?: return
        observerJob = scope.launch {
            combine(
                store.entriesFlow,
                settingsStore.configFlow,
                modelManager.packStatesFlow,
            ) { entries, _, _ -> entries }
                .collectLatest { entries ->
                    indexJob?.cancel()
                    indexJob = scope.launch {
                        delay(500L)
                        runCatching { syncWithEntries(entries) }
                            .onFailure { if (it is CancellationException) throw it }
                    }
                }
        }
    }

    fun stop() {
        observerJob?.cancel()
        indexJob?.cancel()
        observerJob = null
        indexJob = null
    }

    suspend fun searchSemantic(
        query: String,
        entries: List<ClipboardEntry>,
        topK: Int = 20,
        minScore: Float = 0.62f,
    ): Map<String, Float> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || entries.isEmpty()) return emptyMap()
        val cfg = settingsStore.current
        if (!cfg.enabled) return emptyMap()
        val packs = modelManager.packStatesFlow.value
        if (packs[SemanticPackKind.TEXT] !is SemanticPackState.Installed) return emptyMap()
        val version = cfg.installedVersion ?: return emptyMap()
        ensureLoaded()

        val queryVec = runCatching { engine.embedQuery(trimmed) }.getOrNull() ?: return emptyMap()
        return mutex.withLock {
            val allowedIds = entries.mapTo(HashSet()) { it.id }
            val allScored = ArrayList<Pair<String, Float>>()
            for (rec in records.values) {
                if (rec.entryId !in allowedIds || rec.modelVersion != version) continue
                val sim = SemanticVectorCodec.dotProductQuantized(queryVec, rec.vectorBytes)
                allScored += rec.entryId to sim
            }
            val cutoff = SemanticRanking.adaptiveSearchCutoff(
                allCandidateScores = allScored.map { it.second },
                baseFloor = minScore,
            )
            allScored
                .asSequence()
                .filter { it.second >= cutoff }
                .sortedByDescending { it.second }
                .take(topK)
                .toMap()
        }
    }

    internal suspend fun syncWithEntries(entries: List<ClipboardEntry>) = withContext(Dispatchers.Default) {
        ensureLoaded()
        val cfg = settingsStore.current
        val packs = modelManager.packStatesFlow.value
        val textReady = cfg.enabled && packs[SemanticPackKind.TEXT] is SemanticPackState.Installed
        val visionReady = textReady && cfg.visionEnabled && packs[SemanticPackKind.VISION] is SemanticPackState.Installed
        val version = cfg.installedVersion

        val activeIds = entries.mapTo(HashSet()) { it.id }
        var dirty = false
        val toCompute = mutableListOf<ClipboardEntry>()

        mutex.withLock {
            val removed = records.keys.filter { it !in activeIds }
            if (removed.isNotEmpty()) {
                removed.forEach { records.remove(it) }
                dirty = true
            }
            if (textReady && version != null) {
                for (entry in entries) {
                    val existing = records[entry.id]
                    if (existing != null && existing.contentHash == entry.contentHash && existing.modelVersion == version) {
                        continue
                    }
                    when (entry.kind) {
                        ClipboardItemKind.TEXT, ClipboardItemKind.URL -> if (!entry.text.isNullOrBlank()) toCompute += entry
                        ClipboardItemKind.IMAGE -> if (visionReady) toCompute += entry
                        ClipboardItemKind.FILES -> if (entry.filePaths.isNotEmpty()) toCompute += entry
                    }
                }
            }
        }

        if (textReady && version != null) {
            for (entry in toCompute) {
                val vec: FloatArray? = when (entry.kind) {
                    ClipboardItemKind.TEXT, ClipboardItemKind.URL -> {
                        val txt = entry.text?.take(4_000) ?: continue
                        runCatching { engine.embedDocument(entry.sourceApp, txt) }.getOrNull()
                    }
                    ClipboardItemKind.IMAGE -> {
                        val file = imageFileProvider(entry)?.takeIf { it.isFile } ?: continue
                        val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                        val imgTitle = SemanticTextChunker.cleanSemanticAttachmentTitle(
                            displayName = entry.sourceApp,
                            legends = emptyList(),
                        )
                        runCatching { engine.embedImage(bytes, title = imgTitle) }.getOrNull()
                    }
                    ClipboardItemKind.FILES -> {
                        val names = entry.filePaths.joinToString("\n") { it.substringAfterLast('/').substringAfterLast('\\') }
                        runCatching { engine.embedDocument(entry.sourceApp, names) }.getOrNull()
                    }
                }
                if (vec != null) {
                    val quantized = SemanticVectorCodec.quantizeInt8(vec)
                    mutex.withLock {
                        records[entry.id] = ClipboardVectorRecord(
                            entryId = entry.id,
                            contentHash = entry.contentHash,
                            modelVersion = version,
                            vectorBytes = quantized,
                        )
                    }
                    dirty = true
                }
            }
        }

        if (dirty) {
            persistToDisk()
        }
    }

    private fun loadFromDisk() {
        if (!vectorsFile.isFile) return
        runCatching {
            DataInputStream(vectorsFile.inputStream().buffered()).use { dis ->
                val magic = dis.readInt()
                val fmt = dis.readInt()
                if (magic != VECTORS_BIN_MAGIC || fmt != VECTORS_BIN_FORMAT) return
                val count = dis.readInt()
                repeat(count) {
                    val id = dis.readUTF()
                    val hash = dis.readUTF()
                    val ver = dis.readUTF()
                    val len = dis.readInt()
                    if (len <= 0 || len > 4096) return
                    val bytes = ByteArray(len)
                    dis.readFully(bytes)
                    records[id] = ClipboardVectorRecord(id, hash, ver, bytes)
                }
            }
        }
    }

    private suspend fun persistToDisk() = withContext(Dispatchers.IO) {
        val snapshot = mutex.withLock { records.values.toList() }
        val baos = ByteArrayOutputStream(snapshot.size * 320 + 16)
        DataOutputStream(baos).use { dos ->
            dos.writeInt(VECTORS_BIN_MAGIC)
            dos.writeInt(VECTORS_BIN_FORMAT)
            dos.writeInt(snapshot.size)
            for (rec in snapshot) {
                dos.writeUTF(rec.entryId)
                dos.writeUTF(rec.contentHash)
                dos.writeUTF(rec.modelVersion)
                dos.writeInt(rec.vectorBytes.size)
                dos.write(rec.vectorBytes)
            }
        }
        baseDir.mkdirs()
        val tmp = File(baseDir, "${vectorsFile.name}.tmp")
        tmp.writeBytes(baos.toByteArray())
        try {
            Files.move(tmp.toPath(), vectorsFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), vectorsFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
