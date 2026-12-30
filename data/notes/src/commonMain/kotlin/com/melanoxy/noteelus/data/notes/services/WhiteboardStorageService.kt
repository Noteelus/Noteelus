package com.melanoxy.noteelus.data.notes.services

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.PaneFile
import com.melanoxy.noteelus.data.notes.vault.SealedNoteFiles
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardJsonCodec
import com.melanoxy.noteelus.core.notee.whiteboard.decodeWhiteboardImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

class WhiteboardStorageService(
    private val storage: FileStorageManager,
    private val noteFiles: NoteFiles,
    private val vault: ContainerVault? = null,
    private val versionHistory: NoteVersionHistoryStore? = null,
) {
    private val imageCacheMutex = Mutex()
    private val imageCache = LinkedHashMap<String, ImageBitmap>()
    private val snapshotThrottleMutex = Mutex()
    private val lastSnapshotMillisByNoteUuid = HashMap<String, Long>()

    init {
        vault?.onLock {
            imageCache.keys.removeAll { it.startsWith("s:") }
        }
    }

    private suspend fun resolveSealedFiles(noteId: Long?): SealedNoteFiles? {
        val v = vault ?: return null
        val container = noteId?.let { v.containerOfNote(it) } ?: return null
        return SealedNoteFiles(vault = v, containerUuid = container.uuid, opensMediaIntoFiles = false)
    }

    suspend fun loadBoard(
        noteId: Long?,
        storedName: String,
        sealedIn: SealedNoteFiles? = null,
    ): WhiteboardDocument? {
        if ('/' in storedName || '\\' in storedName || storedName == "." || storedName == "..") return null
        val effectiveSealed = sealedIn ?: resolveSealedFiles(noteId)
        val bytes = readFileBytes(storedName, effectiveSealed) ?: return null
        return withContext(Dispatchers.Default) {
            WhiteboardJsonCodec.decode(bytes.decodeToString())
        }
    }

    suspend fun saveBoard(
        noteId: Long?,
        draftPlace: NotePlace?,
        openText: String?,
        boardTitle: String,
        doc: WhiteboardDocument,
    ): String {
        val jsonText = withContext(Dispatchers.Default) {
            WhiteboardJsonCodec.encode(doc)
        }
        val slug = boardTitle.trim()
            .replace(Regex("""[^a-zA-Z0-9_-]+"""), "-")
            .trim('-')
            .ifEmpty { "whiteboard" }
            .take(40)
        val stored = noteFiles.batch(noteId, draftPlace, openText).store(
            name = "$slug.noteeboard",
            extension = "noteeboard",
            bytes = jsonText.encodeToByteArray(),
        )
        return stored.storedName
    }

    suspend fun loadCanvasImages(
        noteId: Long?,
        doc: WhiteboardDocument,
        sealedIn: SealedNoteFiles? = null,
    ): Map<String, ImageBitmap> {
        val names = doc.elements.filterIsInstance<BoardElement.ImageElement>()
            .map { it.storedName }
            .filter { it.isNotBlank() }
            .distinct()
        if (names.isEmpty()) return emptyMap()

        val effectiveSealed = sealedIn ?: resolveSealedFiles(noteId)
        val cacheScope = effectiveSealed?.let { "s:${noteId ?: 0}" } ?: "plain"
        val result = LinkedHashMap<String, ImageBitmap>(names.size)
        for (name in names) {
            val cacheKey = "$cacheScope:$name"
            val cached = imageCacheMutex.withLock { imageCache[cacheKey] }
            if (cached != null) {
                result[name] = cached
                continue
            }
            val bytes = readFileBytes(name, effectiveSealed) ?: continue
            val bmp = withContext(Dispatchers.Default) { decodeWhiteboardImageBitmap(bytes) } ?: continue
            imageCacheMutex.withLock {
                if (imageCache.size >= MAX_CACHED_IMAGES) {
                    val oldest = imageCache.keys.firstOrNull()
                    if (oldest != null) imageCache.remove(oldest)
                }
                imageCache[cacheKey] = bmp
            }
            result[name] = bmp
        }
        return result
    }

    suspend fun storeCanvasImage(
        noteId: Long?,
        draftPlace: NotePlace?,
        openText: String?,
        fileName: String,
        bytes: ByteArray,
    ): Triple<String, Int, Int>? {
        val bmp = withContext(Dispatchers.Default) { decodeWhiteboardImageBitmap(bytes) } ?: return null
        val ext = fileName.substringAfterLast('.', "png").lowercase().ifBlank { "png" }
        val stored = noteFiles.batch(noteId, draftPlace, openText).store(
            name = fileName.ifBlank { "image.$ext" },
            extension = ext,
            bytes = bytes,
        )
        val cacheScope = if (resolveSealedFiles(noteId) != null) "s:$noteId" else "plain"
        imageCacheMutex.withLock {
            imageCache["$cacheScope:${stored.storedName}"] = bmp
        }
        return Triple(stored.storedName, bmp.width, bmp.height)
    }

    suspend fun recordVersionSnapshotIfNeeded(
        noteUuid: String,
        title: String,
        content: String,
        noteUpdatedMillis: Long,
        force: Boolean = false,
        noteId: Long? = null,
    ) {
        val store = versionHistory ?: return
        if (noteId != null && vault?.containerOfNote(noteId) != null) return
        val now = Clock.System.now().toEpochMilliseconds()
        val shouldRecord = snapshotThrottleMutex.withLock {
            val prev = lastSnapshotMillisByNoteUuid[noteUuid]
            if (force || prev == null || (now - prev) >= SNAPSHOT_THROTTLE_MS) {
                lastSnapshotMillisByNoteUuid[noteUuid] = now
                true
            } else {
                false
            }
        }
        if (!shouldRecord) return
        store.recordSnapshot(
            noteUuid = noteUuid,
            title = title,
            content = content,
            noteUpdatedMillis = noteUpdatedMillis,
            savedAtMillis = now,
            reason = NoteSnapshotReason.WHITEBOARD_EDIT,
        )
    }

    private suspend fun readFileBytes(storedName: String, sealedIn: SealedNoteFiles?): ByteArray? {
        if ('/' in storedName || '\\' in storedName || storedName == "." || storedName == "..") return null
        when (val sealed = sealedIn?.fileOf(storedName)) {
            is PaneFile.At -> {
                val opened = vault?.openPicture(sealed.path)
                if (opened != null) return opened
            }
            PaneFile.Missing -> return null
            PaneFile.NotSealedYet, null -> Unit
        }
        val path = "${storage.getStoragePath()}/$storedName"
        return try {
            storage.readFile(path) ?: run {
                val tempPath = "${storage.getTempStoragePath()}/$storedName"
                if (storage.tempFileExists(storedName)) storage.readFile(tempPath) else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "whiteboard",
                event = "read_image_failed",
                throwable = e,
                reportToTelemetry = true,
            )
            null
        }
    }

    private companion object {
        const val MAX_CACHED_IMAGES = 48
        const val SNAPSHOT_THROTTLE_MS = 30_000L
    }
}
