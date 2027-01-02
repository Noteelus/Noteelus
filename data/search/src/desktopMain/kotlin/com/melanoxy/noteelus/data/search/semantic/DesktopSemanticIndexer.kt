package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.dao.SemanticVectorDao
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.search.extractAttachmentTextFromBytes
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.data.notes.services.galleryKindOf
import com.melanoxy.noteelus.core.platform.memoryForAnImport
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import com.melanoxy.noteelus.core.notee.parseNoteeBoardFence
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
private val TEXT_ATTACHMENT_EXTENSIONS =
    STRUCTURED_DOC_EXTENSIONS +
        DesktopAttachmentExtractor.OFFICE_ARCHIVE_EXTENSIONS +
        DesktopAttachmentExtractor.PLAIN_CODE_AND_TEXT_EXTENSIONS

private val INLINE_STORED_EMBED_RE = Regex("""!\[([^\]]*)\]\(([^)\s]+)\)""")

private data class DocumentFileMeta(
    val fileName: String,
    val description: String?,
)

private data class IndexTargetNote(
    val note: NoteEntity,
    val resolvedTitle: String,
    val resolvedContent: String,
    val pathLabel: String,
    val spaceUuid: String,
    val containerUuid: String?, // null for plain
    val isEncrypted: Boolean,
)

private data class IndexTargetAttachment(
    val storedName: String,
    val displayName: String,
    val description: String?,
    val legends: List<String>,
    val hostNoteTitles: List<String>,
    val spaceUuid: String,
    val containerUuid: String?, // null for plain
    val isEncrypted: Boolean,
) {
    val primaryLegend: String? get() = legends.firstOrNull()
}

/**
 * Incremental background indexer on Desktop for plain notes/attachments and unlocked encrypted containers.
 *
 * Key optimizations & extraction capabilities:
 * - Batch-decrypts unlocked sealed notes once per pass (never 2×N sequential DB/vault calls).
 * - Uses head+tail [fastFileFingerprint] / [fastReaderFingerprint] for ALL attachments before loading
 *   full bytes into RAM, avoiding repeated multi-MB reads and MD5 hashing on unchanged files.
 * - Extracts attachments from standalone embed lines, inline embeds (lists/quotes/paragraphs), maps,
 *   AND whiteboard fences (`board` / `board-canvas`).
 * - Indexes notes with Space/Container/Folder path context and section-heading continuation chunks.
 * - Indexes PDFs page-by-page via PDFBox (recording 1-based page numbers in `lineNumber`) with an
 *   automatic Vision fallback for scanned image-only PDFs; supports XLSX/PPTX/ODS/ODP and code files.
 * - Passes cleaned multimodal titles (filtering noisy camera/screenshot names) to Vision/Video/Audio.
 * - Strictly skips `isKeychain` containers and trashed notes; pauses when `AppLock` is locked.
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
    private val onIndexMutated: () -> Unit = {},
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
                noteRepository.getSpacesMetadataTreeFlow(),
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
        val fileMetaByStored: Map<String, DocumentFileMeta> = documentFileDao?.getAllDocumentFilesFlow()?.first()?.associate {
            val stored = it.filePath.substringAfterLast('/').substringAfterLast('\\')
            stored to DocumentFileMeta(
                fileName = it.fileName,
                description = it.fileDescription?.takeIf { d -> d.isNotBlank() },
            )
        }.orEmpty()
        val (noteTargets, attachmentTargets, lockedContainerUuids) = collectTargets(tree, fileMetaByStored)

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
            if (row.ownerKind == com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES ||
                row.ownerKind == com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_TAXONOMY
            ) {
                // Comic semantic vectors & taxonomy anchors are managed by DesktopSemanticCoordinator.
                continue
            }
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
                val contentHash = sha256Hex("${modelVersion}|n4|${target.pathLabel}|${target.resolvedTitle}|${target.resolvedContent}")
                val currentRows = existingByOwner[ownerKind to target.note.uuid].orEmpty()
                if (!forceRebuild && currentRows.isNotEmpty() && currentRows.all { it.contentHash == contentHash && it.modelVersion == modelVersion }) {
                    continue
                }

                _progress.value = SemanticIndexProgress(
                    isIndexing = true,
                    indexedCount = processed,
                    totalCount = totalWork,
                    currentLabel = target.resolvedTitle.ifBlank { null },
                )

                val chunks = SemanticTextChunker.chunkNote(target.resolvedTitle, target.resolvedContent)
                if (chunks.isEmpty()) {
                    if (currentRows.isNotEmpty()) {
                        vectorDao.markDeletedByOwner(ownerKind, target.note.uuid, now)
                        mutated = true
                    }
                    continue
                }

                val newEntities = ArrayList<SemanticVectorEntity>(chunks.size)
                for (chunk in chunks) {
                    val vec = engine.embedDocument(
                        title = target.resolvedTitle,
                        content = chunk.text,
                        pathContext = target.pathLabel,
                    )
                    val quantized = SemanticVectorCodec.quantizeInt8(vec)
                    val itemKey = if (target.isEncrypted) {
                        "sealed-note:${target.containerUuid}:${target.note.uuid}:${chunk.chunkIndex}"
                    } else {
                        "note:${target.note.uuid}:${chunk.chunkIndex}"
                    }
                    val entity = buildEntity(
                        itemKey = itemKey,
                        ownerKind = ownerKind,
                        ownerUuid = target.note.uuid,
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

            // 2. Index attachments (document text + PDF pages/scans + Office/code + Vision + Audio)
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
                    GalleryKind.Other -> if (ext == "pdf") "t=true:v=$visionReady" else "t=true"
                }

                var plainPosterBytes: ByteArray? = null
                var sealedShownPath: String? = null
                // Always compute lightweight head+tail fingerprint BEFORE reading full bytes into RAM!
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
                            val posterFile = if (visionReady) {
                                val v = vault
                                val shownPoster = v?.shownPosterPathOf(att.containerUuid!!, att.storedName)
                                shownPoster?.let { v.openPicture(it) }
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
                            if (posterFile == null && sealedAudioFp == null) continue
                            plainPosterBytes = posterFile
                            sealedShownPath = if (sealedAudioFp != null) shownPath else null
                            buildString {
                                if (posterFile != null) append("sealed-poster:${posterFile.size}:${md5Hex(posterFile)}")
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
                    GalleryKind.Other, GalleryKind.Picture, GalleryKind.Gif -> {
                        if (!att.isEncrypted) {
                            val file = plainSourceFile ?: continue
                            "fast|" + withContext(Dispatchers.IO) { fastFileFingerprint(file) }
                        } else {
                            val shownPath = vault?.shownPathOf(att.containerUuid!!, att.storedName) ?: continue
                            val fp = vault.openSealedFileReader(shownPath)?.asThreadSafeSource(prefetchChunks = 0)?.use { fastReaderFingerprint(it) } ?: continue
                            "sealed-fast|$fp"
                        }
                    }
                }

                val multimodalTitle = SemanticTextChunker.cleanSemanticAttachmentTitle(
                    displayName = att.displayName,
                    legends = att.legends,
                    description = att.description,
                    hostNoteTitles = att.hostNoteTitles,
                )
                val metaSig = "${att.displayName}|${att.description.orEmpty()}|${att.legends.joinToString("\u001F")}|${multimodalTitle.orEmpty()}"
                val contentHash = sha256Hex("${modelVersion}|m4|${modalitySignature}|${metaSig}|${fingerprint}")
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
                        val imgBytes = readAttachmentBytes(att.storedName, att.containerUuid) ?: continue
                        val vec = runMediaCatching(att.storedName, "image") {
                            engine.embedImage(imgBytes, title = multimodalTitle)
                        } ?: continue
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
                            snippet = att.primaryLegend ?: att.description ?: att.displayName,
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
                                val vec = runMediaCatching(att.storedName, "video") {
                                    engine.embedVideoFrames(frames, title = multimodalTitle)
                                }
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
                                        snippet = att.primaryLegend ?: att.description ?: att.displayName,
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
                                    title = multimodalTitle,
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
                                        title = multimodalTitle,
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
                                title = multimodalTitle,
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
                                    title = multimodalTitle,
                                    nowMillis = now,
                                    out = newEntities,
                                )
                            }
                        }
                    }
                    GalleryKind.Other -> {
                        indexDocumentAttachment(
                            att = att,
                            ext = ext,
                            ownerKind = ownerKind,
                            modelVersion = modelVersion,
                            contentHash = contentHash,
                            multimodalTitle = multimodalTitle,
                            visionReady = visionReady,
                            nowMillis = now,
                            out = newEntities,
                        )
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
            onIndexMutated()
            driveSyncService?.scheduleSync()
        }
    }

    private suspend fun indexDocumentAttachment(
        att: IndexTargetAttachment,
        ext: String,
        ownerKind: String,
        modelVersion: String,
        contentHash: String,
        multimodalTitle: String?,
        visionReady: Boolean,
        nowMillis: Long,
        out: MutableList<SemanticVectorEntity>,
    ) {
        val docTitle = multimodalTitle ?: att.displayName
        val isStructuredOrOffice = ext in STRUCTURED_DOC_EXTENSIONS || ext in DesktopAttachmentExtractor.OFFICE_ARCHIVE_EXTENSIONS
        val docBytes = if (!isStructuredOrOffice) {
            readAttachmentPrefix(att.storedName, att.containerUuid, MAX_PLAIN_TEXT_INDEX_BYTES) ?: return
        } else {
            readAttachmentBytes(att.storedName, att.containerUuid) ?: return
        }

        if (ext == "pdf") {
            val pages = DesktopAttachmentExtractor.extractPdfPages(docBytes)
            val totalNonWs = pages.sumOf { (_, txt) -> txt.count { !it.isWhitespace() } }
            if (totalNonWs >= DesktopAttachmentExtractor.SCANNED_PDF_MIN_CHARS) {
                val chunks = SemanticTextChunker.chunkPagedDocument(
                    title = docTitle,
                    pages = pages,
                    maxChunks = SemanticTextChunker.MAX_CHUNKS_PER_ATTACHMENT,
                )
                emitTextDocumentChunks(att, docTitle, ownerKind, modelVersion, contentHash, chunks, nowMillis, out)
                return
            }
            // Fallback 1: try pure-Kotlin PDF text extractor if PDFBox failed
            val fallbackText = extractAttachmentTextFromBytes(docBytes, att.displayName, ext)
            if (!fallbackText.isNullOrBlank() && fallbackText.count { !it.isWhitespace() } >= DesktopAttachmentExtractor.SCANNED_PDF_MIN_CHARS) {
                val chunks = SemanticTextChunker.chunkPlainDocument(
                    title = docTitle,
                    rawText = fallbackText,
                    maxChunks = SemanticTextChunker.MAX_CHUNKS_PER_ATTACHMENT,
                )
                emitTextDocumentChunks(att, docTitle, ownerKind, modelVersion, contentHash, chunks, nowMillis, out)
                return
            }
            // Fallback 2: scanned image-only PDF -> render first pages with PDFBox and embed via Vision!
            if (visionReady) {
                val renderedPages = DesktopAttachmentExtractor.renderPdfPagesAsPng(docBytes)
                for ((pageNum, pngBytes) in renderedPages) {
                    val vec = runMediaCatching(att.storedName, "pdf-vision-p$pageNum") {
                        engine.embedImage(pngBytes, title = "$docTitle · p.$pageNum")
                    } ?: continue
                    val quantized = SemanticVectorCodec.quantizeInt8(vec)
                    val baseLabel = att.primaryLegend ?: att.description ?: att.displayName
                    val snippet = if (renderedPages.size > 1) "$baseLabel · p.$pageNum" else baseLabel
                    buildEntity(
                        itemKey = fileItemKey(att, pageNum - 1),
                        ownerKind = ownerKind,
                        ownerUuid = att.storedName,
                        spaceUuid = if (att.isEncrypted) null else att.spaceUuid,
                        containerUuid = att.containerUuid,
                        modality = SemanticModality.IMAGE,
                        modelVersion = modelVersion,
                        contentHash = contentHash,
                        vectorBytes = quantized,
                        snippet = snippet,
                        lineNumber = pageNum,
                        nowMillis = nowMillis,
                    )?.let { out += it }
                }
            }
            return
        }

        if (ext == "pptx") {
            val slides = DesktopAttachmentExtractor.extractPptxSlides(docBytes)
            if (slides.isEmpty()) return
            val chunks = SemanticTextChunker.chunkPagedDocument(
                title = docTitle,
                pages = slides,
                maxChunks = SemanticTextChunker.MAX_CHUNKS_PER_ATTACHMENT,
            )
            emitTextDocumentChunks(att, docTitle, ownerKind, modelVersion, contentHash, chunks, nowMillis, out)
            return
        }

        val extracted: String? = when (ext) {
            "xlsx" -> DesktopAttachmentExtractor.extractXlsxText(docBytes)
            "ods", "odp" -> DesktopAttachmentExtractor.extractOdfText(docBytes)
            else -> extractAttachmentTextFromBytes(docBytes, att.displayName, ext)
        }
        if (extracted.isNullOrBlank()) return
        val chunks = if (ext == "md" || ext == "markdown") {
            SemanticTextChunker.chunkNote(docTitle, extracted, maxChunks = SemanticTextChunker.MAX_CHUNKS_PER_ATTACHMENT)
        } else {
            SemanticTextChunker.chunkPlainDocument(docTitle, extracted, maxChunks = SemanticTextChunker.MAX_CHUNKS_PER_ATTACHMENT)
        }
        emitTextDocumentChunks(att, docTitle, ownerKind, modelVersion, contentHash, chunks, nowMillis, out)
    }

    private suspend fun emitTextDocumentChunks(
        att: IndexTargetAttachment,
        docTitle: String,
        ownerKind: String,
        modelVersion: String,
        contentHash: String,
        chunks: List<SemanticTextChunk>,
        nowMillis: Long,
        out: MutableList<SemanticVectorEntity>,
    ) {
        val hostContext = att.hostNoteTitles.firstOrNull()
        for (chunk in chunks) {
            val vec = runMediaCatching(att.storedName, "document") {
                engine.embedDocument(docTitle, chunk.text, pathContext = hostContext)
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
                nowMillis = nowMillis,
            )?.let { out += it }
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
        title: String? = null,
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
                title = title,
            )
        }.orEmpty()
        val baseLabel = att.primaryLegend ?: att.description ?: att.displayName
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
            } catch (t: Throwable) {
                AppDiagnostics.recordError(
                    tag = "search",
                    event = "indexer_read_failed",
                    throwable = t,
                    reportToTelemetry = true,
                )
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
            } catch (t: Throwable) {
                AppDiagnostics.recordError(
                    tag = "search",
                    event = "indexer_read_failed",
                    throwable = t,
                    reportToTelemetry = true,
                )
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

    private class AttachmentAcc(
        val storedName: String,
        val displayName: String,
        val description: String?,
        val spaceUuid: String,
        val containerUuid: String?,
        val isEncrypted: Boolean,
    ) {
        val legends = LinkedHashSet<String>()
        val hostNoteTitles = LinkedHashSet<String>()
    }

    private data class RawTargetNote(
        val note: NoteEntity,
        val pathLabel: String,
        val spaceUuid: String,
        val containerUuid: String?,
        val isEncrypted: Boolean,
    )

    internal fun extractAttachmentsFromContent(content: String): List<Pair<String, String>> {
        val found = ArrayList<Pair<String, String>>()
        val hasBangBracket = "![" in content
        if (hasBangBracket) {
            for (line in content.lineSequence()) {
                if ("![" !in line) continue
                val spans = noteeEmbedSpansOf(line)
                if (spans != null) {
                    for (span in spans) {
                        if (STORED_NAME.matches(span.embed.dest)) {
                            found += span.embed.dest to span.embed.alt
                        }
                    }
                } else {
                    // Catch inline embeds inside lists, quotes, paragraphs, or webclips
                    for (match in INLINE_STORED_EMBED_RE.findAll(line)) {
                        val dest = match.groupValues[2]
                        if (STORED_NAME.matches(dest)) {
                            found += dest to match.groupValues[1]
                        }
                    }
                }
            }
            for (embed in noteeMapEmbedsIn(content)) {
                if (STORED_NAME.matches(embed.dest)) {
                    found += embed.dest to embed.alt
                }
            }
        }
        if ("```board" in content.lowercase()) {
            fun collectBoard(block: NoteeBlock) {
                when (block) {
                    is NoteeBlock.Code -> if (noteeBoardKindOf(block.language) != null) {
                        val spec = parseNoteeBoardFence(block)
                        for ((dest, caption) in spec.imageEmbeds) {
                            if (STORED_NAME.matches(dest)) {
                                found += dest to caption
                            }
                        }
                    }
                    is NoteeBlock.Container -> block.blocks.forEach(::collectBoard)
                    else -> Unit
                }
            }
            parseNoteeBlocksUnprobed(content).forEach(::collectBoard)
        }
        return found
    }

    private suspend fun collectTargets(
        tree: SpacesTree,
        fileMetaByStored: Map<String, DocumentFileMeta>,
    ): Triple<List<IndexTargetNote>, List<IndexTargetAttachment>, Set<String>> {
        val rawNotes = mutableListOf<RawTargetNote>()
        val lockedContainers = HashSet<String>()
        val seenNoteUuids = HashSet<String>()

        fun addRawNote(note: NoteEntity, pathLabel: String, spaceUuid: String, containerUuid: String?, isEncrypted: Boolean) {
            if (note.deletedAt != null || !seenNoteUuids.add(note.uuid)) return
            rawNotes += RawTargetNote(note, pathLabel, spaceUuid, containerUuid, isEncrypted)
        }

        for (branch in tree.spaces) {
            val spaceName = branch.space.name.trim()
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain) continue
                if (cb.isLocked) {
                    if (cb.container.isEncrypted) lockedContainers += cb.container.uuid
                    continue
                }
                val isEnc = cb.container.isEncrypted
                val contUuid = cb.container.uuid.takeIf { isEnc }
                val contName = cb.container.name.trim()
                for (fb in cb.folders) {
                    val path = listOf(spaceName, contName, fb.folder.name.trim()).filter { it.isNotEmpty() }.joinToString(" / ")
                    for (n in fb.notes) addRawNote(n, path, branch.space.uuid, contUuid, isEnc)
                }
                val contPath = listOf(spaceName, contName).filter { it.isNotEmpty() }.joinToString(" / ")
                for (n in cb.notes) addRawNote(n, contPath, branch.space.uuid, contUuid, isEnc)
            }
            for (fb in branch.tree.folders) {
                val path = listOf(spaceName, fb.folder.name.trim()).filter { it.isNotEmpty() }.joinToString(" / ")
                for (n in fb.notes) addRawNote(n, path, branch.space.uuid, null, false)
            }
        }

        // Batch-decrypt all sealed notes ONCE per pass instead of 2×N sequential DB+vault roundtrips
        val needText = rawNotes.filter { !it.note.holdsItsText }.map { it.note }
        val decryptedByUuid: Map<String, NoteEntity> = if (needText.isNotEmpty()) {
            noteRepository.withTheirTexts(needText).associateBy { it.uuid }
        } else {
            emptyMap()
        }

        val notes = ArrayList<IndexTargetNote>(rawNotes.size)
        val attachmentsByKey = LinkedHashMap<String, AttachmentAcc>()

        for (raw in rawNotes) {
            val resolved = if (raw.note.holdsItsText) raw.note else (decryptedByUuid[raw.note.uuid] ?: continue)
            notes += IndexTargetNote(
                note = resolved,
                resolvedTitle = resolved.title,
                resolvedContent = resolved.content,
                pathLabel = raw.pathLabel,
                spaceUuid = raw.spaceUuid,
                containerUuid = raw.containerUuid,
                isEncrypted = raw.isEncrypted,
            )

            val hostTitle = resolved.title.trim().takeIf { it.isNotEmpty() }
            for ((dest, alt) in extractAttachmentsFromContent(resolved.content)) {
                val fKey = "${raw.containerUuid.orEmpty()}:$dest"
                val legend = alt.trim().takeIf { it.isNotEmpty() }
                val meta = fileMetaByStored[dest]
                val acc = attachmentsByKey.getOrPut(fKey) {
                    AttachmentAcc(
                        storedName = dest,
                        displayName = meta?.fileName ?: legend ?: dest,
                        description = meta?.description,
                        spaceUuid = raw.spaceUuid,
                        containerUuid = raw.containerUuid,
                        isEncrypted = raw.isEncrypted,
                    )
                }
                if (legend != null) acc.legends += legend
                if (hostTitle != null) acc.hostNoteTitles += hostTitle
            }
        }

        val attachments = attachmentsByKey.values.map { acc ->
            IndexTargetAttachment(
                storedName = acc.storedName,
                displayName = acc.displayName,
                description = acc.description,
                legends = acc.legends.toList(),
                hostNoteTitles = acc.hostNoteTitles.toList(),
                spaceUuid = acc.spaceUuid,
                containerUuid = acc.containerUuid,
                isEncrypted = acc.isEncrypted,
            )
        }

        return Triple(notes, attachments, lockedContainers)
    }
}
