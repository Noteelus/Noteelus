package com.melanoxy.noteelus.feature.editor.composition

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.isAttachmentOnlineOnly
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.vault.PaneFile
import com.melanoxy.noteelus.data.notes.vault.SealedNoteFiles
import com.melanoxy.noteelus.core.notee.NoteeEmbed
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.notee.format.isPendingImportDest
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.noteeVideoLookOf
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeEmbedPlace
import com.melanoxy.noteelus.feature.pane.noteeStyledText
import kotlinx.coroutines.CancellationException

// The items of a paragraph some of whose lines are made only of embeds, ![légende](nom.ext) (4.14):
// the lines around them stay text, and the pictures that follow each other form one gallery. null
// when no line of the paragraph is made of embeds, so that the paragraph is read as usual. styled
// gives a line of text its styles and values
// sealedIn finds the files of a note of an encrypted container
internal suspend fun attachmentItemsOf(
    key: String, raw: String, storage: FileStorageManager, styled: (String) -> AnnotatedString = ::noteeStyledText,
    sealedIn: SealedNoteFiles? = null,
    noteMediaStorage: NoteMediaStorage = NoteMediaStorage.LOCAL,
    isDriveConnected: Boolean = false,
    evictedNames: Set<String> = emptySet(),
    knownSizes: Map<String, Long> = emptyMap(),
    textSegmentItem: ((itemKey: String, segmentIndex: Int, segmentRaw: String) -> CompositionItem.Text)? = null,
): List<CompositionItem>? {
    val items = mutableListOf<CompositionItem>()
    val gallery = mutableListOf<NoteeAttachedFile>()
    var textStart = -1
    var textEnd = 0
    var textSegmentIndex = 0

    fun nextKey() = "$key:${items.size}"
    fun endGallery() {
        if (gallery.isEmpty()) return
        items += CompositionItem.Attachment(nextKey(), NoteeAttachmentUiState(NoteeAttachmentKind.Gallery, gallery.toList()))
        gallery.clear()
    }
    fun endText() {
        if (textStart < 0) return
        val itemKey = nextKey()
        val segIdx = textSegmentIndex++
        val segRaw = raw.substring(textStart, textEnd)
        items += textSegmentItem?.invoke(itemKey, segIdx, segRaw) ?: CompositionItem.Text(itemKey, styled(segRaw))
        textStart = -1
    }

    var isMadeOfEmbeds = false
    var start = 0
    while (true) {
        var end = start
        while (!isNoteeLineEnd(raw, end)) end++
        val embeds = readNoteeEmbeds(raw.substring(start, end))
        if (embeds == null) {
            endGallery()
            if (textStart < 0) textStart = start
            textEnd = end
        } else {
            isMadeOfEmbeds = true
            endText()
            embeds.forEachIndexed { index, embed ->
                val place = NoteeEmbedPlace(start, end, index)
                if (isPendingImportDest(embed.dest)) {
                    endGallery()
                    val pendingFile = attachedFile(embed = embed, path = "", sealedContainerUuid = sealedIn?.containerUuid).copy(place = place)
                    items += CompositionItem.Attachment(
                        nextKey(), NoteeAttachmentUiState(NoteeAttachmentKind.Importing, listOf(pendingFile)))
                } else if (isWebAddress(embed.dest)) {
                    // Coil has no network module: a picture on the web is a link to it
                    endGallery()
                    items += CompositionItem.Text(nextKey(), styled("[${embed.alt.ifEmpty { embed.dest }.escapedForALabel()}](${embed.dest})"))
                } else {
                    val file = attachedFile(embed, storage, sealedIn)?.copy(place = place)
                    val sizeBytes = knownSizes[embed.dest]
                    val isOnlineOnlyMissing = file == null && isDriveConnected && (
                        noteMediaStorage.isAttachmentOnlineOnly(embed.dest, sizeBytes) || embed.dest in evictedNames
                    )
                    val kind = kindOf(embed.dest, isOnTheDevice = file != null, isOnlineOnlyMissing = isOnlineOnlyMissing)
                    if (kind == NoteeAttachmentKind.Gallery) gallery += requireNotNull(file) else {
                        endGallery()
                        val localPosterPath = if (
                            (kind == NoteeAttachmentKind.Video || kind == NoteeAttachmentKind.OnlineOnly) &&
                            FileType.fromExtension(embed.dest.substringAfterLast('.', "")) == FileType.VIDEO
                        ) {
                            resolveLocalVideoPosterPath(embed.dest, storage, sealedIn)
                        } else {
                            null
                        }
                        val localSize = if (
                            (kind == NoteeAttachmentKind.Audio || kind == NoteeAttachmentKind.Pdf) &&
                            file != null
                        ) {
                            sizeBytes ?: sealedIn?.sizeOf(embed.dest) ?: runCatching { storage.fileSize(file.path) }.getOrNull()
                        } else {
                            sizeBytes
                        }
                        val resolvedFile = file?.let {
                            val withPoster = if (localPosterPath != null && it.posterPath == null) it.copy(posterPath = localPosterPath) else it
                            if (localSize != null && withPoster.sizeBytes == null) withPoster.copy(sizeBytes = localSize) else withPoster
                        } ?: attachedFile(
                            embed = embed,
                            path = "",
                            isTempFetch = isOnlineOnlyMissing && kind == NoteeAttachmentKind.Missing,
                            sizeBytes = sizeBytes,
                            posterPath = localPosterPath,
                            sealedContainerUuid = sealedIn?.containerUuid,
                        ).copy(place = place)
                        items += CompositionItem.Attachment(
                            nextKey(), NoteeAttachmentUiState(kind, listOf(resolvedFile)))
                    }
                }
            }
        }
        if (end == raw.length) break
        start = if (raw.startsWith("\r\n", end)) end + 2 else end + 1
    }
    if (!isMadeOfEmbeds) return null
    endGallery()
    endText()
    return items
}

// The file of an embed when it is on this device, null when it is not
private suspend fun attachedFile(embed: NoteeEmbed, storage: FileStorageManager, sealedIn: SealedNoteFiles?): NoteeAttachedFile? {
    // A storage name is a plain file name: anything that could lead out of the folder is not looked up
    if ('/' in embed.dest || '\\' in embed.dest || embed.dest == "." || embed.dest == "..") return null
    when (val sealed = sealedIn?.fileOf(embed.dest)) {
        is PaneFile.At -> return attachedFile(embed, sealed.path, sealedContainerUuid = sealedIn.containerUuid)
        PaneFile.Missing -> return null
        PaneFile.NotSealedYet, null -> Unit
    }
    val path = "${storage.getStoragePath()}/${embed.dest}"
    val exists = try {
        storage.fileExists(path)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }
    if (exists) return attachedFile(embed, path, sealedContainerUuid = sealedIn?.containerUuid)
    val tempExists = try {
        storage.tempFileExists(embed.dest)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    return if (tempExists) {
        attachedFile(embed, "${storage.getTempStoragePath()}/${embed.dest}", isTemporary = true, sealedContainerUuid = sealedIn?.containerUuid)
    } else null
}

// A picture reads its {…} and ignores only what does not read in it, a video reads its width and
// side; a sound or a file ignores it all
private fun attachedFile(
    embed: NoteeEmbed,
    path: String,
    isTemporary: Boolean = false,
    isTempFetch: Boolean = false,
    sizeBytes: Long? = null,
    posterPath: String? = null,
    sealedContainerUuid: String? = null,
): NoteeAttachedFile {
    val type = FileType.fromExtension(embed.dest.substringAfterLast('.', ""))
    val look = when (type) {
        FileType.PICTURE -> embed.look
        FileType.VIDEO -> noteeVideoLookOf(embed.attributes)
        else -> null
    }
    return NoteeAttachedFile(
        alt = embed.alt, name = embed.dest, path = path,
        hasIgnoredAttributes = look?.hasIgnoredKeys ?: (embed.attributes != null),
        look = look ?: NoteePictureLook(),
        isTemporary = isTemporary,
        isTempFetch = isTempFetch,
        sizeBytes = sizeBytes,
        posterPath = posterPath,
        sealedContainerUuid = sealedContainerUuid,
    )
}

private fun kindOf(name: String, isOnTheDevice: Boolean, isOnlineOnlyMissing: Boolean = false): NoteeAttachmentKind {
    val type = FileType.fromExtension(name.substringAfterLast('.', ""))
    return when {
        !isOnTheDevice -> if (isOnlineOnlyMissing && type != FileType.PICTURE) NoteeAttachmentKind.OnlineOnly else NoteeAttachmentKind.Missing
        else -> when (type) {
            FileType.PICTURE -> NoteeAttachmentKind.Gallery
            FileType.AUDIO -> NoteeAttachmentKind.Audio
            FileType.VIDEO -> NoteeAttachmentKind.Video
            FileType.PDF -> NoteeAttachmentKind.Pdf
            FileType.COMIC -> NoteeAttachmentKind.Comic
            FileType.RAW -> NoteeAttachmentKind.File
        }
    }
}

private suspend fun resolveLocalVideoPosterPath(
    storedName: String,
    storage: FileStorageManager,
    sealedIn: SealedNoteFiles?,
): String? = when {
    sealedIn != null -> sealedIn.posterPathOf(storedName)
    runCatching { storage.posterFileExists(storedName) }.getOrDefault(false) -> storage.posterPathOf(storedName)
    else -> null
}

private fun isWebAddress(dest: String) = dest.startsWith("https://", ignoreCase = true) || dest.startsWith("http://", ignoreCase = true)

// The text of a [label](address) link, with the marks that would end or break it written as text
private fun String.escapedForALabel() = replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
