package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.vault.PaneFile
import com.melanoxy.noteelus.data.vault.SealedNoteFiles
import com.melanoxy.noteelus.notee.NoteeEmbed
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.notee.isNoteeLineEnd
import com.melanoxy.noteelus.notee.noteeVideoLookOf
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeEmbedPlace
import kotlinx.coroutines.CancellationException

// The items of a paragraph some of whose lines are made only of embeds, ![légende](nom.ext) (4.14):
// the lines around them stay text, and the pictures that follow each other form one gallery. null
// when no line of the paragraph is made of embeds, so that the paragraph is read as usual. styled
// gives a line of text its styles and values
// sealedIn finds the files of a note of an encrypted container
internal suspend fun attachmentItemsOf(
    key: String, raw: String, storage: FileStorageManager, styled: (String) -> AnnotatedString = ::noteeStyledText,
    sealedIn: SealedNoteFiles? = null,
): List<CompositionItem>? {
    val items = mutableListOf<CompositionItem>()
    val gallery = mutableListOf<NoteeAttachedFile>()
    var textStart = -1
    var textEnd = 0

    fun nextKey() = "$key:${items.size}"
    fun endGallery() {
        if (gallery.isEmpty()) return
        items += CompositionItem.Attachment(nextKey(), NoteeAttachmentUiState(NoteeAttachmentKind.Gallery, gallery.toList()))
        gallery.clear()
    }
    fun endText() {
        if (textStart < 0) return
        items += CompositionItem.Text(nextKey(), styled(raw.substring(textStart, textEnd)))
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
                if (isWebAddress(embed.dest)) {
                    // Coil has no network module: a picture on the web is a link to it
                    endGallery()
                    items += CompositionItem.Text(nextKey(), styled("[${embed.alt.ifEmpty { embed.dest }.escapedForALabel()}](${embed.dest})"))
                } else {
                    val file = attachedFile(embed, storage, sealedIn)?.copy(place = place)
                    val kind = kindOf(embed.dest, isOnTheDevice = file != null)
                    if (kind == NoteeAttachmentKind.Gallery) gallery += requireNotNull(file) else {
                        endGallery()
                        items += CompositionItem.Attachment(
                            nextKey(), NoteeAttachmentUiState(kind, listOf(file ?: attachedFile(embed, path = "").copy(place = place))))
                    }
                }
            }
        }
        if (end == raw.length) break
        start = if (raw.startsWith("\r\n", end)) end + 2 else end + 1
    }
    endGallery()
    endText()
    return items.takeIf { isMadeOfEmbeds }
}

// The file of an embed when it is on this device, null when it is not
private suspend fun attachedFile(embed: NoteeEmbed, storage: FileStorageManager, sealedIn: SealedNoteFiles?): NoteeAttachedFile? {
    // A storage name is a plain file name: anything that could lead out of the folder is not looked up
    if ('/' in embed.dest || '\\' in embed.dest || embed.dest == "." || embed.dest == "..") return null
    when (val sealed = sealedIn?.fileOf(embed.dest)) {
        is PaneFile.At -> return attachedFile(embed, sealed.path)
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
    return if (exists) attachedFile(embed, path) else null
}

// A picture reads its {…} and ignores only what does not read in it, a video reads its width and
// side; a sound or a file ignores it all
private fun attachedFile(embed: NoteeEmbed, path: String): NoteeAttachedFile {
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
    )
}

private fun kindOf(name: String, isOnTheDevice: Boolean): NoteeAttachmentKind = when {
    !isOnTheDevice -> NoteeAttachmentKind.Missing
    else -> when (FileType.fromExtension(name.substringAfterLast('.', ""))) {
        FileType.PICTURE -> NoteeAttachmentKind.Gallery
        FileType.AUDIO -> NoteeAttachmentKind.Audio
        FileType.VIDEO -> NoteeAttachmentKind.Video
        FileType.RAW -> NoteeAttachmentKind.File
    }
}

private fun isWebAddress(dest: String) = dest.startsWith("https://", ignoreCase = true) || dest.startsWith("http://", ignoreCase = true)

// The text of a [label](address) link, with the marks that would end or break it written as text
private fun String.escapedForALabel() = replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
