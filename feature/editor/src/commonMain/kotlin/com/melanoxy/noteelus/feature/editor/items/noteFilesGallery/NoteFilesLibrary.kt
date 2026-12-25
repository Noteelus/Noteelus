package com.melanoxy.noteelus.feature.editor.items.noteFilesGallery

import com.melanoxy.noteelus.feature.shell.space.LanWebShareDialog
import com.melanoxy.noteelus.feature.shell.space.LanWebShareContent
import com.melanoxy.noteelus.data.lan.LanWebShare
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.feature.comic.ComicBookIcon
import com.melanoxy.noteelus.feature.comic.ComicCardProgress
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.comic.ComicReadingDirection
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAudioState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeEntry
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteePlayback
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowsDiagonal
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_gallery_note
import com.melanoxy.noteelus.core.resources.a11y_gallery_tag
import com.melanoxy.noteelus.core.resources.composition_attachment_open
import com.melanoxy.noteelus.core.resources.composition_audio_play
import com.melanoxy.noteelus.core.resources.composition_picture_open_large
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.gallery_badge_gif
import com.melanoxy.noteelus.core.resources.gallery_confirm_dedup_action
import com.melanoxy.noteelus.core.resources.gallery_confirm_dedup_message
import com.melanoxy.noteelus.core.resources.gallery_confirm_dedup_title
import com.melanoxy.noteelus.core.resources.gallery_confirm_delete_action
import com.melanoxy.noteelus.core.resources.gallery_confirm_delete_message
import com.melanoxy.noteelus.core.resources.gallery_confirm_delete_standalone_message
import com.melanoxy.noteelus.core.resources.gallery_confirm_delete_standalone_title
import com.melanoxy.noteelus.core.resources.gallery_confirm_delete_title
import com.melanoxy.noteelus.core.resources.gallery_filter_others
import com.melanoxy.noteelus.core.resources.gallery_filter_pictures
import com.melanoxy.noteelus.core.resources.gallery_filter_sounds
import com.melanoxy.noteelus.core.resources.gallery_filter_videos
import com.melanoxy.noteelus.core.resources.gallery_library_add
import com.melanoxy.noteelus.core.resources.gallery_library_chosen
import com.melanoxy.noteelus.core.resources.gallery_library_clean_duplicates
import com.melanoxy.noteelus.core.resources.gallery_library_clear
import com.melanoxy.noteelus.core.resources.gallery_library_delete_remnants
import com.melanoxy.noteelus.core.resources.gallery_library_delete_standalone
import com.melanoxy.noteelus.core.resources.gallery_library_hint_pointer
import com.melanoxy.noteelus.core.resources.gallery_library_hint_touch
import com.melanoxy.noteelus.core.resources.gallery_library_status_corrupted
import com.melanoxy.noteelus.core.resources.gallery_library_status_missing
import com.melanoxy.noteelus.core.resources.gallery_library_status_online_only
import com.melanoxy.noteelus.core.resources.gallery_library_status_orphan
import com.melanoxy.noteelus.core.resources.gallery_library_status_standalone
import com.melanoxy.noteelus.core.resources.gallery_library_status_trash_only
import com.melanoxy.noteelus.core.resources.gallery_library_used_in_count
import com.melanoxy.noteelus.core.resources.comic_add_to_library
import com.melanoxy.noteelus.core.resources.comic_remove_from_library
import com.melanoxy.noteelus.core.resources.gallery_tag_comics
import com.melanoxy.noteelus.core.resources.gallery_tag_corrupted
import com.melanoxy.noteelus.core.resources.gallery_tag_drive_duplicates
import com.melanoxy.noteelus.core.resources.gallery_tag_no_legend
import com.melanoxy.noteelus.core.resources.gallery_tag_online_only
import com.melanoxy.noteelus.core.resources.gallery_tag_pdf
import com.melanoxy.noteelus.core.resources.gallery_tag_sealed
import com.melanoxy.noteelus.core.resources.gallery_tag_unused
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// « Fichiers »: the gallery opened as a library, from the action bar or the drawer and not from
// « Joindre des fichiers » (docs/design/files-gallery.md, « The library »). The same mosaic, over
// every file of the notes — plus online-only Drive files, corrupted/missing references, 0-note
// remnants, and Drive duplicate copies, with targeted cleanup actions behind confirmation dialogs.

internal sealed interface LibraryCleanupPrompt {
    data class DeleteRemnants(val files: List<GalleryFile>) : LibraryCleanupPrompt
    data class DeleteStandalone(val files: List<GalleryFile>) : LibraryCleanupPrompt
    data class CleanDuplicates(val files: List<GalleryFile>) : LibraryCleanupPrompt
}

// What the library needs that the picker does not
class GalleryLibrary(
    // A click on a note of a file chosen
    val onGoToNote: (GalleryNote) -> Unit,
    openNote: OpenNote? = null,
    // Discovered LAN peers for direct one-shot sending from the Fichiers library
    val lanPeers: StateFlow<List<LanPeer>> = MutableStateFlow(emptyList()),
    val onSendFilesToLanPeer: ((List<GalleryFile>, LanPeer) -> Unit)? = null,
    val onSendDiskFileToLanPeer: ((LanPeer) -> Unit)? = null,
    // Native email sharing for one or more selected files from the Fichiers library
    val onEmailFiles: ((List<GalleryFile>) -> Unit)? = null,
    // Partager par lien / QR code, for files of the library or of the disk
    val linkShare: GalleryLinkShare? = null,
    // Targeted cleanup of 0-note remnants (local + Drive) and Drive duplicates (returns cleaned count)
    val onDeleteRemnants: (suspend (List<GalleryFile>) -> Int)? = null,
    val onCleanDriveDuplicates: (suspend (List<GalleryFile>) -> Int)? = null,
    // Import files from disk directly into Files without attaching them to any note
    val onImportFiles: (suspend () -> Int)? = null,
    val onImportDroppedFiles: (suspend (List<PlatformFile>) -> Int)? = null,
    val onDeleteStandalone: (suspend (List<GalleryFile>) -> Int)? = null,
) {
    // The note open in the editor, when one is and it takes files: without it no « Ajouter à la note
    // ouverte » is drawn. Known once the files are read (its side of the border is read with them)
    var openNote by mutableStateOf(openNote)

    // Pending confirmation dialog for destructive cleanup inside the library
    internal var cleanupPrompt by mutableStateOf<LibraryCleanupPrompt?>(null)
    internal var isCleaning by mutableStateOf(false)

    // What a link is being made for: its window shows over the library, which stays under it
    internal var sharingByLink by mutableStateOf<(suspend () -> LanWebShareContent?)?>(null)

    // The side of the border the open note is on: its encrypted container, null for a plain note
    class OpenNote(val containerUuid: String?)

    // Whether that file may go into the open note: a healthy local plain file into a plain note,
    // or a healthy local sealed file into a note of its own container, as in the picker
    fun takes(file: GalleryFile): Boolean = openNote.let { note ->
        note != null && file.containerUuid == note.containerUuid && file.canInsertIntoNote
    }
}

// What the library shares by link. pickFromDisk: the files chosen in the system's picker, null when none is
class GalleryLinkShare(
    val webShare: LanWebShare,
    val contentOf: suspend (List<GalleryFile>) -> LanWebShareContent?,
    val pickFromDisk: suspend () -> LanWebShareContent?,
)

// Playback and file-opening actions for the files gallery & library: lets videos and sounds play
// inside NoteeLargeView (including in-memory streaming for open encrypted containers) and opens
// PDFs and other documents via FileOpener, always stopping playback when the dialog closes or locks.
class GalleryMediaActions(
    val playback: StateFlow<NoteePlayback?>,
    val audio: StateFlow<NoteeAudioState>,
    val playsVideoItself: (String) -> Boolean,
    val playsSoundItself: (String) -> Boolean,
    val posterOf: suspend (NoteeAttachedFile, Int) -> VideoPoster?,
    val waveformOf: suspend (NoteeAttachedFile) -> AudioWaveform?,
    val onPlayOrPause: (NoteeAttachedFile) -> Unit,
    val onSeek: (NoteeAttachedFile, Long) -> Unit,
    val onVolumeChange: (Float) -> Unit,
    val onToggleMute: () -> Unit,
    val onToggleLoop: () -> Unit,
    val onPauseIfPlaying: (NoteeAttachedFile) -> Unit,
    val onFullWindow: (NoteeAttachedFile) -> Unit,
    val onOpenFile: (NoteeAttachedFile) -> Unit,
    val onStop: () -> Unit,
    val viewsPdfItself: Boolean = false,
    val pdfInfoOf: suspend (NoteeAttachedFile) -> PdfDocumentInfo? = { null },
    val pdfPageOf: suspend (NoteeAttachedFile, Int, Int) -> PdfPageImage? = { _, _, _ -> null },
    val viewsComicItself: Boolean = false,
    val comicOpener: ComicBookOpener? = null,
    val comicStateRepository: ComicStateRepository? = null,
    val comicReaderPreferences: ComicReaderPreferences? = null,
    val openComicSession: (suspend (GalleryFile, onDownloadProgress: (Float?) -> Unit) -> ComicBookSession?)? = null,
    val comicCoverPosterPathOf: (suspend (GalleryFile) -> String?)? = null,
)

// The library on screen: the gallery's dialog with what the library adds. It goes when an encrypted
// container that was open as it showed locks: nothing of a locked container stays listed (the app's
// own lock takes the dialog host's dialogs out, this one with them)
@Composable
fun NoteFilesLibraryDialog(
    state: NoteFilesGalleryState,
    library: GalleryLibrary,
    vaultState: StateFlow<VaultState>?,
    onShown: (Boolean) -> Unit,
    onClose: () -> Unit,
    onAdd: (List<GalleryFile>) -> Unit,
    onNewFiles: () -> Unit,
    media: GalleryMediaActions? = null,
) {
    DisposableEffect(state) {
        onShown(true)
        onDispose { onShown(false) }
    }
    if (vaultState != null) {
        val open = vaultState.collectAsState().value.open
        val atFirst = remember(state) { open }
        val close by rememberUpdatedState(onClose)
        LaunchedEffect(open) {
            if (!open.containsAll(atFirst)) {
                media?.onStop()
                close()
            }
        }
    }
    val scope = rememberCoroutineScope()
    val onImportDropped = library.onImportDroppedFiles
    NoteFilesGalleryDialog(
        state = state,
        onBack = onClose,
        onClose = onClose,
        onAdd = onAdd,
        onNewFiles = onNewFiles,
        onFilesDropped = if (onImportDropped != null) { files ->
            scope.launch {
                if (onImportDropped(files) > 0) state.reload()
            }
        } else null,
        library = library,
        media = media,
    )
    val linkShare = library.linkShare
    val sharing = library.sharingByLink
    if (linkShare != null && sharing != null) {
        LanWebShareDialog(linkShare.webShare, load = sharing, onClose = { library.sharingByLink = null })
    }
}

// ---- THE TAGS THE APP GIVES ----

// The tags the app gives a file by itself, read without opening it (docs/BACKLOG.md, row W): its
// kind, what its name and lines say, plus diagnostic status tags (unused remnants, corrupted/missing,
// Drive duplicates, online-only).
enum class GalleryTag {
    Pictures, Videos, Sounds, Others, Gif, Pdf, Comics, NoLegend, Sealed, Unused, Corrupted, DriveDuplicates, OnlineOnly;

    fun holdsFor(file: GalleryFile): Boolean = when (this) {
        Pictures -> file.kind == GalleryKind.Picture || file.kind == GalleryKind.Gif
        Videos -> file.kind == GalleryKind.Video
        Sounds -> file.kind == GalleryKind.Sound
        Others -> file.kind == GalleryKind.Other
        Gif -> file.kind == GalleryKind.Gif
        Pdf -> file.extension.equals("pdf", ignoreCase = true)
        Comics -> FileType.fromExtension(file.extension) == FileType.COMIC
        // No words were written for it: no legend that says more than its name, no description
        NoLegend -> !file.hasWords
        Sealed -> file.isSealed
        Unused -> file.isUnused
        Corrupted -> file.isBroken
        DriveDuplicates -> file.hasDriveDuplicates
        OnlineOnly -> file.isOnlineOnly
    }

    // The kind a tag is of: its own for a kind, Images for GIF, Autres for PDF. null for a tag a file
    // of any kind may have
    val kind: GalleryTag?
        get() = when (this) {
            Pictures, Gif -> Pictures
            Videos -> Videos
            Sounds -> Sounds
            Others, Pdf, Comics -> Others
            NoLegend, Sealed, Unused, Corrupted, DriveDuplicates, OnlineOnly -> null
        }

    val isWarning: Boolean
        get() = this == Unused || this == DriveDuplicates

    val isError: Boolean
        get() = this == Corrupted
}

// The tags chosen once that one is clicked. Two tags chosen: both must hold. But a file has one kind
// only: a tag of another kind replaces the ones chosen of the first (Vidéos replaces Images, and GIF
// with it; PDF replaces Sons), where two that would never hold together would show nothing
fun Set<GalleryTag>.toggled(tag: GalleryTag): Set<GalleryTag> =
    if (tag in this) this - tag
    else filterTo(LinkedHashSet()) { it.kind == null || tag.kind == null || it.kind == tag.kind } + tag

private fun labelOf(tag: GalleryTag): StringResource = when (tag) {
    GalleryTag.Pictures -> Res.string.gallery_filter_pictures
    GalleryTag.Videos -> Res.string.gallery_filter_videos
    GalleryTag.Sounds -> Res.string.gallery_filter_sounds
    GalleryTag.Others -> Res.string.gallery_filter_others
    GalleryTag.Gif -> Res.string.gallery_badge_gif
    GalleryTag.Pdf -> Res.string.gallery_tag_pdf
    GalleryTag.Comics -> Res.string.gallery_tag_comics
    GalleryTag.NoLegend -> Res.string.gallery_tag_no_legend
    GalleryTag.Sealed -> Res.string.gallery_tag_sealed
    GalleryTag.Unused -> Res.string.gallery_tag_unused
    GalleryTag.Corrupted -> Res.string.gallery_tag_corrupted
    GalleryTag.DriveDuplicates -> Res.string.gallery_tag_drive_duplicates
    GalleryTag.OnlineOnly -> Res.string.gallery_tag_online_only
}

private fun glyphOf(tag: GalleryTag): ImageVector = when (tag) {
    GalleryTag.Pictures -> ToolbarIconPack.Polaroid
    GalleryTag.Videos -> VideoIcon
    GalleryTag.Sounds -> MusicIcon
    GalleryTag.Others -> ActionbarIconPack.FileDescription
    GalleryTag.Gif -> GifIcon
    GalleryTag.Pdf -> ActionbarIconPack.FileTypePdf
    GalleryTag.Comics -> ComicBookIcon
    GalleryTag.NoLegend -> NoLegendIcon
    GalleryTag.Sealed -> ActionbarIconPack.Lock
    GalleryTag.Unused -> UnusedIcon
    GalleryTag.Corrupted -> AlertTriangleIcon
    GalleryTag.DriveDuplicates -> DuplicatesIcon
    GalleryTag.OnlineOnly -> CloudOnlyIcon
}

internal val TAG_HEIGHT = 32.dp

// What a file chosen takes under the hairline on a computer: its line, then its notes
private val CHOSEN_HEIGHT = 56.dp

// The row of the tags, under the search: first the filters put on the view, each with its cross,
// and a hairline; then the tags the app gives, each with its sign, which says it is the app's (the
// owner's own, later, are plain words with a cross). It scrolls sideways where the width is short,
// its end fading into the card, and comes back to its start when a filter is put, so that it is seen
@Composable
internal fun GalleryTags(state: NoteFilesGalleryState, tags: List<Pair<GalleryTag, Int>>, modifier: Modifier, side: Dp, isNarrow: Boolean) {
    val scroll = rememberScrollState()
    LaunchedEffect(state.viewFilters) { if (state.viewFilters.isNotEmpty()) scroll.animateScrollTo(0) }
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            state.viewFilters.forEach { filter -> ViewFilterChip(state, filter, isNarrow) }
            if (state.viewFilters.isNotEmpty()) Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(18.dp).background(Notee.colors.border))
            tags.forEach { (tag, count) -> TagChip(state, tag, count, showsCount = !isNarrow) }
        }
        val card = Notee.colors.dialogBg
        if (scroll.canScrollBackward) Box(Modifier.align(Alignment.CenterStart).width(side + 12.dp).height(TAG_HEIGHT).background(Brush.horizontalGradient(listOf(card, card.copy(alpha = 0f)))))
        if (scroll.canScrollForward) Box(Modifier.align(Alignment.CenterEnd).width(side + 12.dp).height(TAG_HEIGHT).background(Brush.horizontalGradient(listOf(card.copy(alpha = 0f), card))))
    }
}

@Composable
private fun TagChip(state: NoteFilesGalleryState, tag: GalleryTag, count: Int, showsCount: Boolean) {
    val isChosen = tag in state.tags
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val toneColor = when {
        tag.isError -> colors.error
        tag.isWarning -> AmberGoldColor
        else -> colors.accent
    }
    val background by animateColorAsState(
        when {
            isChosen -> toneColor.copy(alpha = if (isPressed) 0.24f else if (isHovered) 0.2f else 0.14f).compositeOver(colors.dialogBg)
            isPressed -> colors.selectedBg.compositeOver(rest)
            isHovered -> colors.menuLit.compositeOver(rest)
            else -> rest
        },
        tween(durationMillis = 120),
    )
    val outline = when {
        isFocused -> colors.focus
        isChosen -> toneColor.copy(alpha = 0.6f)
        tag.isError -> colors.error.copy(alpha = 0.35f)
        tag.isWarning -> AmberGoldColor.copy(alpha = 0.4f)
        else -> colors.dividerSoft
    }
    val iconTint = when {
        isChosen -> toneColor
        tag.isError -> colors.error.copy(alpha = 0.85f)
        tag.isWarning -> AmberGoldColor.copy(alpha = 0.9f)
        else -> colors.textFaded.copy(alpha = 0.72f)
    }
    val label = stringResource(labelOf(tag))
    val spoken = pluralStringResource(Res.plurals.a11y_gallery_tag, count, label, count)
    Row(
        modifier = Modifier.height(TAG_HEIGHT).clip(shape).background(background).border(if (isFocused) 1.5.dp else 1.dp, outline, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .toggleable(value = isChosen, interactionSource = interaction, indication = null, role = Role.Checkbox) {
                state.tags = state.tags.toggled(tag)
                state.current = 0
            }
            .padding(start = 9.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = glyphOf(tag), contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
        Text(
            modifier = Modifier.padding(start = 6.dp),
            text = label,
            maxLines = 1,
            style = words(13.sp, if (isChosen) FontWeight.SemiBold else FontWeight.Medium, if (isChosen) colors.textDefault else colors.textFaded),
        )
        if (showsCount) Text(
            modifier = Modifier.padding(start = 6.dp),
            text = count.toString(),
            maxLines = 1,
            style = words(11.5.sp, FontWeight.Medium, if (isChosen) colors.textFaded else colors.textHint),
        )
    }
}

// ---- THE BOTTOM: THE FILES CHOSEN, THEIR NOTES, DIAGNOSTICS, CLEANUP, « AJOUTER À LA NOTE OUVERTE » ----

@Composable
internal fun LibraryBottom(
    state: NoteFilesGalleryState,
    library: GalleryLibrary,
    isNarrow: Boolean,
    hasAPointer: Boolean,
    side: Dp,
    onAdd: (List<GalleryFile>) -> Unit,
    media: GalleryMediaActions? = null,
    onOpenFile: ((GalleryFile) -> Unit)? = null,
) {
    val chosen = state.chosenFiles()
    val around = Modifier.fillMaxWidth().animateContentSize(tween(durationMillis = 140))
        .padding(start = side, end = side, top = if (isNarrow) 12.dp else 14.dp, bottom = if (isNarrow) 14.dp else 16.dp)
    if (chosen.isEmpty()) {
        // On a computer it keeps the height the files chosen take, so that the mosaic does not move at the first click
        Row(around.heightIn(min = if (isNarrow) 36.dp else CHOSEN_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
            // Said while there is a file to click: not under a search or tags that show none
            if (state.shown().isNotEmpty()) Text(
                text = stringResource(if (hasAPointer) Res.string.gallery_library_hint_pointer else Res.string.gallery_library_hint_touch),
                style = quiet(13.sp).copy(lineHeight = 18.sp),
            )
        }
        return
    }
    val notes = remember(chosen) { chosen.flatMap { it.notes }.distinctBy { it.id } }
    val goes = remember(chosen, library) { chosen.filter(library::takes) }
    val remnantTargets = remember(chosen) { chosen.filter { it.canDeleteRemnant } }
    val standaloneTargets = remember(chosen) { chosen.filter { it.canDeleteStandalone } }
    val duplicateTargets = remember(chosen) { chosen.filter { it.canCleanDriveDuplicates } }
    val singleFile = chosen.singleOrNull()
    val singleOpenable = singleFile?.takeIf { onOpenFile != null && canOpenFromGallery(it, media) }

    val what: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.weight(1f, fill = false),
                    text = if (singleFile != null) titleOf(singleFile) else pluralStringResource(Res.plurals.gallery_library_chosen, chosen.size, chosen.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = words(14.sp, FontWeight.SemiBold, Notee.colors.textDefault, 20.sp),
                )
                if (singleFile != null) Text(
                    modifier = Modifier.padding(start = 8.dp),
                    text = factsOf(singleFile, withNotes = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = quiet(12.5.sp),
                ) else Text(
                    modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button) { state.chosen.clear() }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    text = stringResource(Res.string.gallery_library_clear),
                    maxLines = 1,
                    style = words(12.5.sp, FontWeight.Medium, Notee.colors.accent),
                )
            }
            if (notes.isNotEmpty()) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.padding(end = 8.dp),
                    text = pluralStringResource(Res.plurals.gallery_library_used_in_count, notes.size, notes.size),
                    maxLines = 1,
                    style = quiet(12.5.sp),
                )
                // Many notes scroll sideways, the row's end fading into the card where more wait
                val scroll = rememberScrollState()
                Box(Modifier.weight(1f)) {
                    Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        notes.forEach { note -> NoteChip(note, library.onGoToNote) }
                    }
                    val card = Notee.colors.dialogBg
                    if (scroll.canScrollBackward) Box(Modifier.align(Alignment.CenterStart).width(24.dp).height(28.dp).background(Brush.horizontalGradient(listOf(card, card.copy(alpha = 0f)))))
                    if (scroll.canScrollForward) Box(Modifier.align(Alignment.CenterEnd).width(24.dp).height(28.dp).background(Brush.horizontalGradient(listOf(card.copy(alpha = 0f), card))))
                }
            } else if (singleFile != null) {
                if (singleFile.isStandalone) {
                    Text(
                        modifier = Modifier.padding(top = 6.dp),
                        text = stringResource(Res.string.gallery_library_status_standalone),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = quiet(12.5.sp),
                    )
                } else {
                    val statusText = when {
                        singleFile.trashNoteCount > 0 -> pluralStringResource(Res.plurals.gallery_library_status_trash_only, singleFile.trashNoteCount, singleFile.trashNoteCount)
                        singleFile.isOrphan -> stringResource(Res.string.gallery_library_status_orphan)
                        else -> null
                    }
                    if (statusText != null) {
                        Text(
                            modifier = Modifier.padding(top = 6.dp),
                            text = statusText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = words(12.5.sp, FontWeight.Medium, AmberGoldColor),
                        )
                    }
                }
            }
            if (singleFile != null && (singleFile.isCorrupted || singleFile.isMissing || singleFile.isOnlineOnly)) {
                val diagText = when {
                    singleFile.isCorrupted -> stringResource(Res.string.gallery_library_status_corrupted)
                    singleFile.isMissing -> stringResource(Res.string.gallery_library_status_missing)
                    singleFile.isOnlineOnly -> stringResource(Res.string.gallery_library_status_online_only)
                    else -> null
                }
                val diagColor = when {
                    singleFile.isCorrupted || singleFile.isMissing -> Notee.colors.error
                    else -> Notee.colors.textFaded
                }
                if (diagText != null) {
                    Text(
                        modifier = Modifier.padding(top = 4.dp),
                        text = diagText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = words(12.sp, FontWeight.Medium, diagColor),
                    )
                }
            }
        }
    }

    val cleanDuplicatesBtn: (@Composable (Modifier) -> Unit)? =
        if (duplicateTargets.isNotEmpty() && library.onCleanDriveDuplicates != null) {
            { modifier ->
                OutlinedButton(
                    onClick = { library.cleanupPrompt = LibraryCleanupPrompt.CleanDuplicates(duplicateTargets) },
                    enabled = !library.isCleaning,
                    modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    border = BorderStroke(1.dp, AmberGoldColor.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AmberGoldColor.copy(alpha = 0.1f).compositeOver(Notee.colors.dialogBg),
                        contentColor = Notee.colors.textDefault,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = DuplicatesIcon,
                        contentDescription = null,
                        tint = AmberGoldColor,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = pluralStringResource(Res.plurals.gallery_library_clean_duplicates, duplicateTargets.size, duplicateTargets.size),
                        maxLines = 1,
                    )
                }
            }
        } else null

    val deleteRemnantsBtn: (@Composable (Modifier) -> Unit)? =
        if (remnantTargets.isNotEmpty() && library.onDeleteRemnants != null) {
            { modifier ->
                OutlinedButton(
                    onClick = { library.cleanupPrompt = LibraryCleanupPrompt.DeleteRemnants(remnantTargets) },
                    enabled = !library.isCleaning,
                    modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    border = BorderStroke(1.dp, Notee.colors.error.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Notee.colors.error.copy(alpha = 0.08f).compositeOver(Notee.colors.dialogBg),
                        contentColor = Notee.colors.error,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Text(
                        text = pluralStringResource(Res.plurals.gallery_library_delete_remnants, remnantTargets.size, remnantTargets.size),
                        maxLines = 1,
                    )
                }
            }
        } else null

    val openSingle: (@Composable (Modifier) -> Unit)? = singleOpenable?.let { file ->
        { modifier ->
            OutlinedButton(
                onClick = { onOpenFile?.invoke(file) },
                modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                shape = RoundedCornerShape(CornerShapeInSize),
                border = BorderStroke(1.dp, Notee.colors.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg),
                    contentColor = Notee.colors.textDefault,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Icon(
                    imageVector = openActionIconOf(file.kind),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(text = stringResource(openActionLabelOf(file.kind)), maxLines = 1)
            }
        }
    }
    val comicRepo = media?.comicStateRepository
    val comicStatesMap = comicRepo?.states?.collectAsState()?.value.orEmpty()
    val pdfComicScope = rememberCoroutineScope()
    val isSinglePdfInComicLib = singleFile != null && comicStatesMap[singleFile.storedName]?.isComicPdf == true
    val comicTint = if (Notee.colors.isDark) Color(0xFF818CF8) else Color(0xFF4338CA)
    val togglePdfComicLibraryBtn: (@Composable (Modifier) -> Unit)? =
        if (singleFile != null && singleFile.extension.equals("pdf", ignoreCase = true) && comicRepo != null) {
            { modifier ->
                OutlinedButton(
                    onClick = {
                        pdfComicScope.launch {
                            comicRepo.setPdfInComicLibrary(
                                storedName = singleFile.storedName,
                                included = !isSinglePdfInComicLib,
                                sealedContainerUuid = if (singleFile.isSealed) singleFile.containerUuid else null,
                            )
                        }
                    },
                    modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    border = BorderStroke(1.dp, comicTint.copy(alpha = if (isSinglePdfInComicLib) 0.7f else 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSinglePdfInComicLib) comicTint.copy(alpha = 0.12f).compositeOver(Notee.colors.dialogBg)
                        else Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg),
                        contentColor = if (isSinglePdfInComicLib) comicTint else Notee.colors.textDefault,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = ComicBookIcon,
                        contentDescription = null,
                        tint = comicTint,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isSinglePdfInComicLib) Res.string.comic_remove_from_library else Res.string.comic_add_to_library,
                        ),
                        maxLines = 1,
                    )
                }
            }
        } else null
    val filterFrom: (@Composable (Modifier) -> Unit)? =
        if (canFilterFrom(chosen, searchesFilesByMeaning())) { modifier -> ViewFilterButton(state, chosen, modifier) } else null
    val add: (@Composable (Modifier) -> Unit)? = if (goes.isNotEmpty()) {
        { modifier ->
            Button(
                onClick = { onAdd(goes) },
                modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                shape = RoundedCornerShape(CornerShapeInSize),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Text(text = pluralStringResource(Res.plurals.gallery_library_add, goes.size, goes.size), maxLines = 1)
            }
        }
    } else null

    val deleteStandaloneBtn: (@Composable (Modifier) -> Unit)? =
        if (standaloneTargets.isNotEmpty() && library.onDeleteStandalone != null) {
            { modifier ->
                OutlinedButton(
                    onClick = { library.cleanupPrompt = LibraryCleanupPrompt.DeleteStandalone(standaloneTargets) },
                    enabled = !library.isCleaning,
                    modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    border = BorderStroke(1.dp, Notee.colors.error.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Notee.colors.error.copy(alpha = 0.08f).compositeOver(Notee.colors.dialogBg),
                        contentColor = Notee.colors.error,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Text(
                        text = pluralStringResource(Res.plurals.gallery_library_delete_standalone, standaloneTargets.size, standaloneTargets.size),
                        maxLines = 1,
                    )
                }
            }
        } else null

    val actions = listOfNotNull(cleanDuplicatesBtn, deleteRemnantsBtn, deleteStandaloneBtn, filterFrom, togglePdfComicLibraryBtn, openSingle, add)
    if (isNarrow) Column(around) {
        what(Modifier.fillMaxWidth())
        if (actions.isNotEmpty()) Row(
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            actions.forEach { btn -> btn(Modifier.height(44.dp)) }
        }
    } else Row(around.heightIn(min = CHOSEN_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        what(Modifier.weight(1f))
        if (actions.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                actions.forEach { btn -> btn(Modifier.height(CONTROL)) }
            }
        }
    }
}

// Confirmation overlay drawn above the library card before deleting remnants or cleaning Drive duplicates
@Composable
internal fun LibraryCleanupConfirmOverlay(
    state: NoteFilesGalleryState,
    library: GalleryLibrary,
) {
    val prompt = library.cleanupPrompt ?: return
    val scope = rememberCoroutineScope()
    val isDelete = prompt is LibraryCleanupPrompt.DeleteRemnants || prompt is LibraryCleanupPrompt.DeleteStandalone
    val count = when (prompt) {
        is LibraryCleanupPrompt.DeleteRemnants -> prompt.files.size
        is LibraryCleanupPrompt.DeleteStandalone -> prompt.files.size
        is LibraryCleanupPrompt.CleanDuplicates -> prompt.files.size
    }
    val title = when (prompt) {
        is LibraryCleanupPrompt.DeleteRemnants -> pluralStringResource(Res.plurals.gallery_confirm_delete_title, count, count)
        is LibraryCleanupPrompt.DeleteStandalone -> pluralStringResource(Res.plurals.gallery_confirm_delete_standalone_title, count, count)
        is LibraryCleanupPrompt.CleanDuplicates -> pluralStringResource(Res.plurals.gallery_confirm_dedup_title, count, count)
    }
    val message = when (prompt) {
        is LibraryCleanupPrompt.DeleteRemnants -> stringResource(Res.string.gallery_confirm_delete_message)
        is LibraryCleanupPrompt.DeleteStandalone -> stringResource(Res.string.gallery_confirm_delete_standalone_message)
        is LibraryCleanupPrompt.CleanDuplicates -> stringResource(Res.string.gallery_confirm_dedup_message)
    }
    val confirmLabel = when (prompt) {
        is LibraryCleanupPrompt.DeleteRemnants, is LibraryCleanupPrompt.DeleteStandalone -> stringResource(Res.string.gallery_confirm_delete_action)
        is LibraryCleanupPrompt.CleanDuplicates -> stringResource(Res.string.gallery_confirm_dedup_action)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(enabled = !library.isCleaning, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                library.cleanupPrompt = null
            },
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(CornerShapeInSize),
            elevation = CardDefaults.cardElevation(defaultElevation = BigElevation),
            colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
            border = BorderStroke(1.dp, Notee.colors.border),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = title,
                    style = words(16.sp, FontWeight.SemiBold, Notee.colors.textDefault, 22.sp),
                )
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = message,
                    style = quiet(13.5.sp).copy(lineHeight = 19.sp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { library.cleanupPrompt = null },
                        enabled = !library.isCleaning,
                        modifier = Modifier.height(CONTROL).pointerHoverIcon(PointerIcon.Hand),
                        shape = RoundedCornerShape(CornerShapeInSize),
                    ) {
                        Text(text = stringResource(Res.string.dialog_box_dismiss_button), color = Notee.colors.textDefault)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (library.isCleaning) return@Button
                            library.isCleaning = true
                            scope.launch {
                                try {
                                    when (prompt) {
                                        is LibraryCleanupPrompt.DeleteRemnants -> library.onDeleteRemnants?.invoke(prompt.files)
                                        is LibraryCleanupPrompt.DeleteStandalone -> library.onDeleteStandalone?.invoke(prompt.files)
                                        is LibraryCleanupPrompt.CleanDuplicates -> library.onCleanDriveDuplicates?.invoke(prompt.files)
                                    }
                                    state.reload()
                                } finally {
                                    library.isCleaning = false
                                    library.cleanupPrompt = null
                                }
                            }
                        },
                        enabled = !library.isCleaning,
                        modifier = Modifier.height(CONTROL).pointerHoverIcon(PointerIcon.Hand),
                        shape = RoundedCornerShape(CornerShapeInSize),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDelete) Notee.colors.error else Notee.colors.accent,
                            contentColor = if (isDelete) Notee.colors.onError else Notee.colors.onAccent,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) {
                        if (library.isCleaning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = if (isDelete) Notee.colors.onError else Notee.colors.onAccent,
                            )
                        } else {
                            Text(text = confirmLabel, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// A note that uses a file chosen: a quiet chip, a click goes to it
@Composable
private fun NoteChip(note: GalleryNote, onGoTo: (GalleryNote) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize - 1.dp)
    val rest = colors.insetBg.compositeOver(colors.dialogBg)
    val title = titleOf(note)
    val spoken = stringResource(Res.string.a11y_gallery_note, title)
    Row(
        modifier = Modifier.height(28.dp).clip(shape).background(if (isHovered) colors.menuLit.compositeOver(rest) else rest)
            .border(1.dp, if (isHovered) colors.border else colors.dividerSoft, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onGoTo(note) }
            .padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = ActionbarIconPack.FileDescription, contentDescription = null, tint = if (isHovered) colors.accent else colors.textFaded.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
        Text(
            modifier = Modifier.padding(start = 6.dp).widthIn(max = 200.dp),
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = words(12.5.sp, FontWeight.Medium, colors.textDefault),
        )
    }
}

// ---- THE LARGE VIEW ----

internal const val LIBRARY_LARGE_KEY = "library"

internal fun openActionLabelOf(kind: GalleryKind): StringResource = when (kind) {
    GalleryKind.Picture, GalleryKind.Gif, GalleryKind.Video -> Res.string.composition_picture_open_large
    GalleryKind.Sound -> Res.string.composition_audio_play
    GalleryKind.Other -> Res.string.composition_attachment_open
}

internal fun openActionIconOf(kind: GalleryKind): ImageVector = when (kind) {
    GalleryKind.Picture, GalleryKind.Gif, GalleryKind.Video -> ActionbarIconPack.ArrowsDiagonal
    GalleryKind.Sound -> Icons.Filled.PlayArrow
    GalleryKind.Other -> NoteeIconPack.FullWindow
}

internal fun galleryAttachedFileOf(file: GalleryFile): NoteeAttachedFile = NoteeAttachedFile(
    alt = file.caption ?: file.name?.substringBeforeLast('.') ?: "",
    name = file.storedName,
    path = file.path,
    hasIgnoredAttributes = false,
    sizeBytes = file.size,
)

// Whether a file opens inside NoteeLargeView: only locally available, healthy files can open directly.
internal fun opensLarge(file: GalleryFile, media: GalleryMediaActions? = null): Boolean {
    if (!file.isLocal || file.isCorrupted || file.isMissing) return false
    return when (file.kind) {
        GalleryKind.Picture, GalleryKind.Gif -> true
        GalleryKind.Video, GalleryKind.Sound -> media != null
        GalleryKind.Other -> when {
            file.extension.equals("pdf", ignoreCase = true) -> media?.viewsPdfItself == true
            FileType.fromExtension(file.extension) == FileType.COMIC -> media?.viewsComicItself == true
            else -> false
        }
    }
}

// Whether a file can be opened directly from the gallery/library (large viewer or system FileOpener)
internal fun canOpenFromGallery(file: GalleryFile, media: GalleryMediaActions? = null): Boolean {
    if (!file.isLocal || file.isCorrupted || file.isMissing) return false
    if (file.extension.equals("noteeboard", ignoreCase = true)) return false
    return opensLarge(file, media) || (file.kind == GalleryKind.Other && media != null)
}

// The pictures, gifs, videos and sounds shown, as the Stage walks them in the mosaic's order
internal fun libraryLargeEntries(
    files: List<GalleryFile>,
    media: GalleryMediaActions? = null,
    lanPeers: List<LanPeer> = emptyList(),
    onEmailFile: ((GalleryFile) -> Unit)? = null,
    onSendFileToLanPeer: ((GalleryFile, LanPeer) -> Unit)? = null,
    onShareFileByLink: ((GalleryFile) -> Unit)? = null,
): List<NoteeLargeEntry> = files.mapIndexed { index, galleryFile ->
    val attached = galleryAttachedFileOf(galleryFile)
    val canShare = galleryFile.isLocal && !galleryFile.isBroken
    val emailAction: ((NoteeAttachedFile) -> Unit)? = if (canShare && onEmailFile != null) { _ -> onEmailFile(galleryFile) } else null
    val lanSendAction: ((NoteeAttachedFile, LanPeer) -> Unit)? = if (canShare && onSendFileToLanPeer != null) { _, peer -> onSendFileToLanPeer(galleryFile, peer) } else null
    val linkAction: ((NoteeAttachedFile) -> Unit)? = if (canShare && onShareFileByLink != null) { _ -> onShareFileByLink(galleryFile) } else null
    val kind = when {
        galleryFile.kind == GalleryKind.Gif -> NoteeLargeKind.Gif
        galleryFile.kind == GalleryKind.Video -> NoteeLargeKind.Video
        galleryFile.kind == GalleryKind.Sound -> NoteeLargeKind.Audio
        galleryFile.extension.equals("pdf", ignoreCase = true) -> NoteeLargeKind.Pdf
        FileType.fromExtension(galleryFile.extension) == FileType.COMIC -> NoteeLargeKind.Comic
        else -> NoteeLargeKind.Picture
    }
    val uiState = when {
        galleryFile.kind == GalleryKind.Video -> NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Video,
            files = listOf(attached),
            playback = media?.playback ?: MutableStateFlow(null),
            audio = media?.audio ?: MutableStateFlow(NoteeAudioState()),
            playsItself = media?.playsVideoItself?.invoke(galleryFile.storedName) ?: false,
            onOpen = { f -> media?.onOpenFile?.invoke(f) },
            onPlayOrPause = { f -> media?.onPlayOrPause?.invoke(f) },
            onSeek = { f, pos -> media?.onSeek?.invoke(f, pos) },
            onVolumeChange = { v -> media?.onVolumeChange?.invoke(v) },
            onToggleMute = { media?.onToggleMute?.invoke() },
            posterOf = { f, w -> media?.posterOf?.invoke(f, w) },
            onPauseIfPlaying = { f -> media?.onPauseIfPlaying?.invoke(f) },
            onFullWindow = { f -> media?.onFullWindow?.invoke(f) },
            onEmailAttachment = emailAction,
            lanPeers = lanPeers,
            onSendToLanPeer = lanSendAction,
            onShareByLink = linkAction,
        )
        galleryFile.kind == GalleryKind.Sound -> NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Audio,
            files = listOf(attached),
            playback = media?.playback ?: MutableStateFlow(null),
            audio = media?.audio ?: MutableStateFlow(NoteeAudioState()),
            playsItself = media?.playsSoundItself?.invoke(galleryFile.storedName) ?: false,
            onOpen = { f -> media?.onOpenFile?.invoke(f) },
            onPlayOrPause = { f -> media?.onPlayOrPause?.invoke(f) },
            onSeek = { f, pos -> media?.onSeek?.invoke(f, pos) },
            onVolumeChange = { v -> media?.onVolumeChange?.invoke(v) },
            onToggleMute = { media?.onToggleMute?.invoke() },
            onToggleLoop = { media?.onToggleLoop?.invoke() },
            waveformOf = { f -> media?.waveformOf?.invoke(f) },
            onPauseIfPlaying = { f -> media?.onPauseIfPlaying?.invoke(f) },
            onEmailAttachment = emailAction,
            lanPeers = lanPeers,
            onSendToLanPeer = lanSendAction,
            onShareByLink = linkAction,
        )
        galleryFile.extension.equals("pdf", ignoreCase = true) -> NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Pdf,
            files = listOf(attached),
            onOpen = { f -> media?.onOpenFile?.invoke(f) },
            pdfInfoOf = { f -> media?.pdfInfoOf?.invoke(f) },
            pdfPageOf = { f, page, width -> media?.pdfPageOf?.invoke(f, page, width) },
            viewsPdfItself = media?.viewsPdfItself == true,
            viewsComicItself = media?.viewsComicItself == true,
            openComicSession = { _, onProg -> media?.openComicSession?.invoke(galleryFile, onProg) },
            comicReaderPreferences = media?.comicReaderPreferences,
            onEmailAttachment = emailAction,
            lanPeers = lanPeers,
            onSendToLanPeer = lanSendAction,
            onShareByLink = linkAction,
        )
        FileType.fromExtension(galleryFile.extension) == FileType.COMIC -> NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Comic,
            files = listOf(attached),
            onOpen = { f -> media?.onOpenFile?.invoke(f) },
            viewsComicItself = media?.viewsComicItself == true,
            openComicSession = { _, onProg -> media?.openComicSession?.invoke(galleryFile, onProg) },
            comicReaderPreferences = media?.comicReaderPreferences,
            comicProgressOf = { _ ->
                media?.comicStateRepository?.currentStateOf(galleryFile.storedName)?.let { s ->
                    ComicCardProgress(
                        currentPage = s.currentPage,
                        pageCount = s.pageCount,
                        isRead = s.isRead,
                        bookmarks = decodeComicBookmarks(s.bookmarksJson),
                        isComicPdf = s.isComicPdf,
                        titleOverride = s.titleOverride,
                        seriesOverride = s.seriesOverride,
                        issueNumberOverride = s.issueNumberOverride,
                        readingDirectionOverride = when (s.readingDirectionOverride) {
                            "RTL" -> ComicReadingDirection.RTL
                            "LTR" -> ComicReadingDirection.LTR
                            else -> null
                        },
                        doublePageOffsetOverride = s.doublePageOffsetOverride,
                    )
                }
            },
            onEmailAttachment = emailAction,
            lanPeers = lanPeers,
            onSendToLanPeer = lanSendAction,
            onShareByLink = linkAction,
        )
        else -> NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Gallery,
            files = listOf(attached),
            onEmailAttachment = emailAction,
            lanPeers = lanPeers,
            onSendToLanPeer = lanSendAction,
            onShareByLink = linkAction,
        )
    }
    NoteeLargeEntry(LIBRARY_LARGE_KEY, index, attached, kind, uiState)
}

// ---- THE SIGNS OF THE TAGS, drawn in lines as the app's icons are (Tabler's) ----

internal fun lines(name: String, draw: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw)
    }.build()

// A camera: its body and its lens
private val VideoIcon: ImageVector by lazy {
    lines("Video") {
        moveTo(5f, 6f)
        lineTo(13f, 6f)
        arcTo(2f, 2f, 0f, false, true, 15f, 8f)
        lineTo(15f, 16f)
        arcTo(2f, 2f, 0f, false, true, 13f, 18f)
        lineTo(5f, 18f)
        arcTo(2f, 2f, 0f, false, true, 3f, 16f)
        lineTo(3f, 8f)
        arcTo(2f, 2f, 0f, false, true, 5f, 6f)
        close()
        moveTo(15f, 10.5f)
        lineTo(21f, 7.5f)
        lineTo(21f, 16.5f)
        lineTo(15f, 13.5f)
    }
}

// The three letters
private val GifIcon: ImageVector by lazy {
    lines("Gif") {
        moveTo(8f, 8f)
        lineTo(6f, 8f)
        arcTo(2f, 2f, 0f, false, false, 4f, 10f)
        lineTo(4f, 14f)
        arcTo(2f, 2f, 0f, false, false, 6f, 16f)
        lineTo(8f, 16f)
        lineTo(8f, 12f)
        lineTo(7f, 12f)
        moveTo(12f, 8f)
        lineTo(12f, 16f)
        moveTo(16f, 16f)
        lineTo(16f, 8f)
        lineTo(20.5f, 8f)
        moveTo(19.5f, 12f)
        lineTo(16f, 12f)
    }
}

// Lines of words, struck through: none were written
private val NoLegendIcon: ImageVector by lazy {
    lines("NoLegend") {
        moveTo(9.5f, 6f)
        lineTo(20f, 6f)
        moveTo(4f, 12f)
        lineTo(8.5f, 12f)
        moveTo(15.5f, 12f)
        lineTo(20f, 12f)
        moveTo(4f, 18f)
        lineTo(14.5f, 18f)
        moveTo(3f, 3f)
        lineTo(21f, 21f)
    }
}

// Circle with diagonal slash: unused / unreferenced remnant
internal val UnusedIcon: ImageVector by lazy {
    lines("Unused") {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, false, 12f, 21f)
        arcTo(9f, 9f, 0f, true, false, 12f, 3f)
        moveTo(6f, 6f)
        lineTo(18f, 18f)
    }
}

// Warning triangle with exclamation mark: corrupted or missing file
internal val AlertTriangleIcon: ImageVector by lazy {
    lines("AlertTriangle") {
        moveTo(12f, 4f)
        lineTo(21f, 19f)
        lineTo(3f, 19f)
        close()
        moveTo(12f, 10f)
        lineTo(12f, 14f)
        moveTo(12f, 16.5f)
        lineTo(12f, 16.6f)
    }
}

// Overlapping stacked squares: duplicate copies on Google Drive
internal val DuplicatesIcon: ImageVector by lazy {
    lines("Duplicates") {
        moveTo(8f, 8f)
        lineTo(18f, 8f)
        arcTo(2f, 2f, 0f, false, true, 20f, 10f)
        lineTo(20f, 18f)
        arcTo(2f, 2f, 0f, false, true, 18f, 20f)
        lineTo(10f, 20f)
        arcTo(2f, 2f, 0f, false, true, 8f, 18f)
        close()
        moveTo(16f, 8f)
        lineTo(16f, 6f)
        arcTo(2f, 2f, 0f, false, false, 14f, 4f)
        lineTo(6f, 4f)
        arcTo(2f, 2f, 0f, false, false, 4f, 6f)
        lineTo(4f, 14f)
        arcTo(2f, 2f, 0f, false, false, 6f, 16f)
        lineTo(8f, 16f)
    }
}

// Cloud outline: online-only file on Google Drive
internal val CloudOnlyIcon: ImageVector by lazy {
    lines("CloudOnly") {
        moveTo(7f, 18f)
        lineTo(17.5f, 18f)
        arcTo(3.5f, 3.5f, 0f, false, false, 18f, 11.1f)
        arcTo(5f, 5f, 0f, false, false, 8.2f, 9.5f)
        arcTo(4f, 4f, 0f, false, false, 7f, 18f)
        close()
    }
}
