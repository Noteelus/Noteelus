package com.melanoxy.noteelus.feature.editor.items.noteFilesGallery

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_gallery_remove_filter
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.gallery_chip_without_note
import com.melanoxy.noteelus.core.resources.gallery_chip_without_similar
import com.melanoxy.noteelus.core.resources.gallery_filter_button
import com.melanoxy.noteelus.core.resources.gallery_filter_hide_a_note
import com.melanoxy.noteelus.core.resources.gallery_filter_hide_note
import com.melanoxy.noteelus.core.resources.gallery_filter_hide_similar
import com.melanoxy.noteelus.core.resources.gallery_filter_see_similar
import com.melanoxy.noteelus.core.resources.gallery_similar_to_chip
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import org.jetbrains.compose.resources.stringResource

// The filters one puts on the library's view from a file (docs/design/files-gallery.md): its close
// files alone, or all but them, or all but the files of a note. They add up, with the tags and the
// search. « Filtrer », under the hairline, and each file's own menu put them; the row of the tags
// shows them, first, each with its cross. Nothing of them is stored: they go with the dialog

sealed interface GalleryViewFilter {

    // Whether it hides that file. similar: for each file a filter starts from, the files close to it
    fun hides(file: GalleryFile, similar: Map<String, Map<String, Pair<Float, SemanticModality>>>): Boolean

    // Those a new filter takes the place of: the same one, or one that would leave nothing with it
    fun replaces(other: GalleryViewFilter): Boolean

    // One that starts from a file, by what is close to it
    sealed interface OfAFile : GalleryViewFilter {
        val file: GalleryFile
    }

    // The file and the closest ones to it. One at a time. It hides nothing by itself: what shows is
    // picked and put in order from what the others leave (NoteFilesGalleryState.shown)
    data class SimilarTo(override val file: GalleryFile) : OfAFile {
        override fun hides(file: GalleryFile, similar: Map<String, Map<String, Pair<Float, SemanticModality>>>): Boolean = false

        override fun replaces(other: GalleryViewFilter): Boolean =
            other is SimilarTo || (other is WithoutSimilar && other.file.storedName == file.storedName)
    }

    // All but the file and every one close to it
    data class WithoutSimilar(override val file: GalleryFile) : OfAFile {
        override fun hides(file: GalleryFile, similar: Map<String, Map<String, Pair<Float, SemanticModality>>>): Boolean =
            file.storedName == this.file.storedName || file.storedName in similar[this.file.storedName].orEmpty()

        override fun replaces(other: GalleryViewFilter): Boolean =
            other is OfAFile && other.file.storedName == file.storedName
    }

    // All but the files a note uses, those another note uses too with them (the owner's choice, 24 December)
    data class WithoutNote(val note: GalleryNote) : GalleryViewFilter {
        override fun hides(file: GalleryFile, similar: Map<String, Map<String, Pair<Float, SemanticModality>>>): Boolean =
            file.notes.any { it.id == note.id }

        override fun replaces(other: GalleryViewFilter): Boolean = other is WithoutNote && other.note.id == note.id
    }
}

// ---- WHERE ONE PUTS THEM: « FILTRER » AND A FILE'S MENU ----

// Whether the files' vectors are there to tell which look alike
@Composable
internal fun searchesFilesByMeaning(): Boolean = SemanticSearchBridge.settingsFlow.collectAsState().value.totalVectors > 0

private fun similarFrom(files: List<GalleryFile>, searchesByMeaning: Boolean): GalleryFile? =
    files.singleOrNull()?.takeIf { searchesByMeaning && it.isLocal && !it.isBroken }

// Whether viewFilterEntries has something to offer for these files
internal fun canFilterFrom(files: List<GalleryFile>, searchesByMeaning: Boolean): Boolean =
    similarFrom(files, searchesByMeaning) != null || files.any { it.notes.isNotEmpty() }

// What these files let one filter by: one file, what is close to it; one or several, their notes
@Composable
internal fun viewFilterEntries(state: NoteFilesGalleryState, files: List<GalleryFile>): List<NoteeMenuEntry> {
    val from = similarFrom(files, searchesFilesByMeaning())
    val notes = files.flatMap { it.notes }.distinctBy { it.id }
    val similarEntries = if (from == null) emptyList() else listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.gallery_filter_see_similar),
            icon = SimilarIcon,
            onClick = { state.addFilter(GalleryViewFilter.SimilarTo(from)) },
        ),
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.gallery_filter_hide_similar),
            icon = LeftOutIcon,
            onClick = { state.addFilter(GalleryViewFilter.WithoutSimilar(from)) },
        ),
    )
    val oneNote = notes.singleOrNull()
    val noteEntry = when {
        notes.isEmpty() -> null
        oneNote != null -> NoteeMenuEntry.Action(
            label = stringResource(Res.string.gallery_filter_hide_note, titleOf(oneNote)),
            icon = LeftOutIcon,
            onClick = { state.addFilter(GalleryViewFilter.WithoutNote(oneNote)) },
        )
        else -> NoteeMenuEntry.SubMenu(
            label = stringResource(Res.string.gallery_filter_hide_a_note),
            icon = LeftOutIcon,
            entries = notes.map { note ->
                NoteeMenuEntry.Action(label = titleOf(note), onClick = { state.addFilter(GalleryViewFilter.WithoutNote(note)) })
            },
        )
    }
    return similarEntries + listOfNotNull(noteEntry)
}

@Composable
internal fun titleOf(note: GalleryNote): String = note.title.ifBlank { stringResource(Res.string.file_name_untitled) }

// « Filtrer », beside « Agrandir », for the files chosen
@Composable
internal fun ViewFilterButton(state: NoteFilesGalleryState, files: List<GalleryFile>, modifier: Modifier) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { isOpen = true },
            modifier = Modifier.fillMaxHeight().pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            border = BorderStroke(1.dp, Notee.colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg),
                contentColor = Notee.colors.textDefault,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(imageVector = FunnelIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
            Text(text = stringResource(Res.string.gallery_filter_button), maxLines = 1)
        }
        if (isOpen) NoteeMenu(expanded = true, onDismissRequest = { isOpen = false }, entries = viewFilterEntries(state, files))
    }
}

// ---- WHERE ONE SEES THEM: FIRST IN THE ROW OF THE TAGS ----

// A filter of the view, as tall as the tags beside it. Its cross says it was put there by hand; a
// click anywhere on it takes it off, so that a finger need not find the cross. What it leaves out
// is in grey, what it keeps in the accent
@Composable
internal fun ViewFilterChip(state: NoteFilesGalleryState, filter: GalleryViewFilter, isNarrow: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val keeps = filter is GalleryViewFilter.SimilarTo
    val tone = if (keeps) colors.accent else colors.textDefault
    val background by animateColorAsState(
        tone.copy(alpha = (if (keeps) 0.14f else 0.08f) + (if (isPressed) 0.1f else if (isHovered) 0.06f else 0f)).compositeOver(colors.dialogBg),
        tween(durationMillis = 120),
    )
    val outline = when {
        isFocused -> colors.focus
        keeps -> tone.copy(alpha = 0.6f)
        else -> tone.copy(alpha = 0.3f)
    }
    val label = when (filter) {
        is GalleryViewFilter.SimilarTo -> stringResource(Res.string.gallery_similar_to_chip, titleOf(filter.file))
        is GalleryViewFilter.WithoutSimilar -> stringResource(Res.string.gallery_chip_without_similar, titleOf(filter.file))
        is GalleryViewFilter.WithoutNote -> stringResource(Res.string.gallery_chip_without_note, titleOf(filter.note))
    }
    val spoken = stringResource(Res.string.a11y_gallery_remove_filter, label)
    Row(
        modifier = Modifier.height(TAG_HEIGHT).clip(shape).background(background).border(if (isFocused) 1.5.dp else 1.dp, outline, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { state.removeFilter(filter) }
            .padding(start = 9.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = if (keeps) SimilarIcon else LeftOutIcon, contentDescription = null, tint = tone.copy(alpha = if (keeps) 1f else 0.75f), modifier = Modifier.size(15.dp))
        Text(
            modifier = Modifier.padding(start = 6.dp).widthIn(max = if (isNarrow) 180.dp else 240.dp),
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = words(13.sp, FontWeight.SemiBold, colors.textDefault),
        )
        Icon(
            imageVector = NoteeIconPack.X,
            contentDescription = null,
            tint = colors.icon.copy(alpha = if (isHovered) 1f else 0.65f),
            modifier = Modifier.padding(start = 7.dp).size(13.dp),
        )
    }
}

// ---- THEIR SIGNS, in lines as the tags' are ----

// A funnel
private val FunnelIcon: ImageVector by lazy {
    lines("Funnel") {
        moveTo(4f, 4f)
        lineTo(20f, 4f)
        lineTo(20f, 6.2f)
        arcTo(2f, 2f, 0f, false, true, 19.4f, 7.6f)
        lineTo(15f, 12f)
        lineTo(15f, 19f)
        lineTo(9f, 21f)
        lineTo(9f, 12.5f)
        lineTo(4.5f, 7.6f)
        arcTo(2f, 2f, 0f, false, true, 4f, 6.2f)
        close()
    }
}

// Two waves, one as the other
private val SimilarIcon: ImageVector by lazy {
    lines("Similar") {
        moveTo(4f, 9f)
        curveTo(6.7f, 6f, 9.3f, 6f, 12f, 9f)
        curveTo(14.7f, 12f, 17.3f, 12f, 20f, 9f)
        moveTo(4f, 16f)
        curveTo(6.7f, 13f, 9.3f, 13f, 12f, 16f)
        curveTo(14.7f, 19f, 17.3f, 19f, 20f, 16f)
    }
}

// A minus in its circle: left out
private val LeftOutIcon: ImageVector by lazy {
    lines("LeftOut") {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, false, 12f, 21f)
        arcTo(9f, 9f, 0f, true, false, 12f, 3f)
        close()
        moveTo(8.5f, 12f)
        lineTo(15.5f, 12f)
    }
}
