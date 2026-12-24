package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.platform.WebClipRefreshResult
import com.melanoxy.noteelus.core.platform.WebClipRefresher
import com.melanoxy.noteelus.data.notes.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.core.notee.updateWebClipBlockInNote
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
        blockOrdinal: Int,
    ): WebClipRefreshResult = withContext(Dispatchers.IO) {
        if (noteId == null) return@withContext WebClipRefreshResult.Failure("Note non enregistrée")
        val safeUrl = WebUrlGuard.validatePublicHttpUrl(meta.url)
            ?: return@withContext WebClipRefreshResult.Failure("URL non autorisée")
        val nowIso = Instant.now().toString()
        val ordinalArg = blockOrdinal.takeIf { it >= 0 }
        val openText = noteRepository.noteEditorSession.editorStateFlow.value
            .takeIf { it.noteId == noteId }?.textFieldValue?.text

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
                    val batch = noteFiles.batch(noteId = noteId, draftPlace = null, openText = openText, legend = newTitle ?: meta.title)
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
                                expectedUrl = meta.url,
                                expectedMode = meta.mode,
                                blockOrdinal = ordinalArg,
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

            NoteeWebClipMode.BOOKMARK -> {
                val html = webClipService.fetchText(meta.url).getOrElse { err ->
                    return@withContext WebClipRefreshResult.Failure(err.message ?: "Téléchargement impossible")
                }
                val extracted = WebClipArticleExtractor.extract(html, meta.url)
                val cover = extracted.heroImageUrl?.let { webClipService.downloadImageAttachment(it, "webclip-cover") }
                var storedName = cover?.bytes?.let { bytes ->
                    noteFiles.batch(noteId = noteId, draftPlace = null, openText = openText, legend = extracted.title)
                        .store(cover.fileName, cover.extension, bytes).storedName
                }
                if (storedName == null && platform.isSupported) {
                    val tmpPng = File.createTempFile("noteelus-webclip-bookmark-", ".png")
                    try {
                        val snap = platform.captureWebclipSnapshot(
                            url = meta.url,
                            viewportW = 1280,
                            viewportH = 800,
                            scrollY = 0,
                            cropL = 0.0,
                            cropT = 0.0,
                            cropW = 1.0,
                            cropH = 1.0,
                            outPngPath = tmpPng.absolutePath,
                        )
                        if (snap.isSuccess && tmpPng.isFile && tmpPng.length() > 0L) {
                            val pngBytes = tmpPng.readBytes()
                            if (pngBytes.isNotEmpty()) {
                                storedName = noteFiles.batch(noteId = noteId, draftPlace = null, openText = openText, legend = extracted.title)
                                    .store("webclip-${System.currentTimeMillis()}.png", "png", pngBytes).storedName
                            }
                        }
                    } finally {
                        runCatching { tmpPng.delete() }
                    }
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
                            expectedUrl = meta.url,
                            expectedMode = meta.mode,
                            blockOrdinal = ordinalArg,
                        )
                    }
                } catch (_: ContainerLockedException) {
                    return@withContext WebClipRefreshResult.Failure("Conteneur verrouillé")
                }
                if (updated) WebClipRefreshResult.Success(noteId, storedName)
                else WebClipRefreshResult.Failure("Bloc Webclip modifié ou introuvable")
            }

            NoteeWebClipMode.ARTICLE -> {
                val html = webClipService.fetchText(meta.url).getOrElse { err ->
                    return@withContext WebClipRefreshResult.Failure(err.message ?: "Téléchargement impossible")
                }
                val extracted = WebClipArticleExtractor.extract(html, meta.url)
                val batch = noteFiles.batch(noteId = noteId, draftPlace = null, openText = openText, legend = extracted.title)
                val cover = extracted.heroImageUrl?.let { webClipService.downloadImageAttachment(it, "webclip-cover") }
                val storedName = cover?.bytes?.let { bytes ->
                    batch.store(cover.fileName, cover.extension, bytes).storedName
                }
                var rewrittenBody = extracted.markdownBody
                val extraImages = extracted.imageUrls
                    .filter { it != extracted.heroImageUrl }
                    .take(12)
                    .mapIndexedNotNull { idx, imgUrl ->
                        webClipService.downloadImageAttachment(imgUrl, "webclip-img-$idx")?.let { imgUrl to it }
                    }
                for ((remoteUrl, imgAtt) in extraImages) {
                    val stored = imgAtt.bytes?.let { batch.store(imgAtt.fileName, imgAtt.extension, it) }
                    if (stored != null) {
                        rewrittenBody = rewrittenBody.replace("]($remoteUrl)", "](${stored.storedName})")
                    }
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
                            newBodyMarkdown = rewrittenBody,
                            expectedUrl = meta.url,
                            expectedMode = meta.mode,
                            blockOrdinal = ordinalArg,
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
