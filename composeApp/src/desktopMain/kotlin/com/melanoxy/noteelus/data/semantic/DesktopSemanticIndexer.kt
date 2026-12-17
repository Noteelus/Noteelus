package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.data.drive.asThreadSafeSource
import com.melanoxy.noteelus.data.drive.md5Hex
import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.SemanticVectorDao
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.holdsItsText
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_AUDIO
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_IMAGE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_TEXT
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_VIDEO
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.mcp.extractAttachmentTextFromBytes
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.GalleryKind
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.galleryKindOf
import com.melanoxy.noteelus.data.services.memoryForAnImport
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.notee.noteeMapEmbedsIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import kotlin.time.Clock

private const val INDEX_DEBOUNCE_MILLIS = 1_500L
private const val MAX_PLAIN_TEXT_INDEX_BYTES = 512 * 1024
private val STRUCTURED_DOC_EXTENSIONS = setOf("pdf", "docx", "odt", "rtf", "html", "htm", "xhtml")
private val TEXT_ATTACHMENT_EXTENSIONS = setOf(
    "pdf", "docx", "odt", "rtf", "html", "htm", "xhtml",
    "txt", "md", "markdown", "json", "csv", "tsv", "xml", "yaml", "yml",
)

private data class IndexTargetNote(
    val note: NoteEntity,
    val spaceUuid: String,
    val containerUuid: String?, // null for plain
    val isEncrypted: Boolean,
)

private data class IndexTargetAttachment(
    val storedName: String,
    val displayName: String,
    val legend: String?,
    val spaceUuid: String,
    val containerUuid: String?, // null for plain
    val isEncrypted: Boolean,
)

/**
 * Incremental background indexer on Desktop for plain notes/attachments and unlocked encrypted containers.
 * Strictly skips `isKeychain` containers and trashed notes; pauses when `AppLock` is locked.
 */
class DesktopSemanticIndexer(
    private val noteRepository: NoteRepository,
    private val vectorDao: SemanticVectorDao,
    private val documentFileDao: DocumentFileDao?,
    private val storage: FileStorageManager,
    private val vault: ContainerVault?,
    private val appLock: AppLock?,
    private val mediaEditorEngine: MediaEditorEngine?,
    private val settingsStore: SemanticSettingsStore,
    private val modelManager: SemanticModelManager,
    private val engine: OnnxEmbeddingGemmaEngine,
    private val driveSyncService: SemanticDriveSyncService?,
    private val driveLocalMediaVersion: StateFlow<Long>? = null,
    private val lanLocalMediaVersion: StateFlow<Long>? = null,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    private val indexMutex = Mutex()
    private var observerJob: Job? = null
    private var scheduledJob: Job? = null

    private val _progress = MutableStateFlow(SemanticIndexProgress())
    val progressFlow: StateFlow<SemanticIndexProgress> = _progress.asStateFlow()

    fun start() {
        observerJob?.cancel()
        observerJob = scope.launch {
            val lockFlow = appLock?.state ?: MutableStateFlow(null)
            val vaultFlow = vault?.state ?: MutableStateFlow(null)
            val driveMediaFlow = driveLocalMediaVersion ?: MutableStateFlow(0L)
            val lanMediaFlow = lanLocalMediaVersion ?: MutableStateFlow(0L)
            combine(
                noteRepository.getSpacesTreeFlow(),
                settingsStore.configFlow,
                modelManager.packStatesFlow,
                vaultFlow,
                lockFlow,
            ) { _, _, _, _, _ -> Unit }
                .combine(combine(driveMediaFlow, lanMediaFlow) { d, l -> d to l }) { _, _ -> Unit }
                .collectLatest {
                    scheduleIndex()
                }
        }
    }

    fun stop() {
        observerJob?.cancel()
        scheduledJob?.cancel()
        observerJob = null
        scheduledJob = null
    }

    fun scheduleIndex(immediate: Boolean = false, forceRebuild: Boolean = false) {
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            if (!immediate) delay(INDEX_DEBOUNCE_MILLIS)
            runCatching { indexOnce(forceRebuild = forceRebuild) }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun indexOnce(forceRebuild: Boolean = false) = indexMutex.withLock {
        val cfg = settingsStore.current
        if (!cfg.enabled) return@withLock
        if (appLock?.state?.value?.isLocked == true) return@withLock
        val packs = modelManager.packStatesFlow.value
        if (packs[SemanticPackKind.TEXT] !is SemanticPackState.Installed) return@withLock
        val modelVersion = cfg.installedVersion ?: return@withLock
        val visionReady = cfg.visionEnabled && packs[SemanticPackKind.VISION] is SemanticPackState.Installed
        val audioReady = cfg.audioEnabled && packs[SemanticPackKind.AUDIO] is SemanticPackState.Installed

        val tree = noteRepository.getSpacesTreeFlow().first()
        val fileNames: Map<String, String> = documentFileDao?.getAllDocumentFilesFlow()?.first()?.associate {
            it.filePath.substringAfterLast('/').substringAfterLast('\\') to it.fileName
        }.orEmpty()
        val (noteTargets, attachmentTargets, lockedContainerUuids) = collectTargets(tree, fileNames)

        val totalWork = noteTargets.size + attachmentTargets.size
        val existingRows = vectorDao.getAllLive()
        val existingByOwner = existingRows.groupBy { it.ownerKind to it.ownerUuid }

        val activeNoteUuids = noteTargets.mapTo(HashSet()) { (if (it.isEncrypted) SEMANTIC_OWNER_SEALED_NOTE else SEMANTIC_OWNER_NOTE) to it.note.uuid }
        val activeFileUuids = attachmentTargets.mapTo(HashSet()) { (if (it.isEncrypted) SEMANTIC_OWNER_SEALED_FILE else SEMANTIC_OWNER_FILE) to it.storedName }

        val now = clock.now().toEpochMilliseconds()
        var mutated = false

        // Mark deleted or stale-version plain/unlocked rows as tombstones
        val staleKeys = ArrayList<String>()
        for (row in existingRows) {
            if (row.containerUuid != null && row.containerUuid in lockedContainerUuids) {
                // Never touch rows belonging to currently locked encrypted containers!
                continue
            }
            val key = row.ownerKind to row.ownerUuid
            val isNoteOwner = row.ownerKind == SEMANTIC_OWNER_NOTE || row.ownerKind == SEMANTIC_OWNER_SEALED_NOTE
            val stillPresent = if (isNoteOwner) key in activeNoteUuids else key in activeFileUuids
            if (!stillPresent || row.modelVersion != modelVersion) {
                staleKeys += row.itemKey
            }
        }
        if (staleKeys.isNotEmpty()) {
            vectorDao.markDeletedByItemKeys(staleKeys, now)
            mutated = true
        }

        _progress.value = SemanticIndexProgress(isIndexing = true, indexedCount = 0, totalCount = totalWork)
        var processed = 0
        try {
            // 1. Index notes
            for (target in noteTargets) {
                if (appLock?.state?.value?.isLocked == true) break
                processed++
                val ownerKind = if (target.isEncrypted) SEMANTIC_OWNER_SEALED_NOTE else SEMANTIC_OWNER_NOTE
                val resolvedNote = if (target.note.holdsItsText) {
                    target.note
                } else {
                    noteRepository.withTheirTexts(listOf(target.note)).firstOrNull() ?: continue
                }
                val contentHash = sha256Hex("${modelVersion}|n3|${resolvedNote.title}|${resolvedNote.content}")
                val currentRows = existingByOwner[ownerKind to resolvedNote.uuid].orEmpty()
                if (!forceRebuild && currentRows.isNotEmpty() && currentRows.all { it.contentHash == contentHash && it.modelVersion == modelVersion }) {
                    continue
                }

                _progress.value = SemanticIndexProgress(
                    isIndexing = true,
                    indexedCount = processed,
                    totalCount = totalWork,
                    currentLabel = resolvedNote.title.ifBlank { null },
                )

                val chunks = SemanticTextChunker.chunkNote(resolvedNote.title, resolvedNote.content)
                if (chunks.isEmpty()) {
                    if (currentRows.isNotEmpty()) {
                        vectorDao.markDeletedByOwner(ownerKind, resolvedNote.uuid, now)
                        mutated = true
                    }
                    continue
                }

                val newEntities = ArrayList<SemanticVectorEntity>(chunks.size)
                for (chunk in chunks) {
                    val vec = engine.embedDocument(resolvedNote.title, chunk.text)
                    val quantized = SemanticVectorCodec.quantizeInt8(vec)
                    val itemKey = if (target.isEncrypted) {
                        "sealed-note:${target.containerUuid}:${resolvedNote.uuid}:${chunk.chunkIndex}"
                    } else {
                        "note:${resolvedNote.uuid}:${chunk.chunkIndex}"
                    }
                    val entity = buildEntity(
                        itemKey = itemKey,
                        ownerKind = ownerKind,
                        ownerUuid = resolvedNote.uuid,
                        spaceUuid = if (target.isEncrypted) null else target.spaceUuid,
                        containerUuid = target.containerUuid,
                        modality = SemanticModality.TEXT,
                        modelVersion = modelVersion,
                        contentHash = contentHash,
                        vectorBytes = quantized,
                        snippet = chunk.snippet,
                        lineNumber = chunk.lineNumber,
                        nowMillis = now,
                    ) ?: continue
                    newEntities += entity
                }

                val obsoleteKeys = currentRows.map { it.itemKey }.filter { k -> newEntities.none { it.itemKey == k } }
                if (obsoleteKeys.isNotEmpty()) {
                    vectorDao.markDeletedByItemKeys(obsoleteKeys, now)
                }
                if (newEntities.isNotEmpty()) {
                    vectorDao.upsertAll(newEntities)
                    mutated = true
                }
            }

            // 2. Index attachments (document text + optional Vision + optional Audio)
            for (att in attachmentTargets) {
                if (appLock?.state?.value?.isLocked == true) break
                processed++
                val kind = galleryKindOf(att.storedName)
                val ext = att.storedName.substringAfterLast('.', "").lowercase()
                val shouldIndex = when (kind) {
                    GalleryKind.Picture, GalleryKind.Gif -> visionReady
                    GalleryKind.Video -> visionReady || audioReady
                    GalleryKind.Sound -> audioReady
                    GalleryKind.Other -> ext in TEXT_ATTACHMENT_EXTENSIONS
                }
                val ownerKind = if (att.isEncrypted) SEMANTIC_OWNER_SEALED_FILE else SEMANTIC_OWNER_FILE
                val currentRows = existingByOwner[ownerKind to att.storedName].orEmpty()
                if (!shouldIndex) {
                    if (currentRows.isNotEmpty()) {
                        vectorDao.markDeletedByItemKeys(currentRows.map { it.itemKey }, now)
                        mutated = true
                    }
                    continue
                }

                val plainSourceFile = if (!att.isEncrypted) {
                    File("${storage.getStoragePath()}/${att.storedName}").takeIf { it.isFile && it.length() > 0L }
                } else {
                    null
                }
                val modalitySignature = when (kind) {
                    GalleryKind.Picture, GalleryKind.Gif -> "v=$visionReady"
                    GalleryKind.Video -> "v=$visionReady:a=$audioReady"
                    GalleryKind.Sound -> "a=$audioReady"
                    GalleryKind.Other -> "t=true"
                }

                var resolvedBytes: ByteArray? = null
                var plainPosterBytes: ByteArray? = null
                var sealedShownPath: String? = null
                val fingerprint: String = when (kind) {
                    GalleryKind.Video -> {
                        if (!att.isEncrypted) {
                            if (plainSourceFile != null) {
                                val fp = withContext(Dispatchers.IO) { fastFileFingerprint(plainSourceFile) }
                                "full|$fp"
                            } else if (visionReady && runCatching { storage.posterFileExists(att.storedName) }.getOrDefault(false)) {
                                val poster = runCatching { storage.readFile(storage.posterPathOf(att.storedName)) }.getOrNull()
                                if (poster == null || poster.isEmpty()) continue
                                plainPosterBytes = poster
                                "poster|${poster.size}|${md5Hex(poster)}"
                            } else {
                                continue
                            }
                        } else {
                            val poster = if (visionReady) {
                                val v = vault
                                v?.shownPosterPathOf(att.containerUuid!!, att.storedName)?.let { v.openPicture(it) }
                            } else {
                                null
                            }
                            val shownPath = if (audioReady) {
                                vault?.shownPathOf(att.containerUuid!!, att.storedName)
                            } else {
                                null
                            }
                            val sealedAudioFp = shownPath?.let { p ->
                                vault?.openSealedFileReader(p)?.asThreadSafeSource(prefetchChunks = 0)?.use { fastReaderFingerprint(it) }
                            }
                            if (poster == null && sealedAudioFp == null) continue
                            plainPosterBytes = poster
                            sealedShownPath = if (sealedAudioFp != null) shownPath else null
                            buildString {
                                if (poster != null) append("sealed-poster:${poster.size}:${md5Hex(poster)}")
                                if (sealedAudioFp != null) {
                                    if (isNotEmpty()) append('|')
                                    append("sealed-stream:$sealedAudioFp")
                                }
                            }
                        }
                    }
                    GalleryKind.Sound -> {
                        if (!att.isEncrypted) {
                            val file = plainSourceFile ?: continue
                            "full|" + withContext(Dispatchers.IO) { fastFileFingerprint(file) }
                        } else {
                            val shownPath = vault?.shownPathOf(att.containerUuid!!, att.storedName) ?: continue
                            val sealedAudioFp = vault.openSealedFileReader(shownPath)?.asThreadSafeSource(prefetchChunks = 0)?.use { fastReaderFingerprint(it) } ?: continue
                            sealedShownPath = shownPath
                            "sealed-stream|$sealedAudioFp"
                        }
                    }
                    GalleryKind.Other -> {
                        if (ext !in STRUCTURED_DOC_EXTENSIONS) {
                            if (!att.isEncrypted) {
                                val file = plainSourceFile ?: continue
                                "text-prefix|" + withContext(Dispatchers.IO) { fastFileFingerprint(file) }
                            } else {
                                val shownPath = vault?.shownPathOf(att.containerUuid!!, att.storedName) ?: continue
                                val fp = vault.openSealedFileReader(shownPath)?.asThreadSafeSource(prefetchChunks = 0)?.use { fastReaderFingerprint(it) } ?: continue
                                "sealed-text-prefix|$fp"
                            }
                        } else {
                            val b = readAttachmentBytes(att.storedName, att.containerUuid) ?: continue
                            resolvedBytes = b
                            "${b.size}|${md5Hex(b)}"
                        }
                    }
                    GalleryKind.Picture, GalleryKind.Gif -> {
                        val b = readAttachmentBytes(att.storedName, att.containerUuid) ?: continue
                        resolvedBytes = b
                        "${b.size}|${md5Hex(b)}"
                    }
                }

                val contentHash = sha256Hex("${modelVersion}|m3|${modalitySignature}|${att.displayName}|${att.legend.orEmpty()}|${fingerprint}")
                if (!forceRebuild && currentRows.isNotEmpty() && currentRows.all { it.contentHash == contentHash && it.modelVersion == modelVersion }) {
                    continue
                }

                _progress.value = SemanticIndexProgress(
                    isIndexing = true,
                    indexedCount = processed,
                    totalCount = totalWork,
                    currentLabel = att.displayName,
                )

                val newEntities = mutableListOf<SemanticVectorEntity>()
                when (kind) {
                    GalleryKind.Picture, GalleryKind.Gif -> {
                        val imgBytes = resolvedBytes ?: continue
                        val vec = runMediaCatching(att.storedName, "image") { engine.embedImage(imgBytes) } ?: continue
                        val quantized = SemanticVectorCodec.quantizeInt8(vec)
                        val itemKey = fileItemKey(att, 0)
                        buildEntity(
                            itemKey = itemKey,
                            ownerKind = ownerKind,
                            ownerUuid = att.storedName,
                            spaceUuid = if (att.isEncrypted) null else att.spaceUuid,
                            containerUuid = att.containerUuid,
                            modality = SemanticModality.IMAGE,
                            modelVersion = modelVersion,
                            contentHash = contentHash,
                            vectorBytes = quantized,
                            snippet = att.legend ?: att.displayName,
                            lineNumber = null,
                            nowMillis = now,
                        )?.let { newEntities += it }
                    }
                    GalleryKind.Video -> {
                        if (visionReady) {
                            val frames = if (plainSourceFile != null) {
                                extractVideoKeyframes(att.storedName, null)
                            } else {
                                val poster = plainPosterBytes
                                if (poster != null) {
                                    val maxPatches = Gemma4ImagePreprocessor.DEFAULT_VIDEO_MAX_SOFT_TOKENS *
                                        Gemma4ImagePreprocessor.POOLING_KERNEL_SIZE *
                                        Gemma4ImagePreprocessor.POOLING_KERNEL_SIZE
                                    runCatching { listOf(Gemma4ImagePreprocessor.decodeAndResizeRgb(poster, maxPatches)) }
                                        .getOrDefault(emptyList())
                                } else {
                                    emptyList()
                                }
                            }
                            if (frames.isNotEmpty()) {
                                val vec = runMediaCatching(att.storedName, "video") { engine.embedVideoFrames(frames) }
                                if (vec != null) {
                                    val quantized = SemanticVectorCodec.quantizeInt8(vec)
                                    buildEntity(
                                        itemKey = fileItemKey(att, 0),
                                        ownerKind = ownerKind,
                                        ownerUuid = att.storedName,
                                        spaceUuid = if (att.isEncrypted) null else att.spaceUuid,
                                        containerUuid = att.containerUuid,
                                        modality = SemanticModality.VIDEO,
                                        modelVersion = modelVersion,
                                        contentHash = contentHash,
                                        vectorBytes = quantized,
                                        snippet = att.legend ?: att.displayName,
                                        lineNumber = null,
                                        nowMillis = now,
                                    )?.let { newEntities += it }
                                }
                            }
                        }
                        if (audioReady) {
                            if (!att.isEncrypted && plainSourceFile != null) {
                                emitAudioWindowEntities(
                                    att = att,
                                    ownerKind = ownerKind,
                                    modelVersion = modelVersion,
                                    contentHash = contentHash,
                                    bytes = ByteArray(0),
                                    ext = ext,
                                    plainSourceFile = plainSourceFile,
                                    randomAccessSource = null,
                                    stage = "video-audio",
                                    startItemIdx = 1,
                                    nowMillis = now,
                                    out = newEntities,
                                )
                            } else if (att.isEncrypted && sealedShownPath != null) {
                                vault?.openSealedFileReader(sealedShownPath)?.asThreadSafeSource()?.use { ts ->
                                    emitAudioWindowEntities(
                                        att = att,
                                        ownerKind = ownerKind,
                                        modelVersion = modelVersion,
                                        contentHash = contentHash,
                                        bytes = ByteArray(0),
                                        ext = ext,
                                        plainSourceFile = null,
                                        randomAccessSource = ts,
                                        stage = "video-audio",
                                        startItemIdx = 1,
                                        nowMillis = now,
                                        out = newEntities,
                                    )
                                }
                            }
                        }
                    }
                    GalleryKind.Sound -> {
                        if (!att.isEncrypted && plainSourceFile != null) {
                            emitAudioWindowEntities(
                                att = att,
                                ownerKind = ownerKind,
                                modelVersion = modelVersion,
                                contentHash = contentHash,
                                bytes = ByteArray(0),
                                ext = ext,
                                plainSourceFile = plainSourceFile,
                                randomAccessSource = null,
                                stage = "audio",
                                startItemIdx = 0,
                                nowMillis = now,
                                out = newEntities,
                            )
                        } else if (att.isEncrypted && sealedShownPath != null) {
                            vault?.openSealedFileReader(sealedShownPath)?.asThreadSafeSource()?.use { ts ->
                                emitAudioWindowEntities(
                                    att = att,
                                    ownerKind = ownerKind,
                                    modelVersion = modelVersion,
                                    contentHash = contentHash,
                                    bytes = ByteArray(0),
                                    ext = ext,
                                    plainSourceFile = null,
                                    randomAccessSource = ts,
                                    stage = "audio",
                                    startItemIdx = 0,
                                    nowMillis = now,
                                    out = newEntities,
                                )
                            }
                        }
                    }
                    GalleryKind.Other -> {
                        val docBytes = if (ext !in STRUCTURED_DOC_EXTENSIONS) {
                            readAttachmentPrefix(att.storedName, att.containerUuid, MAX_PLAIN_TEXT_INDEX_BYTES) ?: continue
                        } else {
                            resolvedBytes ?: continue
                        }
                        val extracted = extractAttachmentTextFromBytes(docBytes, att.displayName, ext) ?: continue
                        val chunks = SemanticTextChunker.chunkNote(att.displayName, extracted, maxChunks = 12)
                        for (chunk in chunks) {
                            val vec = runMediaCatching(att.storedName, "document") {
                                engine.embedDocument(att.displayName, chunk.text)
                            } ?: continue
                            val quantized = SemanticVectorCodec.quantizeInt8(vec)
                            buildEntity(
                                itemKey = fileItemKey(att, chunk.chunkIndex),
                                ownerKind = ownerKind,
                                ownerUuid = att.storedName,
                                spaceUuid = if (att.isEncrypted) null else att.spaceUuid,
                                containerUuid = att.containerUuid,
                                modality = SemanticModality.TEXT,
                                modelVersion = modelVersion,
                                contentHash = contentHash,
                                vectorBytes = quantized,
                                snippet = chunk.snippet,
                                lineNumber = chunk.lineNumber,
                                nowMillis = now,
                            )?.let { newEntities += it }
                        }
                    }
                }

                if (newEntities.isNotEmpty()) {
                    val obsoleteKeys = currentRows.map { it.itemKey }.filter { k -> newEntities.none { it.itemKey == k } }
                    if (obsoleteKeys.isNotEmpty()) vectorDao.markDeletedByItemKeys(obsoleteKeys, now)
                    vectorDao.upsertAll(newEntities)
                    mutated = true
                }
            }
        } finally {
            _progress.value = SemanticIndexProgress(isIndexing = false)
            withContext(NonCancellable) {
                engine.unloadMediaEncoders()
            }
        }

        if (mutated) {
            driveSyncService?.scheduleSync()
        }
    }

    private suspend fun emitAudioWindowEntities(
        att: IndexTargetAttachment,
        ownerKind: String,
        modelVersion: String,
        contentHash: String,
        bytes: ByteArray,
        ext: String,
        plainSourceFile: File?,
        randomAccessSource: RandomAccessByteSource? = null,
        stage: String,
        startItemIdx: Int,
        nowMillis: Long,
        out: MutableList<SemanticVectorEntity>,
    ) {
        val vectors = runMediaCatching(att.storedName, stage) {
            engine.embedAudioWindows(
                audioBytes = bytes,
                extension = ext,
                allowTempFile = !att.isEncrypted,
                sourceFile = plainSourceFile,
                randomAccessSource = randomAccessSource,
            )
        }.orEmpty()
        val baseLabel = att.legend ?: att.displayName
        vectors.forEachIndexed { windowIdx, vec ->
            val quantized = SemanticVectorCodec.quantizeInt8(vec)
            val windowSnippet = if (windowIdx == 0) {
                baseLabel
            } else {
                "$baseLabel · ${formatAudioWindowOffset(windowIdx)}"
            }
            buildEntity(
                itemKey = fileItemKey(att, startItemIdx + windowIdx),
                ownerKind = ownerKind,
                ownerUuid = att.storedName,
                spaceUuid = if (att.isEncrypted) null else att.spaceUuid,
                containerUuid = att.containerUuid,
                modality = SemanticModality.AUDIO,
                modelVersion = modelVersion,
                contentHash = contentHash,
                vectorBytes = quantized,
                snippet = windowSnippet,
                lineNumber = null,
                nowMillis = nowMillis,
            )?.let { out += it }
        }
    }

    private fun fastFileFingerprint(file: File): String {
        val len = file.length()
        val headSize = minOf(65_536L, len).toInt()
        val tailStart = (len - 65_536L).coerceAtLeast(headSize.toLong())
        val tailSize = (len - tailStart).toInt().coerceAtLeast(0)
        val baos = ByteArrayOutputStream(headSize + tailSize)
        RandomAccessFile(file, "r").use { raf ->
            if (headSize > 0) {
                val head = ByteArray(headSize)
                raf.readFully(head)
                baos.write(head)
            }
            if (tailSize > 0) {
                raf.seek(tailStart)
                val tail = ByteArray(tailSize)
                raf.readFully(tail)
                baos.write(tail)
            }
        }
        return "$len:${md5Hex(baos.toByteArray())}"
    }

    private fun fileItemKey(att: IndexTargetAttachment, idx: Int): String =
        if (att.isEncrypted) "sealed-file:${att.containerUuid}:${att.storedName}:$idx"
        else "file:${att.storedName}:$idx"

    private fun formatAudioWindowOffset(windowIdx: Int): String {
        val totalSec = windowIdx * (Gemma4AudioPreprocessor.MAX_SAMPLES / Gemma4AudioPreprocessor.SAMPLING_RATE)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return "%d:%02d".format(mins, secs)
    }

    private inline fun <T> runMediaCatching(storedName: String, stage: String, block: () -> T): T? =
        runCatching(block).onFailure { err ->
            if (err is CancellationException) throw err
            System.err.println("Noteelus semantic $stage failed for $storedName: ${err.message}")
        }.getOrNull()

    private suspend fun buildEntity(
        itemKey: String,
        ownerKind: String,
        ownerUuid: String,
        spaceUuid: String?,
        containerUuid: String?,
        modality: SemanticModality,
        modelVersion: String,
        contentHash: String,
        vectorBytes: ByteArray,
        snippet: String?,
        lineNumber: Int?,
        nowMillis: Long,
    ): SemanticVectorEntity? {
        return if (containerUuid != null) {
            val vaultRef = vault ?: return null
            val plainPayload = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(
                    modality = modality,
                    dims = SEMANTIC_DEFAULT_DIMS,
                    vectorBytes = vectorBytes,
                    snippet = snippet,
                    lineNumber = lineNumber,
                )
            )
            val sealed = try {
                vaultRef.sealSemanticPiece(containerUuid, SemanticVectorCodec.semanticPieceUuid(itemKey), plainPayload)
            } finally {
                plainPayload.fill(0)
            } ?: return null
            SemanticVectorEntity(
                itemKey = itemKey,
                ownerKind = ownerKind,
                ownerUuid = ownerUuid,
                containerUuid = containerUuid,
                spaceUuid = null,
                modality = SEMANTIC_MODALITY_SEALED,
                modelId = SEMANTIC_MODEL_ID,
                modelVersion = modelVersion,
                dims = SEMANTIC_DEFAULT_DIMS,
                contentHash = contentHash,
                vectorBytes = null,
                snippet = null,
                lineNumber = null,
                sealedPayload = sealed,
                updatedAt = nowMillis,
                deletedAt = null,
            )
        } else {
            SemanticVectorEntity(
                itemKey = itemKey,
                ownerKind = ownerKind,
                ownerUuid = ownerUuid,
                containerUuid = null,
                spaceUuid = spaceUuid,
                modality = modality.wire,
                modelId = SEMANTIC_MODEL_ID,
                modelVersion = modelVersion,
                dims = SEMANTIC_DEFAULT_DIMS,
                contentHash = contentHash,
                vectorBytes = vectorBytes,
                snippet = snippet,
                lineNumber = lineNumber,
                sealedPayload = null,
                updatedAt = nowMillis,
                deletedAt = null,
            )
        }
    }

    internal fun fastReaderFingerprint(reader: RandomAccessByteSource): String {
        val len = reader.size
        val headSize = minOf(65_536L, len).toInt()
        val tailStart = (len - 65_536L).coerceAtLeast(headSize.toLong())
        val tailSize = (len - tailStart).toInt().coerceAtLeast(0)
        val baos = ByteArrayOutputStream(headSize + tailSize)
        if (headSize > 0) {
            val head = ByteArray(headSize)
            var pos = 0
            while (pos < headSize) {
                val n = reader.readAt(pos.toLong(), head, pos, headSize - pos)
                if (n <= 0) break
                pos += n
            }
            if (pos > 0) baos.write(head, 0, pos)
        }
        if (tailSize > 0) {
            val tail = ByteArray(tailSize)
            var pos = 0
            while (pos < tailSize) {
                val n = reader.readAt(tailStart + pos, tail, pos, tailSize - pos)
                if (n <= 0) break
                pos += n
            }
            if (pos > 0) baos.write(tail, 0, pos)
        }
        return "$len:${md5Hex(baos.toByteArray())}"
    }

    private fun maxInMemoryAttachmentBytes(): Long =
        minOf(memoryForAnImport() / 3L, Int.MAX_VALUE - 8L)

    private suspend fun readAttachmentPrefix(
        storedName: String,
        encryptedContainerUuid: String?,
        maxBytes: Int,
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return@withContext null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return@withContext null
            val reader = v.openSealedFileReader(shownPath) ?: return@withContext null
            try {
                reader.use { r ->
                    if (r.size <= 0L) return@withContext null
                    val take = minOf(r.size, maxBytes.toLong()).toInt()
                    val out = ByteArray(take)
                    var pos = 0
                    while (pos < take) {
                        val n = r.readAt(pos.toLong(), out, pos, minOf(65_536, take - pos))
                        if (n <= 0) break
                        pos += n
                    }
                    if (pos == take) out else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } else {
            val f = File("${storage.getStoragePath()}/$storedName")
            if (!f.isFile || f.length() <= 0L) return@withContext null
            val take = minOf(f.length(), maxBytes.toLong()).toInt()
            val out = ByteArray(take)
            var pos = 0
            try {
                FileInputStream(f).use { stream ->
                    while (pos < take) {
                        val n = stream.read(out, pos, take - pos)
                        if (n <= 0) break
                        pos += n
                    }
                }
                if (pos == take) out else null
            } catch (_: Throwable) {
                null
            }
        }
    }

    internal suspend fun readAttachmentBytes(storedName: String, encryptedContainerUuid: String?): ByteArray? = withContext(Dispatchers.IO) {
        val maxBytes = maxInMemoryAttachmentBytes()
        if (encryptedContainerUuid != null) {
            val v = vault ?: return@withContext null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return@withContext null
            val reader = v.openSealedFileReader(shownPath) ?: return@withContext null
            try {
                reader.use { r ->
                    if (r.size <= 0L || r.size > maxBytes) return@withContext null
                    val out = ByteArray(r.size.toInt())
                    var pos = 0
                    while (pos < out.size) {
                        val n = r.readAt(pos.toLong(), out, pos, minOf(65_536, out.size - pos))
                        if (n <= 0) break
                        pos += n
                    }
                    if (pos == out.size) out else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } else {
            val path = "${storage.getStoragePath()}/$storedName"
            val f = File(path)
            if (!f.isFile || f.length() <= 0L || f.length() > maxBytes) return@withContext null
            storage.readFile(path)
        }
    }

    private suspend fun extractVideoKeyframes(storedName: String, encryptedContainerUuid: String?): List<DecodedRgbImage> {
        val editor = mediaEditorEngine ?: return emptyList()
        if (encryptedContainerUuid != null) {
            // Do not write decrypted video files to disk just for background indexing;
            // use sealed video poster if already captured!
            val v = vault ?: return emptyList()
            val posterPath = v.shownPosterPathOf(encryptedContainerUuid, storedName) ?: return emptyList()
            val posterBytes = v.openPicture(posterPath) ?: return emptyList()
            val maxPatches = Gemma4ImagePreprocessor.DEFAULT_VIDEO_MAX_SOFT_TOKENS * Gemma4ImagePreprocessor.POOLING_KERNEL_SIZE * Gemma4ImagePreprocessor.POOLING_KERNEL_SIZE
            return runCatching { listOf(Gemma4ImagePreprocessor.decodeAndResizeRgb(posterBytes, maxPatches)) }.getOrDefault(emptyList())
        }
        val path = "${storage.getStoragePath()}/$storedName"
        if (!File(path).isFile) return emptyList()
        val poster = editor.probeVideoPoster(path, maxWidth = 640, atMillis = 0L) ?: return emptyList()
        val dur = poster.durationMillis
        val timestamps = if (dur <= 1_000L) {
            listOf(0L)
        } else {
            val count = minOf(Gemma4ImagePreprocessor.DEFAULT_VIDEO_MAX_FRAMES, maxOf(2, (dur / 4_000L).toInt() + 1))
            List(count) { i -> (dur * i) / count.coerceAtLeast(1) }
        }
        val bitmaps = editor.extractVideoThumbnails(path, timestamps, maxWidth = 480)
        return bitmaps.mapNotNull { bmp -> bmp?.toDecodedRgbImage() }
    }

    private fun androidx.compose.ui.graphics.ImageBitmap.toDecodedRgbImage(): DecodedRgbImage? {
        if (width <= 0 || height <= 0) return null
        val argb = IntArray(width * height)
        readPixels(argb, 0, 0, width, height)
        val rgb = ByteArray(width * height * 3)
        var d = 0
        for (px in argb) {
            rgb[d++] = ((px ushr 16) and 0xFF).toByte()
            rgb[d++] = ((px ushr 8) and 0xFF).toByte()
            rgb[d++] = (px and 0xFF).toByte()
        }
        return DecodedRgbImage(width = width, height = height, rgbBytes = rgb)
    }

    private suspend fun collectTargets(
        tree: SpacesTree,
        fileNames: Map<String, String>,
    ): Triple<List<IndexTargetNote>, List<IndexTargetAttachment>, Set<String>> {
        val notes = mutableListOf<IndexTargetNote>()
        val attachments = mutableListOf<IndexTargetAttachment>()
        val lockedContainers = HashSet<String>()
        val seenNoteUuids = HashSet<String>()
        val seenFileKeys = HashSet<String>()

        suspend fun addNote(note: NoteEntity, spaceUuid: String, containerUuid: String?, isEncrypted: Boolean) {
            if (note.deletedAt != null || !seenNoteUuids.add(note.uuid)) return
            notes += IndexTargetNote(note, spaceUuid, containerUuid, isEncrypted)
            val content = if (note.holdsItsText) note.content
            else noteRepository.withTheirTexts(listOf(note)).firstOrNull()?.content.orEmpty()
            fun addAttachment(dest: String, alt: String) {
                if (!STORED_NAME.matches(dest)) return
                val fKey = "${containerUuid.orEmpty()}:$dest"
                if (!seenFileKeys.add(fKey)) return
                val legend = alt.takeIf { it.isNotBlank() }
                attachments += IndexTargetAttachment(
                    storedName = dest,
                    displayName = fileNames[dest] ?: legend ?: dest,
                    legend = legend,
                    spaceUuid = spaceUuid,
                    containerUuid = containerUuid,
                    isEncrypted = isEncrypted,
                )
            }
            for (line in content.lineSequence()) {
                if ("![" !in line) continue
                val spans = noteeEmbedSpansOf(line) ?: continue
                for (span in spans) {
                    addAttachment(span.embed.dest, span.embed.alt)
                }
            }
            for (embed in noteeMapEmbedsIn(content)) {
                addAttachment(embed.dest, embed.alt)
            }
        }

        for (branch in tree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain) continue
                if (cb.isLocked) {
                    if (cb.container.isEncrypted) lockedContainers += cb.container.uuid
                    continue
                }
                val isEnc = cb.container.isEncrypted
                val contUuid = cb.container.uuid.takeIf { isEnc }
                for (fb in cb.folders) {
                    for (n in fb.notes) addNote(n, branch.space.uuid, contUuid, isEnc)
                }
                for (n in cb.notes) addNote(n, branch.space.uuid, contUuid, isEnc)
            }
            for (fb in branch.tree.folders) {
                for (n in fb.notes) addNote(n, branch.space.uuid, null, false)
            }
        }
        return Triple(notes, attachments, lockedContainers)
    }
}
