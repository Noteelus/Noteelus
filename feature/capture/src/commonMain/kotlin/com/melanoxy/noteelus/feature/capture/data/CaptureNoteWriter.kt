package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.core.notee.formatWebClipBlock
import com.melanoxy.noteelus.core.common.formatLocalDate
import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.time.Clock

sealed class CaptureDestination {
    data object Inbox : CaptureDestination()
    data object ActiveNote : CaptureDestination()
    data class SpecificNote(val noteId: Long) : CaptureDestination()
    data class NewNote(val place: NotePlace? = null, val title: String? = null) : CaptureDestination()
}

sealed interface CaptureWriteResult {
    data class Saved(
        val noteId: Long,
        val noteTitle: String,
        val storedFileNames: List<String> = emptyList(),
    ) : CaptureWriteResult

    data object RequiresAppUnlock : CaptureWriteResult

    data class RequiresVaultUnlock(
        val containerId: Long,
        val containerName: String,
    ) : CaptureWriteResult

    data class Error(val message: String) : CaptureWriteResult
}

data class CaptureAttachmentInput(
    val fileName: String,
    val extension: String,
    val bytes: ByteArray? = null,
    val localFilePath: String? = null,
    val caption: String = "",
)

class CaptureNoteWriter(
    private val noteRepository: NoteRepository,
    private val noteFiles: NoteFiles,
    private val vault: ContainerVault?,
    private val appLock: AppLock?,
) {
    suspend fun writeTextCapture(
        destination: CaptureDestination,
        text: String,
        title: String? = null,
        sourceUrl: String? = null,
        prepend: Boolean = false,
    ): CaptureWriteResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return CaptureWriteResult.Error("Empty capture")
        val block = buildString {
            if (!title.isNullOrBlank()) {
                append("## ").append(title.trim()).append('\n')
            }
            append(cleaned)
            if (!sourceUrl.isNullOrBlank()) {
                append("\n> Source : ").append(sourceUrl.trim())
            }
        }
        return writeSnippet(destination, block, newNoteTitle = title, prepend = prepend)
    }

    suspend fun writeMediaCapture(
        destination: CaptureDestination,
        attachment: CaptureAttachmentInput,
        caption: String = "",
        prepend: Boolean = false,
    ): CaptureWriteResult {
        val target = resolveTargetForWrite(destination, suggestedTitle = caption.takeIf { it.isNotBlank() } ?: attachment.fileName.substringBeforeLast('.'))
        if (target is TargetResolution.Blocked) return target.result
        val resolved = (target as TargetResolution.Ready)

        val batch = noteFiles.batch(
            noteId = resolved.existingNote?.id,
            draftPlace = resolved.newNotePlace,
            openText = null,
            legend = caption,
        )
        val stored = when {
            attachment.bytes != null -> batch.store(attachment.fileName, attachment.extension, attachment.bytes)
            !attachment.localFilePath.isNullOrBlank() -> batch.storeLocalFile(attachment.fileName, attachment.extension, attachment.localFilePath)
            else -> return CaptureWriteResult.Error("No media data")
        }
        val altText = caption.trim().ifEmpty { attachment.fileName.substringBeforeLast('.') }
        val snippet = buildString {
            append("![${altText.replace("[", "(").replace("]", ")")}](${stored.storedName})")
            if (caption.isNotBlank()) {
                append('\n').append(caption.trim())
            }
        }
        return commitToTarget(resolved, snippet, prepend = prepend, storedNames = listOf(stored.storedName))
    }

    suspend fun writeWebClip(
        destination: CaptureDestination,
        meta: NoteeWebClipMeta,
        imageAttachment: CaptureAttachmentInput? = null,
        articleMarkdown: String? = null,
        extraImageAttachments: List<Pair<String, CaptureAttachmentInput>> = emptyList(),
    ): CaptureWriteResult {
        val target = resolveTargetForWrite(destination, suggestedTitle = meta.title)
        if (target is TargetResolution.Blocked) return target.result
        val resolved = (target as TargetResolution.Ready)

        val batch = noteFiles.batch(
            noteId = resolved.existingNote?.id,
            draftPlace = resolved.newNotePlace,
            openText = null,
            legend = meta.title,
        )
        val storedNames = mutableListOf<String>()
        val mainStoredName = imageAttachment?.let { att ->
            val stored = when {
                att.bytes != null -> batch.store(att.fileName, att.extension, att.bytes)
                !att.localFilePath.isNullOrBlank() -> batch.storeLocalFile(att.fileName, att.extension, att.localFilePath)
                else -> null
            }
            stored?.also { storedNames += it.storedName }?.storedName
        }

        var rewrittenBody = articleMarkdown
        if (rewrittenBody != null && extraImageAttachments.isNotEmpty()) {
            var body: String = rewrittenBody
            for ((remoteUrl, imgAtt) in extraImageAttachments) {
                val stored = imgAtt.bytes?.let { batch.store(imgAtt.fileName, imgAtt.extension, it) }
                if (stored != null) {
                    storedNames += stored.storedName
                    body = body.replace("]($remoteUrl)", "](${stored.storedName})")
                }
            }
            rewrittenBody = body
        }

        val block = formatWebClipBlock(
            meta = meta,
            imageStoredName = mainStoredName,
            imageAlt = meta.title,
            bodyMarkdown = rewrittenBody,
        )
        return commitToTarget(resolved, block, prepend = false, storedNames = storedNames)
    }

    suspend fun appendClipboardJournalEntry(
        noteId: Long,
        text: String?,
        sourceApp: String?,
        imageBytes: ByteArray?,
        imageFileName: String?,
        newestFirst: Boolean,
        includeSourceApp: Boolean,
        includeImages: Boolean,
    ): CaptureWriteResult {
        if (appLock?.state?.value?.isLocked == true) return CaptureWriteResult.RequiresAppUnlock
        val note = noteRepository.getNoteById(noteId).first()
            ?: return CaptureWriteResult.Error("Linked note not found")
        val lockedContainer = vault?.containerOfNote(noteId)?.takeIf { !vault.isOpen(it.uuid) }
        if (lockedContainer != null) {
            return CaptureWriteResult.RequiresVaultUnlock(lockedContainer.id, lockedContainer.name)
        }
        val stamp = currentTimestampLabel()
        val header = buildString {
            append("- **").append(stamp).append("**")
            if (includeSourceApp && !sourceApp.isNullOrBlank()) {
                append(" · _").append(sourceApp.trim()).append("_")
            }
        }
        val storedNames = mutableListOf<String>()
        val snippet = if (imageBytes != null && includeImages) {
            val batch = noteFiles.batch(noteId = noteId, draftPlace = null, openText = null, legend = sourceApp.orEmpty())
            val safeName = imageFileName ?: "clipboard-$stamp.png".replace(':', '-')
            val stored = batch.store(safeName, "png", imageBytes)
            storedNames += stored.storedName
            "$header\n![Clipboard](${stored.storedName})"
        } else {
            val cleanText = text?.trim().orEmpty()
            if (cleanText.isEmpty()) return CaptureWriteResult.Error("Empty clipboard entry")
            if ('\n' in cleanText) {
                val indented = cleanText.lines().joinToString("\n") { "  > $it" }
                "$header\n$indented"
            } else {
                "$header : $cleanText"
            }
        }
        val ok = noteRepository.appendOrPrependNoteContent(noteId, snippet, prepend = newestFirst)
        return if (ok) {
            CaptureWriteResult.Saved(noteId, note.title, storedNames)
        } else {
            CaptureWriteResult.Error("Could not update linked note")
        }
    }

    private suspend fun writeSnippet(
        destination: CaptureDestination,
        snippet: String,
        newNoteTitle: String? = null,
        prepend: Boolean = false,
    ): CaptureWriteResult {
        val target = resolveTargetForWrite(destination, suggestedTitle = newNoteTitle)
        if (target is TargetResolution.Blocked) return target.result
        return commitToTarget(target as TargetResolution.Ready, snippet, prepend = prepend)
    }

    private sealed interface TargetResolution {
        data class Ready(
            val existingNote: NoteEntity? = null,
            val newNotePlace: NotePlace? = null,
            val newNoteTitle: String = INBOX_NOTE_TITLE,
        ) : TargetResolution

        data class Blocked(val result: CaptureWriteResult) : TargetResolution
    }

    private suspend fun resolveTargetForWrite(
        destination: CaptureDestination,
        suggestedTitle: String? = null,
    ): TargetResolution {
        if (appLock?.state?.value?.isLocked == true) {
            return TargetResolution.Blocked(CaptureWriteResult.RequiresAppUnlock)
        }
        return when (destination) {
            is CaptureDestination.SpecificNote -> {
                val locked = vault?.containerOfNote(destination.noteId)?.takeIf { !vault.isOpen(it.uuid) }
                if (locked != null) {
                    return TargetResolution.Blocked(CaptureWriteResult.RequiresVaultUnlock(locked.id, locked.name))
                }
                val note = noteRepository.getNoteById(destination.noteId).first()
                    ?: return TargetResolution.Blocked(CaptureWriteResult.Error("Note introuvable"))
                TargetResolution.Ready(existingNote = note)
            }
            is CaptureDestination.ActiveNote -> {
                val openId = noteRepository.noteEditorSession.openNoteId
                if (openId != null) {
                    val locked = vault?.containerOfNote(openId)?.takeIf { !vault.isOpen(it.uuid) }
                    if (locked != null) {
                        return TargetResolution.Blocked(CaptureWriteResult.RequiresVaultUnlock(locked.id, locked.name))
                    }
                    val note = noteRepository.getNoteById(openId).first()
                    if (note != null && note.deletedAt == null) {
                        return TargetResolution.Ready(existingNote = note)
                    }
                }
                resolveInboxTarget()
            }
            is CaptureDestination.Inbox -> resolveInboxTarget()
            is CaptureDestination.NewNote -> {
                val place = destination.place ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
                    ?: return TargetResolution.Blocked(CaptureWriteResult.Error("Aucun dossier disponible"))
                val locked = vault?.containerOf(place)?.takeIf { !vault.isOpen(it.uuid) }
                if (locked != null) {
                    return TargetResolution.Blocked(CaptureWriteResult.RequiresVaultUnlock(locked.id, locked.name))
                }
                val title = destination.title?.trim()?.takeIf { it.isNotEmpty() }
                    ?: suggestedTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "Capture ${currentTimestampLabel()}"
                TargetResolution.Ready(newNotePlace = place, newNoteTitle = title)
            }
        }
    }

    private suspend fun resolveInboxTarget(): TargetResolution {
        val tree = noteRepository.getNotesTreeFlow().first()
        val inbox = tree.allNotes.firstOrNull {
            it.deletedAt == null && it.title.equals(INBOX_NOTE_TITLE, ignoreCase = true)
        }
        if (inbox != null) {
            val locked = vault?.containerOfNote(inbox.id)?.takeIf { !vault.isOpen(it.uuid) }
            if (locked != null) {
                return TargetResolution.Blocked(CaptureWriteResult.RequiresVaultUnlock(locked.id, locked.name))
            }
            return TargetResolution.Ready(existingNote = inbox)
        }
        val place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            ?: return TargetResolution.Blocked(CaptureWriteResult.Error("Aucun dossier disponible"))
        return TargetResolution.Ready(newNotePlace = place, newNoteTitle = INBOX_NOTE_TITLE)
    }

    private suspend fun commitToTarget(
        target: TargetResolution.Ready,
        snippet: String,
        prepend: Boolean,
        storedNames: List<String> = emptyList(),
    ): CaptureWriteResult {
        return try {
            if (target.existingNote != null) {
                val ok = noteRepository.appendOrPrependNoteContent(target.existingNote.id, snippet, prepend)
                if (ok) CaptureWriteResult.Saved(target.existingNote.id, target.existingNote.title, storedNames)
                else CaptureWriteResult.Error("Impossible d'écrire dans la note")
            } else {
                val place = target.newNotePlace ?: return CaptureWriteResult.Error("Emplacement introuvable")
                val id = noteRepository.createNote(
                    place = place,
                    title = target.newNoteTitle,
                    content = snippet,
                    uuid = randomUUID,
                )
                CaptureWriteResult.Saved(id, target.newNoteTitle, storedNames)
            }
        } catch (_: ContainerLockedException) {
            val noteId = target.existingNote?.id
            val locked = noteId?.let { vault?.containerOfNote(it) }
                ?: target.newNotePlace?.let { vault?.containerOf(it) }
            if (locked != null) CaptureWriteResult.RequiresVaultUnlock(locked.id, locked.name)
            else CaptureWriteResult.RequiresAppUnlock
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            AppDiagnostics.recordError(
                tag = "capture",
                event = "write_note_failed",
                throwable = t,
                reportToTelemetry = true,
            )
            CaptureWriteResult.Error(t.message ?: "Erreur d'écriture")
        }
    }

    private fun currentTimestampLabel(): String =
        formatLocalDate(Clock.System.now().toEpochMilliseconds(), "yyyy-MM-dd HH:mm")

    companion object {
        const val INBOX_NOTE_TITLE = "Captures"
    }
}
