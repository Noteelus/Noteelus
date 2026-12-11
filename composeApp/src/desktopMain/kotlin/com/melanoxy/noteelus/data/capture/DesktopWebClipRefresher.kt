package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.data.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.notee.updateWebClipBlockInNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

class DesktopWebClipRefresher(
    private val platform: DesktopCapturePlatform,
    private val webClipService: DesktopWebClipService,
    private val noteRepository: NoteRepository,
    private val noteFiles: NoteFiles,
) : WebClipRefresher {

    override val isSupported: Boolean get() = platform.isSupported

    override suspend fun refresh(
        noteId: Long?,
        blockStart: Int,
        blockEnd: Int,
        meta: NoteeWebClipMeta,
    ): WebClipRefreshResult = withContext(Dispatchers.IO) {
        if (noteId == null) return@withContext WebClipRefreshResult.Failure("Note non enregistrée")
        val nowIso = Instant.now().toString()

        when (meta.mode) {
            NoteeWebClipMode.EASEL -> {
                val outPng = File.createTempFile("noteelus-webclip-refresh-", ".png")
                try {
                    val snap = platform.captureWebclipSnapshot(
                        url = meta.url,
                        viewportW = meta.viewportWidth,
                        viewportH = meta.viewportHeight,
                        scrollY = meta.scrollY,
                        cropL = meta.crop.left.toDouble(),
                        cropT = meta.crop.top.toDouble(),
                        cropW = meta.crop.width.toDouble(),
                        cropH = meta.crop.height.toDouble(),
                        outPngPath = outPng.absolutePath,
                    )
                    if (snap.isFailure) {
                        return@withContext WebClipRefreshResult.Failure(
                            snap.exceptionOrNull()?.message ?: "Actualisation impossible"
                        )
                    }
                    val newTitle = snap.getOrNull()
                    val pngBytes = outPng.readBytes()
                    if (pngBytes.isEmpty()) {
                        return@withContext WebClipRefreshResult.Failure("Capture vide")
                    }
                    val batch = noteFiles.batch(noteId = noteId, draftPlace = null, openText = null, legend = newTitle ?: meta.title)
                    val stored = batch.store("webclip-${System.currentTimeMillis()}.png", "png", pngBytes)
                    val updated = try {
                        noteRepository.transformNoteContent(noteId) { current ->
                            updateWebClipBlockInNote(
                                noteText = current,
                                blockStart = blockStart,
                                blockEnd = blockEnd,
                                newImageStoredName = stored.storedName,
                                newUpdatedIso = nowIso,
                                newTitle = newTitle,
                            )
                        }
                    } catch (_: ContainerLockedException) {
                        return@withContext WebClipRefreshResult.Failure("Conteneur verrouillé")
                    }
                    if (updated) WebClipRefreshResult.Success(noteId, stored.storedName)
                    else WebClipRefreshResult.Failure("Bloc Webclip modifié ou introuvable")
                } finally {
                    runCatching { outPng.delete() }
                }
            }

            NoteeWebClipMode.BOOKMARK, NoteeWebClipMode.ARTICLE -> {
                val html = webClipService.fetchText(meta.url).getOrElse { err ->
                    return@withContext WebClipRefreshResult.Failure(err.message ?: "Téléchargement impossible")
                }
                val extracted = WebClipArticleExtractor.extract(html, meta.url)
                val cover = extracted.heroImageUrl?.let { webClipService.downloadImageAttachment(it, "webclip-cover") }
                val storedName = cover?.bytes?.let { bytes ->
                    noteFiles.batch(noteId = noteId, draftPlace = null, openText = null, legend = extracted.title)
                        .store(cover.fileName, cover.extension, bytes).storedName
                }
                val updated = try {
                    noteRepository.transformNoteContent(noteId) { current ->
                        updateWebClipBlockInNote(
                            noteText = current,
                            blockStart = blockStart,
                            blockEnd = blockEnd,
                            newImageStoredName = storedName,
                            newUpdatedIso = nowIso,
                            newTitle = extracted.title,
                            newExcerpt = extracted.excerpt,
                        )
                    }
                } catch (_: ContainerLockedException) {
                    return@withContext WebClipRefreshResult.Failure("Conteneur verrouillé")
                }
                if (updated) WebClipRefreshResult.Success(noteId, storedName)
                else WebClipRefreshResult.Failure("Bloc Webclip modifié ou introuvable")
            }
        }
    }
}
