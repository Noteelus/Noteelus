package com.melanoxy.noteelus.feature.editor.items.noteFilesGallery

import com.melanoxy.noteelus.core.resources.lan_web_share_disk_menu
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.QrCode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.feature.shell.space.lanSendToPeerSubMenu
import com.melanoxy.noteelus.feature.shell.space.onLanSecondaryPress
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.resources.a11y_gallery_file_actions
import com.melanoxy.noteelus.core.resources.a11y_gallery_file_menu
import com.melanoxy.noteelus.core.resources.a11y_gallery_file_standalone
import com.melanoxy.noteelus.core.resources.gallery_library_delete_standalone
import com.melanoxy.noteelus.core.resources.gallery_library_file_actions_button
import com.melanoxy.noteelus.core.resources.gallery_library_import_files
import com.melanoxy.noteelus.core.resources.gallery_standalone_label
import com.melanoxy.noteelus.core.resources.lan_send_disk_file_menu
import com.melanoxy.noteelus.core.resources.lan_send_disk_file_no_peers
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.feature.comic.ComicBookIcon
import com.melanoxy.noteelus.feature.comic.ComicCardProgress
import com.melanoxy.noteelus.feature.comic.ComicLibraryItem
import com.melanoxy.noteelus.feature.comic.ComicLibraryScreen
import com.melanoxy.noteelus.feature.comic.ComicReaderOverlay
import com.melanoxy.noteelus.feature.comic.ComicReadingDirection
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.filekit.drop.filesDropTarget
import com.melanoxy.noteelus.feature.shell.drive.attachmentShareMenuEntries
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeView
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.noteeLongPress
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMinSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.common.platformIsDesktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_gallery_back
import com.melanoxy.noteelus.core.resources.a11y_gallery_clear_search
import com.melanoxy.noteelus.core.resources.a11y_gallery_close
import com.melanoxy.noteelus.core.resources.gallery_clear_filters
import com.melanoxy.noteelus.core.resources.gallery_clear_tags
import com.melanoxy.noteelus.core.resources.gallery_library_empty_text
import com.melanoxy.noteelus.core.resources.gallery_library_subtitle
import com.melanoxy.noteelus.core.resources.gallery_library_title
import com.melanoxy.noteelus.core.resources.gallery_mode_all_media
import com.melanoxy.noteelus.core.resources.gallery_mode_comic_library
import com.melanoxy.noteelus.core.resources.gallery_standalone_label
import com.melanoxy.noteelus.core.resources.gallery_no_match_filters
import com.melanoxy.noteelus.core.resources.gallery_no_match_tags
import com.melanoxy.noteelus.core.resources.a11y_gallery_file
import com.melanoxy.noteelus.core.resources.a11y_gallery_file_unused
import com.melanoxy.noteelus.core.resources.a11y_gallery_kind_file
import com.melanoxy.noteelus.core.resources.a11y_gallery_kind_gif
import com.melanoxy.noteelus.core.resources.a11y_gallery_kind_picture
import com.melanoxy.noteelus.core.resources.a11y_gallery_kind_sound
import com.melanoxy.noteelus.core.resources.a11y_gallery_kind_video
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_add_new_files
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_add_old_files
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_hint_legend
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_drop
import com.melanoxy.noteelus.core.resources.editor_fold_file
import com.melanoxy.noteelus.core.resources.editor_fold_image
import com.melanoxy.noteelus.core.resources.editor_fold_sound
import com.melanoxy.noteelus.core.resources.editor_fold_video
import com.melanoxy.noteelus.core.resources.gallery_badge_corrupted
import com.melanoxy.noteelus.core.resources.gallery_badge_drive_copies
import com.melanoxy.noteelus.core.resources.gallery_badge_gif
import com.melanoxy.noteelus.core.resources.gallery_badge_missing
import com.melanoxy.noteelus.core.resources.gallery_badge_trash_only
import com.melanoxy.noteelus.core.resources.gallery_badge_unused
import com.melanoxy.noteelus.core.resources.gallery_clear_search
import com.melanoxy.noteelus.core.resources.gallery_confirm
import com.melanoxy.noteelus.core.resources.gallery_confirm_none
import com.melanoxy.noteelus.core.resources.gallery_decimal_separator
import com.melanoxy.noteelus.core.resources.gallery_drive_copies
import com.melanoxy.noteelus.core.resources.gallery_drive_residual_plain
import com.melanoxy.noteelus.core.resources.gallery_library_subtitle_total
import com.melanoxy.noteelus.core.resources.gallery_library_summary_corrupted
import com.melanoxy.noteelus.core.resources.gallery_library_summary_duplicates
import com.melanoxy.noteelus.core.resources.gallery_library_summary_unused
import com.melanoxy.noteelus.core.resources.gallery_notes_zero
import com.melanoxy.noteelus.core.resources.gallery_refs_count
import com.melanoxy.noteelus.core.resources.gallery_trash_notes
import com.melanoxy.noteelus.core.resources.gallery_empty_text
import com.melanoxy.noteelus.core.resources.gallery_empty_text_sealed
import com.melanoxy.noteelus.core.resources.gallery_empty_title
import com.melanoxy.noteelus.core.resources.gallery_empty_title_sealed
import com.melanoxy.noteelus.core.resources.gallery_filter_all
import com.melanoxy.noteelus.core.resources.gallery_filter_others
import com.melanoxy.noteelus.core.resources.gallery_filter_pictures
import com.melanoxy.noteelus.core.resources.gallery_filter_sounds
import com.melanoxy.noteelus.core.resources.gallery_filter_videos
import com.melanoxy.noteelus.core.resources.gallery_no_match
import com.melanoxy.noteelus.core.resources.gallery_search
import com.melanoxy.noteelus.core.resources.semantic_badge_audio
import com.melanoxy.noteelus.core.resources.semantic_badge_text
import com.melanoxy.noteelus.core.resources.semantic_badge_visual
import com.melanoxy.noteelus.core.resources.gallery_size_bytes
import com.melanoxy.noteelus.core.resources.gallery_size_gb
import com.melanoxy.noteelus.core.resources.gallery_size_kb
import com.melanoxy.noteelus.core.resources.gallery_size_mb
import com.melanoxy.noteelus.core.resources.gallery_subtitle
import com.melanoxy.noteelus.core.resources.gallery_subtitle_sealed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.TextUnit
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.resources.gallery_notes

// The gallery of « Utiliser d'anciens fichiers » (docs/design/files-gallery.md): the second step of
// « Joindre des fichiers », in its place, larger. The files the notes of this device name already,
// the most recently added first. One or several are chosen and written into the note with no copy.
// Esc and Back go back to the first step, Annuler and a click beside close both. Nothing of it is
// composed until asked, and what it holds goes with it

// Its files show as a mosaic (the owner's choice of 14 November, docs/design/files-gallery/redesign):
// the pictures at their own proportions, in rows that fill the width. A file's words come over its
// bottom under the pointer, under the keys and once it is chosen; where no pointer is (a phone, a
// tablet) they show at rest

// The chips over the grid, each for the kinds it takes
enum class GalleryFilter {
    All, Pictures, Videos, Sounds, Others;

    fun takes(kind: GalleryKind): Boolean = when (this) {
        All -> true
        Pictures -> kind == GalleryKind.Picture || kind == GalleryKind.Gif
        Videos -> kind == GalleryKind.Video
        Sounds -> kind == GalleryKind.Sound
        Others -> kind == GalleryKind.Other
    }
}

// What the gallery holds while it is open: what it lists (null until read), the search, the filter,
// the files chosen in the order they were, and the one the keys are on. Made when the button is
// clicked; forgotten when the dialog goes, the lock's included
class NoteFilesGalleryState(
    private val load: suspend () -> GallerySide?,
    // The description field of « Joindre des fichiers », the same one: kept on Back
    val legend: MutableStateFlow<String>,
    initialFilter: GalleryFilter = GalleryFilter.All,
    // A plain video's first picture, as the pane reads it; never asked for a sealed one, whose
    // reading would write a copy in clear
    private val poster: suspend (path: String, width: Int) -> VideoPoster? = { _, _ -> null },
    internal val pdfPreview: (suspend (path: String, width: Int) -> PdfPageImage?)? = null,
) {
    var side by mutableStateOf<GallerySide?>(null)
        private set
    var isLoaded by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var filter by mutableStateOf(initialFilter)

    // The tags chosen in the library (NoteFilesLibrary.kt): none shows every file
    var tags by mutableStateOf<Set<GalleryTag>>(emptySet())
    var semanticMatches by mutableStateOf<Map<String, Pair<Float, SemanticModality>>>(emptyMap())

    // The filters put on the library's view from a file (NoteFilesViewFilters.kt), in the order they
    // were, and for each file one starts from the files close to it, by their stored names
    var viewFilters by mutableStateOf<List<GalleryViewFilter>>(emptyList())
        private set
    private var similar by mutableStateOf<Map<String, Map<String, Pair<Float, SemanticModality>>>>(emptyMap())
    val chosen = mutableStateListOf<String>()
    var current by mutableStateOf(0)

    // The keys' ring shows from the first key used in the files, until the next tap
    var areKeysUsed by mutableStateOf(false)

    // The proportions of the pictures (width over height), as they are read for the mosaic
    val ratios = mutableStateMapOf<String, Float>()

    // Reads what the gallery lists: false when nothing of it may show (its container locked)
    suspend fun open(): Boolean {
        val read = load()
        side = read
        isLoaded = true
        if (read != null && read.files.none { filter.takes(it.kind) }) filter = GalleryFilter.All
        return read != null
    }

    // Reloads after cleanup actions while preserving valid selection and active tags
    suspend fun reload(): Boolean {
        val read = load()
        side = read
        isLoaded = true
        if (read == null) return false
        val remaining = read.files.mapTo(HashSet()) { it.storedName }
        chosen.retainAll { it in remaining }
        ratios.keys.retainAll { it in remaining }
        if (read.files.none { filter.takes(it.kind) }) filter = GalleryFilter.All
        tags = tags.filterTo(LinkedHashSet()) { tag -> read.files.any(tag::holdsFor) }
        // A filter whose file or whose note is gone goes with it
        viewFilters = viewFilters.filter { filter ->
            when (filter) {
                is GalleryViewFilter.OfAFile -> filter.file.storedName in remaining
                is GalleryViewFilter.WithoutNote -> read.files.any { filter.hides(it, emptyMap()) }
            }
        }
        similar = similar.filterKeys { it in remaining }
        letGoOfTheHidden()
        return true
    }

    val files: List<GalleryFile> get() = side?.files.orEmpty()

    // The chips: All, then each kind there with its count; none when one kind alone is there
    fun filters(): List<Pair<GalleryFilter, Int>> {
        val counts = GalleryFilter.entries.drop(1).map { filter -> filter to files.count { filter.takes(it.kind) } }.filter { it.second > 0 }
        return if (counts.size < 2) emptyList() else listOf(GalleryFilter.All to files.size) + counts
    }

    // The tags of the library's row: each tag the app gives that a file here has, with how many
    fun tagsThere(): List<Pair<GalleryTag, Int>> =
        GalleryTag.entries.map { tag -> tag to files.count(tag::holdsFor) }.filter { it.second > 0 }

    private fun matchesLexically(file: GalleryFile, typed: String): Boolean =
        typed.isEmpty() ||
            file.name?.contains(typed, ignoreCase = true) == true ||
            file.description?.contains(typed, ignoreCase = true) == true ||
            file.extension.equals(typed, ignoreCase = true) ||
            file.legends.any { it.contains(typed, ignoreCase = true) }

    fun semanticOnlyModalityOf(file: GalleryFile): SemanticModality? {
        val anchor = similarTo
        if (anchor != null) return if (file.storedName == anchor.storedName) null else similar[anchor.storedName]?.get(file.storedName)?.second
        val typed = query.trim()
        if (typed.length < 2 || matchesLexically(file, typed)) return null
        return semanticMatches[file.storedName]?.second
    }

    // The file whose close files alone show, when that filter is on
    private val similarTo: GalleryFile? get() = viewFilters.firstNotNullOfOrNull { (it as? GalleryViewFilter.SimilarTo)?.file }

    // What shows: the filter's kinds, with every tag chosen, that no filter of the view hides, whose
    // name, legend, description or extension holds the search (followed by semantic-only multimodal
    // matches when enabled). Under « Similaires à », that file then the closest ones to it, among those
    fun shown(): List<GalleryFile> {
        val eligible = files.filter { file ->
            filter.takes(file.kind) && tags.all { tag -> tag.holdsFor(file) } && viewFilters.none { it.hides(file, similar) }
        }
        val typed = query.trim()
        val meant = if (typed.length < 2) emptyMap() else semanticMatches
        val anchor = similarTo
        if (anchor != null) {
            val close = similar[anchor.storedName].orEmpty()
            val found = eligible.filter { matchesLexically(it, typed) || it.storedName in meant }
            return found.filter { it.storedName == anchor.storedName } + found
                .filter { it.storedName != anchor.storedName && it.storedName in close }
                .sortedByDescending { close[it.storedName]?.first ?: 0f }
                .take(SIMILAR_SHOWN)
        }
        if (typed.isEmpty()) return eligible
        val lexical = eligible.filter { matchesLexically(it, typed) }
        if (meant.isEmpty()) return lexical
        val lexicalSet = lexical.mapTo(HashSet()) { it.storedName }
        val semanticExtra = eligible
            .filter { it.storedName !in lexicalSet && it.storedName in meant }
            .sortedByDescending { meant[it.storedName]?.first ?: 0f }
        return lexical + semanticExtra
    }

    // Puts a filter on the view, in place of the ones it goes against. The close files are looked for
    // among all of them: the words searched go, the tags stay
    fun addFilter(added: GalleryViewFilter) {
        viewFilters = viewFilters.filterNot(added::replaces) + added
        if (added is GalleryViewFilter.SimilarTo) query = ""
        current = 0
        letGoOfTheHidden()
    }

    fun removeFilter(removed: GalleryViewFilter) {
        viewFilters = viewFilters - removed
        current = 0
    }

    fun clearFilters() {
        viewFilters = emptyList()
        current = 0
    }

    // The files close to one a filter starts from, once they are found
    fun foundSimilar(storedName: String, close: Map<String, Pair<Float, SemanticModality>>) {
        similar = similar + (storedName to close)
        letGoOfTheHidden()
    }

    // A file a filter hides is no longer chosen: it would go into a note, or away, unseen
    private fun letGoOfTheHidden() {
        if (chosen.isEmpty() || viewFilters.isEmpty()) return
        val hidden = files.filter { file -> viewFilters.any { it.hides(file, similar) } }.mapTo(HashSet()) { it.storedName }
        chosen.removeAll { it in hidden }
    }

    fun toggle(file: GalleryFile) {
        if (!chosen.remove(file.storedName)) chosen += file.storedName
    }

    fun choose(file: GalleryFile) {
        if (file.storedName !in chosen) chosen += file.storedName
    }

    // The files chosen, in the order they were
    fun chosenFiles(): List<GalleryFile> {
        val byName = files.associateBy { it.storedName }
        return chosen.mapNotNull { byName[it] }
    }

    // ---- THE POSTERS OF THE VIDEOS ----

    // The last ones read, at a width rounded up, and two read at a time at most: a player opens for
    // each. Only touched on the main thread
    private val posters = LinkedHashMap<String, VideoPoster?>()
    private val posterTurns = Semaphore(2)
    private val pdfPreviews = LinkedHashMap<String, PdfPageImage?>()
    private val pdfTurns = Semaphore(2)

    suspend fun posterOf(file: GalleryFile, widthPx: Int): VideoPoster? {
        val width = ((widthPx + POSTER_STEP - 1) / POSTER_STEP * POSTER_STEP).coerceIn(POSTER_STEP, POSTER_STEP * 3)
        val key = "${file.path}@$width"
        if (key in posters) return posters.remove(key).also { posters[key] = it }
        val read = posterTurns.withPermit {
            try {
                poster(file.path, width)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        posters[key] = read
        if (posters.size > POSTERS_KEPT) posters.remove(posters.keys.first())
        return read
    }

    suspend fun pdfPreviewOf(file: GalleryFile, widthPx: Int): PdfPageImage? {
        val loader = pdfPreview ?: return null
        val width = ((widthPx + POSTER_STEP - 1) / POSTER_STEP * POSTER_STEP).coerceIn(POSTER_STEP, POSTER_STEP * 3)
        val key = "${file.path}@$width"
        if (key in pdfPreviews) return pdfPreviews.remove(key).also { pdfPreviews[key] = it }
        val read = pdfTurns.withPermit {
            try {
                loader(file.path, width)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        pdfPreviews[key] = read
        if (pdfPreviews.size > POSTERS_KEPT) pdfPreviews.remove(pdfPreviews.keys.first())
        return read
    }

    // The dialog went: nothing of what it listed stays
    fun forget() {
        side = null
        chosen.clear()
        posters.clear()
        pdfPreviews.clear()
        ratios.clear()
        query = ""
        tags = emptySet()
        semanticMatches = emptyMap()
        viewFilters = emptyList()
        similar = emptyMap()
    }
}

// The most files « Similaires à » shows beside its own: further on they look less and less like it
internal const val SIMILAR_SHOWN = 24

private const val POSTER_STEP = 320
private const val POSTERS_KEPT = 48

// Two taps on one file within this time add it at once
private val DOUBLE_TAP = 450.milliseconds

@Composable
fun NoteFilesGalleryDialog(
    state: NoteFilesGalleryState,
    // Esc, Back and the arrow: « Joindre des fichiers » again
    onBack: () -> Unit,
    // Annuler and a click beside: both steps close
    onClose: () -> Unit,
    onAdd: (List<GalleryFile>) -> Unit,
    // The empty gallery's invitation: the system's picker, as « Ajouter de nouveaux fichiers »
    onNewFiles: () -> Unit,
    // Files dragged from the Finder or the Explorer and dropped on the window, as on the first step
    onFilesDropped: ((List<PlatformFile>) -> Unit)? = null,
    // A pointer brings a file's words when it comes over it; where there is none they show at rest
    hasAPointer: Boolean = remember { platformIsDesktop() },
    // A computer's keys work at once; a phone's keyboard stays down until the search is touched
    takesKeysAtOnce: Boolean = remember { platformIsDesktop() },
    // « Fichiers »: opened as a library and not as the picker's second step (NoteFilesLibrary.kt).
    // onBack then closes it, as onClose does
    library: GalleryLibrary? = null,
    // Video/audio playback and system file opening hooks for large view & direct open
    media: GalleryMediaActions? = null,
) {
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(state) { if (!state.open()) close() }
    LaunchedEffect(state.query, state.side) {
        val trimmed = state.query.trim()
        if (trimmed.length < 2 || state.files.isEmpty()) {
            state.semanticMatches = emptyMap()
        } else {
            delay(140L)
            state.semanticMatches = SemanticSearchBridge.searchGalleryFiles(trimmed, state.files)
        }
    }
    // Every file close enough, not the first ones alone: a filter that leaves them out leaves all out
    val filtersFrom = state.viewFilters.mapNotNull { (it as? GalleryViewFilter.OfAFile)?.file?.storedName }
    LaunchedEffect(filtersFrom, state.side) {
        val files = state.files
        if (files.size > 1) filtersFrom.forEach { state.foundSimilar(it, SemanticSearchBridge.findSimilarFiles(it, files, limit = files.size)) }
    }
    DisposableEffect(state) {
        onDispose {
            media?.onStop()
            state.forget()
        }
    }

    // On Android the keyboard covers the dialog's bottom: the gallery keeps to the room left between
    // the bars and the keyboard, as the app's dialog box does
    val density = LocalDensity.current
    var roomLeft by remember { mutableStateOf(Dp.Infinity) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().onSizeChanged { roomLeft = with(density) { it.height.toDp() } })

    val configuration = LocalAppConfiguration.current
    val isNarrow = configuration.screenWidthInDp < NARROW
    val width = if (isNarrow) configuration.screenWidthInDp - 16.dp else min(configuration.screenWidthInDp * 0.92f, if (library != null) 980.dp else 900.dp)
    val height = if (isNarrow) min(configuration.screenHeightInDp, roomLeft) - 16.dp
        else min(min(configuration.screenHeightInDp * 0.9f, roomLeft - 24.dp), if (library != null) 820.dp else 780.dp)
    // The library's large view of a picture, the pane's own Stage: nothing of it composed while closed
    val large = remember(state) { NoteeLargeViewer() }

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        var areFilesOver by remember { mutableStateOf(false) }
        var card by remember { mutableStateOf(Rect.Zero) }
        val outline by animateColorAsState(if (areFilesOver) Notee.colors.accent else Color.Transparent, tween(durationMillis = 150))
        Box(
            modifier = Modifier.fillMaxSize()
                .then(
                    if (onFilesDropped == null) Modifier else Modifier.filesDropTarget(
                        canDrop = { true },
                        onMove = { areFilesOver = true },
                        onExit = { areFilesOver = false },
                        onDrop = { files, _ ->
                            areFilesOver = false
                            onFilesDropped(files)
                        },
                    )
                )
                // A click beside the card closes both steps, as beside the first. A press on the card
                // is left whole to what is in it: the library's held press on a picture reads it
                // unconsumed, as the pane's does
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (card.contains(down.position)) return@awaitEachGesture
                        val up = waitForUpOrCancellation()
                        if (up != null && !card.contains(up.position)) {
                            up.consume()
                            close()
                        }
                    }
                },
            // On a phone it hangs from the top, so that the keyboard never covers its bottom
            contentAlignment = if (isNarrow) Alignment.TopCenter else Alignment.Center,
        ) {
            Card(
                modifier = Modifier
                    .padding(top = if (isNarrow) 8.dp else 0.dp)
                    .onGloballyPositioned { card = it.boundsInParent() }
                    .width(width)
                    .height(height.coerceAtLeast(MIN_HEIGHT)),
                shape = RoundedCornerShape(CornerShapeInSize),
                elevation = CardDefaults.cardElevation(defaultElevation = BigElevation),
                colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
                border = if (onFilesDropped == null) null else BorderStroke(2.dp, outline),
            ) {
                GalleryContent(state, isNarrow, hasAPointer, takesKeysAtOnce, onBack, onClose, onAdd, onNewFiles, areFilesOver, library, media, large)
            }
        }
        if (large.isOpen) NoteeLargeView(large, isTouch = !hasAPointer)
        if (library != null && library.cleanupPrompt != null) {
            LibraryCleanupConfirmOverlay(state = state, library = library)
        }
    }
}

private val NARROW = 600.dp

// How much of a row cut by the bottom's hairline fades into the card, at most
private val FADE = 24.dp
private val MIN_HEIGHT = 260.dp

// The card: its header, the search and the kinds, the files from one edge to the other, and under a
// hairline that runs the card's whole width the description and the two buttons. Every block keeps
// the same margin (side), so that the title, the search, the first file and the description start
// on one line
@Composable
private fun GalleryContent(
    state: NoteFilesGalleryState,
    isNarrow: Boolean,
    hasAPointer: Boolean,
    takesKeysAtOnce: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onAdd: (List<GalleryFile>) -> Unit,
    onNewFiles: () -> Unit,
    areFilesOver: Boolean,
    library: GalleryLibrary?,
    media: GalleryMediaActions?,
    large: NoteeLargeViewer,
) {
    val gridFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    var isSearching by remember { mutableStateOf(false) }
    if (takesKeysAtOnce) LaunchedEffect(state.isLoaded) { if (state.isLoaded) runCatching { gridFocus.requestFocus() } }

    val shown by remember(state) { derivedStateOf { state.shown() } }
    val lanPeers by (library?.lanPeers ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val headerScope = rememberCoroutineScope()

    // Dedicated "Bibliothèque BD" sub-mode inside Médias (library mode)
    var isComicLibraryMode by remember { mutableStateOf(false) }
    var activeComicPlaylist by remember { mutableStateOf<Pair<List<ComicLibraryItem>, Int>?>(null) }
    var comicFullScreen by remember { mutableStateOf(false) }
    val comicStates by (media?.comicStateRepository?.states ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()
    val standaloneOriginLabel = stringResource(Res.string.gallery_standalone_label)
    val comicPosterPaths = remember { androidx.compose.runtime.mutableStateMapOf<String, String?>() }
    val galleryFileByStoredName = remember(state.files) { state.files.associateBy { it.storedName } }

    val comicLibraryItems = remember(state.files, comicStates, standaloneOriginLabel, comicPosterPaths.size) {
        state.files.mapNotNull { file ->
            val fmt = ComicFormat.fromExtension(file.extension) ?: return@mapNotNull null
            val saved = comicStates[file.storedName]
            if (fmt == ComicFormat.PDF && saved?.isComicPdf != true) return@mapNotNull null
            val origin = file.notes.firstOrNull()?.title?.takeIf { it.isNotBlank() } ?: standaloneOriginLabel
            ComicLibraryItem(
                storedName = file.storedName,
                path = file.path,
                fileName = file.name ?: file.storedName,
                displayCaption = file.caption,
                format = fmt,
                sizeBytes = file.size,
                isOnlineOnly = file.isOnlineOnly,
                isSealed = file.isSealed,
                sealedContainerUuid = null,
                originLabel = origin,
                noteTitleForGrouping = file.notes.firstOrNull()?.title?.takeIf { it.isNotBlank() },
                coverPosterPath = comicPosterPaths[file.storedName],
                progress = if (saved != null) {
                    ComicCardProgress(
                        currentPage = saved.currentPage,
                        pageCount = saved.pageCount,
                        isRead = saved.isRead,
                        bookmarks = decodeComicBookmarks(saved.bookmarksJson),
                        isComicPdf = saved.isComicPdf,
                        titleOverride = saved.titleOverride,
                        seriesOverride = saved.seriesOverride,
                        issueNumberOverride = saved.issueNumberOverride,
                        readingDirectionOverride = when (saved.readingDirectionOverride) {
                            "RTL" -> ComicReadingDirection.RTL
                            "LTR" -> ComicReadingDirection.LTR
                            else -> null
                        },
                        doublePageOffsetOverride = saved.doublePageOffsetOverride,
                    )
                } else ComicCardProgress(),
                lastReadAt = saved?.lastReadAt ?: 0L,
            )
        }
    }

    LaunchedEffect(isComicLibraryMode, state.files, media) {
        if (!isComicLibraryMode || media?.comicCoverPosterPathOf == null) return@LaunchedEffect
        for (file in state.files) {
            if (file.storedName !in comicPosterPaths && (FileType.fromExtension(file.extension) == FileType.COMIC || file.extension.equals("pdf", ignoreCase = true))) {
                comicPosterPaths[file.storedName] = runCatching { media.comicCoverPosterPathOf.invoke(file) }.getOrNull()
            }
        }
    }
    // The large view walks pictures, gifs, videos and sounds shown, in the mosaic's order
    val largeFiles = remember(shown, media) { shown.filter { opensLarge(it, media) } }
    LaunchedEffect(largeFiles, media, lanPeers, library) {
        large.update(
            libraryLargeEntries(
                files = largeFiles,
                media = media,
                lanPeers = lanPeers,
                onEmailFile = library?.onEmailFiles?.let { email -> { file -> email(listOf(file)) } },
                onSendFileToLanPeer = library?.onSendFilesToLanPeer?.let { send -> { file, peer -> send(listOf(file), peer) } },
                onShareFileByLink = library?.linkShare?.let { share -> { file -> library.sharingByLink = { share.contentOf(listOf(file)) } } },
            )
        )
    }
    val openFile: (GalleryFile, Boolean) -> Unit = { file, autoPlayAudio ->
        if (opensLarge(file, media)) {
            val at = largeFiles.indexOf(file)
            if (at >= 0) {
                large.open(LIBRARY_LARGE_KEY, at)
                if (autoPlayAudio && file.kind == GalleryKind.Sound && media != null) {
                    val attached = galleryAttachedFileOf(file)
                    if (media.playback.value?.let { it.matches(attached) && it.isPlaying } != true) {
                        media.onPlayOrPause(attached)
                    }
                }
            }
        } else if (file.kind == GalleryKind.Other && media != null) {
            media.onOpenFile(galleryAttachedFileOf(file))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Short of room while searching on a phone, the keyboard up: the grid keeps the room
        val isTight = isSearching && maxHeight < 480.dp
        val side = if (isNarrow) 16.dp else 24.dp
        val showsCounts = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            val filters = remember(state.side) { state.filters() }
            val search: @Composable (Modifier) -> Unit = { modifier ->
                GallerySearch(state, searchFocus, modifier, onSearching = { isSearching = it }, toTheGrid = { runCatching { gridFocus.requestFocus() } })
            }
            // The library: its name and the cross that closes it, on a computer the search beside
            // them; under them the row of the tags
            GalleryHeader(
                state = state,
                onBack = onBack,
                showsSubtitle = !isTight && !isComicLibraryMode,
                side = side,
                isNarrow = isNarrow,
                isLibrary = library != null,
                subModeSwitcher = if (library != null) {
                    {
                        ComicLibraryModeSwitcher(
                            isComicMode = isComicLibraryMode,
                            comicCount = comicLibraryItems.size,
                            onSelectComicMode = { isComicLibraryMode = it },
                        )
                    }
                } else null,
            ) {
                if (library != null && !isNarrow && state.files.isNotEmpty()) search(Modifier.padding(end = 10.dp).width(300.dp))
                val onImport = library?.onImportFiles
                val onSendDisk = library?.onSendDiskFileToLanPeer
                val linkShare = library?.linkShare
                if (library != null && (onImport != null || onSendDisk != null || linkShare != null)) {
                    var actionsMenuOpen by remember { mutableStateOf(false) }
                    val actionsInteraction = remember { MutableInteractionSource() }
                    val actionsHovered by actionsInteraction.collectIsHoveredAsState()
                    val actionsDesc = stringResource(Res.string.a11y_gallery_file_actions)
                    Box(modifier = Modifier.padding(end = if (isNarrow) 2.dp else 6.dp)) {
                        if (isNarrow) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(CornerShapeInSize))
                                    .background(if (actionsHovered) Notee.colors.menuLit else Color.Transparent)
                                    .hoverable(actionsInteraction)
                                    .semantics(mergeDescendants = true) { contentDescription = actionsDesc }
                                    .clickable(interactionSource = actionsInteraction, indication = null, role = Role.Button) {
                                        actionsMenuOpen = true
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Plus,
                                    contentDescription = null,
                                    tint = Notee.colors.icon,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            val buttonShape = RoundedCornerShape(CornerShapeInSize)
                            Row(
                                modifier = Modifier
                                    .height(CONTROL)
                                    .clip(buttonShape)
                                    .background(if (actionsHovered) Notee.colors.menuLit else Notee.colors.insetBg)
                                    .border(1.dp, Notee.colors.dividerSoft, buttonShape)
                                    .hoverable(actionsInteraction)
                                    .semantics(mergeDescendants = true) { contentDescription = actionsDesc }
                                    .clickable(interactionSource = actionsInteraction, indication = null, role = Role.Button) {
                                        actionsMenuOpen = true
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Plus,
                                    contentDescription = null,
                                    tint = Notee.colors.icon,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(Res.string.gallery_library_file_actions_button),
                                    maxLines = 1,
                                    style = words(13.sp, FontWeight.Medium, Notee.colors.textDefault),
                                )
                            }
                        }
                        if (actionsMenuOpen) {
                            val importEntry = onImport?.let { importFiles ->
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.gallery_library_import_files),
                                    icon = ActionbarIconPack.FileDownload,
                                    onClick = {
                                        headerScope.launch {
                                            if (importFiles() > 0) state.reload()
                                        }
                                    },
                                )
                            }
                            val sendDiskEntry = onSendDisk?.let { sendDisk ->
                                if (lanPeers.isNotEmpty()) {
                                    lanSendToPeerSubMenu(
                                        lanPeers = lanPeers,
                                        labelRes = Res.string.lan_send_disk_file_menu,
                                        onSelectPeer = { peer -> sendDisk(peer) },
                                    )
                                } else {
                                    NoteeMenuEntry.Action(
                                        label = stringResource(Res.string.lan_send_disk_file_no_peers),
                                        icon = ActionbarIconPack.LanWifi,
                                        isEnabled = false,
                                        onClick = {},
                                    )
                                }
                            }
                            val linkDiskEntry = linkShare?.let { share ->
                                NoteeMenuEntry.Action(
                                    label = stringResource(Res.string.lan_web_share_disk_menu),
                                    icon = ActionbarIconPack.QrCode,
                                    onClick = {
                                        headerScope.launch {
                                            share.pickFromDisk()?.let { picked -> library.sharingByLink = { picked } }
                                        }
                                    },
                                )
                            }
                            val shareDiskEntries = listOfNotNull(linkDiskEntry, sendDiskEntry)
                            val menuEntries = buildList<NoteeMenuEntry> {
                                if (importEntry != null) add(importEntry)
                                if (importEntry != null && shareDiskEntries.isNotEmpty()) add(NoteeMenuEntry.Divider)
                                addAll(shareDiskEntries)
                            }
                            NoteeMenu(
                                expanded = true,
                                onDismissRequest = { actionsMenuOpen = false },
                                entries = menuEntries,
                            )
                        }
                    }
                }
            }
            if (library != null && !isComicLibraryMode) {
                if (state.files.isNotEmpty()) {
                    if (isNarrow) search(Modifier.fillMaxWidth().padding(start = side, end = side, top = 10.dp))
                    val tags = remember(state.side) { state.tagsThere() }
                    if (tags.isNotEmpty() && !isTight) GalleryTags(state, tags, Modifier.padding(top = if (isNarrow) 8.dp else 14.dp), side, isNarrow)
                }
            } else if (library != null && isComicLibraryMode) {
                if (isNarrow && state.files.isNotEmpty()) search(Modifier.fillMaxWidth().padding(start = side, end = side, top = 10.dp))
            } else if (state.files.isNotEmpty()) {
                if (isNarrow) {
                    search(Modifier.fillMaxWidth().padding(start = side, end = side, top = 10.dp))
                    if (filters.isNotEmpty() && !isTight) GalleryFilters(state, filters, Modifier.fillMaxWidth().padding(start = side, end = side, top = 8.dp), showsCounts = false, fills = true)
                } else Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 12.dp)) { search(Modifier.widthIn(max = 320.dp).fillMaxWidth()) }
                    if (filters.isNotEmpty()) GalleryFilters(state, filters, Modifier, showsCounts = showsCounts, fills = false)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = if (isNarrow) 10.dp else 14.dp)) {
                when {
                    !state.isLoaded -> Unit
                    library != null && isComicLibraryMode -> ComicLibraryScreen(
                        items = comicLibraryItems,
                        searchQuery = state.query,
                        sidePadding = side,
                        loadCover = { item, widthPx ->
                            val opener = media?.comicOpener ?: return@ComicLibraryScreen null
                            if (item.path.isNotEmpty()) opener.renderCover(item.path, widthPx, item.fileName) else null
                        },
                        onOpenComic = { clicked, playlist ->
                            val idx = playlist.indexOfFirst { it.storedName == clicked.storedName }.coerceAtLeast(0)
                            comicFullScreen = false
                            activeComicPlaylist = playlist to idx
                        },
                        onEditMetadata = { item, titleOvr, seriesOvr, issueOvr, manga ->
                            headerScope.launch {
                                media?.comicStateRepository?.updateMetadataOverrides(
                                    storedName = item.storedName,
                                    titleOverride = titleOvr,
                                    seriesOverride = seriesOvr,
                                    issueNumberOverride = issueOvr,
                                    readingDirectionOverride = if (manga) "RTL" else "LTR",
                                    sealedContainerUuid = item.sealedContainerUuid,
                                )
                            }
                        },
                        onToggleRead = { item, read ->
                            headerScope.launch {
                                media?.comicStateRepository?.markRead(
                                    storedName = item.storedName,
                                    isRead = read,
                                    pageCount = item.progress.pageCount,
                                    sealedContainerUuid = item.sealedContainerUuid,
                                )
                            }
                        },
                        onRemovePdfFromLibrary = { item ->
                            headerScope.launch {
                                media?.comicStateRepository?.setPdfInComicLibrary(
                                    storedName = item.storedName,
                                    included = false,
                                    sealedContainerUuid = item.sealedContainerUuid,
                                )
                            }
                        },
                        onImportComics = library.onImportFiles?.let { importFiles ->
                            {
                                headerScope.launch {
                                    if (importFiles() > 0) state.reload()
                                }
                            }
                        },
                    )
                    // The empty library offers the picker only when a note is open to take the files
                    state.files.isEmpty() -> GalleryEmpty(state.side, onNewFiles.takeIf { library == null || library.openNote != null }, isLibrary = library != null)
                    shown.isEmpty() -> GalleryNoMatch(state)
                    else -> MosaicFiles(state, shown, isNarrow, hasAPointer, side, gridFocus, searchFocus, onAdd, library, media, openFile, lanPeers)
                }
                if (areFilesOver) GalleryDropOver(side)
            }
            if (library == null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Notee.colors.dividerSoft))
                GalleryBottom(state, isNarrow, side, showsLegend = !isTight, hasFiles = !state.isLoaded || state.files.isNotEmpty(), onAdd, onClose)
            } else if (!isComicLibraryMode && state.files.isNotEmpty() && !isTight) {
                // The empty library has no bottom: the cross of its header closes it
                Box(Modifier.fillMaxWidth().height(1.dp).background(Notee.colors.dividerSoft))
                LibraryBottom(
                    state = state,
                    library = library,
                    isNarrow = isNarrow,
                    hasAPointer = hasAPointer,
                    side = side,
                    onAdd = onAdd,
                    media = media,
                    onOpenFile = { file -> openFile(file, file.kind == GalleryKind.Sound) },
                )
            }
        }
        // Full-window YACReader overlay launched from Bibliothèque BD with automatic Next/Prev issue playlist
        val activePlaylist = activeComicPlaylist
        if (activePlaylist != null) {
            val (playlist, idx) = activePlaylist
            val currentItem = playlist.getOrNull(idx)
            if (currentItem != null) {
                val galleryFile = galleryFileByStoredName[currentItem.storedName]
                val prevItem = playlist.getOrNull(idx - 1)
                val nextItem = playlist.getOrNull(idx + 1)
                NoteeFullWindow(
                    onClose = {
                        if (comicFullScreen) comicFullScreen = false else activeComicPlaylist = null
                    },
                    isFullScreen = comicFullScreen,
                    keepScreenOn = comicFullScreen,
                ) {
                    ComicReaderOverlay(
                        title = currentItem.effectiveTitle,
                        format = currentItem.format,
                        openSession = { onProg ->
                            when {
                                galleryFile != null && media?.openComicSession != null -> media.openComicSession.invoke(galleryFile, onProg)
                                currentItem.path.isNotEmpty() && media?.comicOpener != null -> media.comicOpener.open(currentItem.path, currentItem.fileName)
                                else -> null
                            }
                        },
                        sessionKey = "${currentItem.storedName}:${currentItem.path}",
                        preferences = media?.comicReaderPreferences,
                        isTouch = !hasAPointer,
                        isFullScreen = comicFullScreen,
                        onToggleFullScreen = { comicFullScreen = !comicFullScreen },
                        onClose = {
                            if (comicFullScreen) comicFullScreen = false else activeComicPlaylist = null
                        },
                        initialPage = currentItem.progress.currentPage,
                        initialBookmarks = currentItem.progress.bookmarks,
                        initialDirectionOverride = currentItem.progress.readingDirectionOverride,
                        initialOffsetOverride = currentItem.progress.doublePageOffsetOverride,
                        onProgressChanged = { page, count, isRead, bookmarks, dirOverride, offsetOverride ->
                            headerScope.launch {
                                media?.comicStateRepository?.updateProgress(
                                    storedName = currentItem.storedName,
                                    currentPage = page,
                                    pageCount = count,
                                    isRead = isRead,
                                    bookmarks = bookmarks,
                                    directionOverride = dirOverride?.name,
                                    offsetOverride = offsetOverride,
                                    sealedContainerUuid = currentItem.sealedContainerUuid,
                                )
                            }
                        },
                        onOpenExternal = galleryFile?.let { gf -> { media?.onOpenFile?.invoke(galleryAttachedFileOf(gf)) } },
                        previousIssueTitle = prevItem?.effectiveTitle,
                        nextIssueTitle = nextItem?.effectiveTitle,
                        onOpenPreviousIssue = prevItem?.let { { activeComicPlaylist = playlist to (idx - 1) } },
                        onOpenNextIssue = nextItem?.let { { activeComicPlaylist = playlist to (idx + 1) } },
                    )
                }
            }
        }
    }
}

// ---- THE HEADER ----

@Composable
private fun GalleryHeader(
    state: NoteFilesGalleryState,
    onBack: () -> Unit,
    showsSubtitle: Boolean,
    side: Dp,
    isNarrow: Boolean,
    isLibrary: Boolean = false,
    subModeSwitcher: (@Composable () -> Unit)? = null,
    // The library's: what stands before its cross
    trailing: @Composable () -> Unit = {},
) {
    // The arrow's own box hangs into the margin, so that its drawing starts where the search does;
    // so does the library's cross, at the other end
    Row(
        Modifier.fillMaxWidth().padding(start = if (isLibrary) side else side - 11.dp, end = if (isLibrary) side - 9.dp else side, top = if (isNarrow) 10.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val isHovered by interaction.collectIsHoveredAsState()
        if (!isLibrary) Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(CornerShapeInSize))
                .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onBack)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.ArrowLeft,
                contentDescription = stringResource(Res.string.a11y_gallery_back),
                tint = Notee.colors.icon,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f).padding(start = if (isLibrary) 0.dp else 5.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(if (isLibrary) Res.string.gallery_library_title else Res.string.dialog_box_confirm_add_old_files),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = words(if (isNarrow) 18.sp else 20.sp, FontWeight.Bold, Notee.colors.textDefault, if (isNarrow) 22.sp else 24.sp),
                )
                if (subModeSwitcher != null) {
                    subModeSwitcher()
                }
            }
            val side = state.side
            if (showsSubtitle && side != null && (side is GallerySide.Sealed || side.files.isNotEmpty())) Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                if (side is GallerySide.Sealed) Icon(
                    imageVector = ActionbarIconPack.Lock,
                    contentDescription = null,
                    tint = containerSwatchOf(side.container.color),
                    modifier = Modifier.padding(end = 5.dp).size(13.dp),
                )
                Text(
                    text = when (side) {
                        is GallerySide.Sealed -> stringResource(Res.string.gallery_subtitle_sealed, side.container.name)
                        is GallerySide.Plain -> pluralStringResource(Res.plurals.gallery_subtitle, side.files.size, side.files.size)
                        is GallerySide.Library -> librarySubtitleOf(side.files)
                    },
                    // The border's sentence whole, on two lines at a phone's width
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = quiet(13.sp),
                )
            }
        }
        if (isLibrary) {
            trailing()
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(CornerShapeInSize))
                    .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onBack)
                    .pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.a11y_gallery_close),
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

// ---- THE SEARCH AND THE FILTER ----

@Composable
private fun GallerySearch(
    state: NoteFilesGalleryState,
    focus: FocusRequester,
    modifier: Modifier,
    onSearching: (Boolean) -> Unit,
    toTheGrid: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.gallery_search)
    CompactField(
        value = state.query,
        onValueChange = {
            state.query = it
            state.current = 0
        },
        label = label,
        icon = NoteeIconPack.Search,
        isFocused = isFocused,
        modifier = modifier,
        fieldModifier = Modifier
            .focusRequester(focus)
            .onFocusChanged {
                isFocused = it.isFocused
                onSearching(it.isFocused)
            }
            // ↓ and Enter go to the files found
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.DirectionDown || event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                    toTheGrid()
                    true
                } else false
            },
    ) {
        if (state.query.isNotEmpty()) {
            val interaction = remember { MutableInteractionSource() }
            val isHovered by interaction.collectIsHoveredAsState()
            Box(
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button) { state.query = "" }
                    .pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.a11y_gallery_clear_search),
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

// The height of the search, of the kinds, of the description and of the two buttons: one line of
// controls, whatever stands on it
internal val CONTROL = 40.dp

// A field of one line, lower than the app's outlined fields, in the inset's grey inside a hairline:
// the search and the description of the gallery. Its label is its placeholder, and what a screen
// reader says of it
@Composable
internal fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    isFocused: Boolean,
    modifier: Modifier,
    fieldModifier: Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    val border by animateColorAsState(if (isFocused) Notee.colors.focus else Notee.colors.dividerSoft, tween(durationMillis = 120))
    Row(
        modifier = modifier.height(CONTROL).clip(shape).background(Notee.colors.insetBg).border(if (isFocused) 1.5.dp else 1.dp, border, shape).padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Notee.colors.textFaded.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
        Box(Modifier.weight(1f).padding(start = 9.dp, end = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = words(14.sp, FontWeight.Normal, Notee.colors.textFaded.copy(alpha = 0.42f)))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = words(14.sp, FontWeight.Normal, Notee.colors.textDefault),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = fieldModifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        trailing()
    }
}

// The kinds, as one control of several sides in the inset's grey, the lit side raised: the search's
// own height and corners beside it. At a phone's width its sides share the width, without the counts
@Composable
private fun GalleryFilters(state: NoteFilesGalleryState, filters: List<Pair<GalleryFilter, Int>>, modifier: Modifier, showsCounts: Boolean, fills: Boolean) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    val lit = RoundedCornerShape(CornerShapeInSize - 3.dp)
    Row(
        modifier = modifier.height(CONTROL).clip(shape).background(Notee.colors.insetBg).border(1.dp, Notee.colors.dividerSoft, shape).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        filters.forEach { (filter, count) ->
            val isSelected = state.filter == filter
            val interaction = remember { MutableInteractionSource() }
            val isHovered by interaction.collectIsHoveredAsState()
            val background by animateColorAsState(
                when {
                    isSelected -> if (Notee.colors.isDark) Notee.colors.selectedBg else Notee.colors.dialogBg
                    isHovered -> Notee.colors.menuLit
                    else -> Color.Transparent
                },
                tween(durationMillis = 120),
            )
            Row(
                modifier = (if (fills) Modifier.weight(1f) else Modifier).fillMaxHeight().clip(lit).background(background)
                    .border(1.dp, if (isSelected) Notee.colors.border else Color.Transparent, lit)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .selectable(selected = isSelected, interactionSource = interaction, indication = null, role = Role.Tab) {
                        state.filter = filter
                        state.current = 0
                    }
                    .padding(horizontal = if (fills) 2.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(labelOf(filter)),
                    maxLines = 1,
                    style = words(13.sp, if (isSelected) FontWeight.SemiBold else FontWeight.Medium, if (isSelected) Notee.colors.textDefault else Notee.colors.textFaded),
                )
                if (showsCounts) Text(
                    modifier = Modifier.padding(start = 6.dp),
                    text = count.toString(),
                    maxLines = 1,
                    style = words(11.5.sp, FontWeight.Medium, if (isSelected) Notee.colors.textFaded else Notee.colors.textHint),
                )
            }
        }
    }
}

private fun labelOf(filter: GalleryFilter): StringResource = when (filter) {
    GalleryFilter.All -> Res.string.gallery_filter_all
    GalleryFilter.Pictures -> Res.string.gallery_filter_pictures
    GalleryFilter.Videos -> Res.string.gallery_filter_videos
    GalleryFilter.Sounds -> Res.string.gallery_filter_sounds
    GalleryFilter.Others -> Res.string.gallery_filter_others
}

// ---- WHAT BOTH LOOKS SHARE: A TAP, THE KEYS ----

// A tap on a file chooses it or lets it go; a second one on it at once adds it, with those chosen before
@Composable
private fun rememberTap(state: NoteFilesGalleryState, gridFocus: FocusRequester, onAdd: (List<GalleryFile>) -> Unit, addsAtADoubleTap: Boolean = true): (Int, GalleryFile) -> Unit {
    val isDesktop = remember { platformIsDesktop() }
    val add by rememberUpdatedState(onAdd)
    val lastTap = remember { arrayOfNulls<Pair<String, TimeSource.Monotonic.ValueTimeMark>>(1) }
    return remember(state, gridFocus) {
        { index, file ->
            state.areKeysUsed = false
            state.current = index
            // The keys go on from the file clicked
            if (isDesktop) runCatching { gridFocus.requestFocus() }
            val last = lastTap[0]
            lastTap[0] = file.storedName to TimeSource.Monotonic.markNow()
            if (addsAtADoubleTap && last != null && last.first == file.storedName && last.second.elapsedNow() < DOUBLE_TAP) {
                lastTap[0] = null
                state.choose(file)
                add(state.chosenFiles())
            } else state.toggle(file)
        }
    }
}

// Space chooses the file the keys are on, Enter adds the chosen ones, else that one
private fun NoteFilesGalleryState.keyOn(key: Key, file: GalleryFile, onAdd: (List<GalleryFile>) -> Unit): Boolean {
    when (key) {
        Key.Spacebar -> toggle(file)
        Key.Enter, Key.NumPadEnter -> {
            if (chosen.isEmpty()) choose(file)
            onAdd(chosenFiles())
        }
        else -> return false
    }
    return true
}

// What a tile says to a screen reader: the words written for it when they say more than its name,
// then its name, its kind and the notes that use it: « Lisbonne au coucher du soleil, lisbonne.png,
// image, utilisé dans 3 notes »
@Composable
private fun spokenOf(file: GalleryFile): String {
    val kindWord = stringResource(kindWordOf(file.kind))
    val base = when {
        file.noteCount > 0 -> pluralStringResource(Res.plurals.a11y_gallery_file, file.noteCount, nameOf(file), kindWord, file.noteCount)
        file.isStandalone -> stringResource(Res.string.a11y_gallery_file_standalone, nameOf(file), kindWord)
        else -> stringResource(Res.string.a11y_gallery_file_unused, nameOf(file), kindWord)
    }
    val extras = buildList {
        if (file.isCorrupted) add(stringResource(Res.string.gallery_badge_corrupted))
        else if (file.isMissing) add(stringResource(Res.string.gallery_badge_missing))
        if (file.trashNoteCount > 0 && file.noteCount == 0) add(pluralStringResource(Res.plurals.gallery_trash_notes, file.trashNoteCount, file.trashNoteCount))
        if (file.driveCopyCount > 1) add(pluralStringResource(Res.plurals.gallery_drive_copies, file.driveCopyCount, file.driveCopyCount))
    }
    val withExtras = if (extras.isEmpty()) base else "$base, ${extras.joinToString(", ")}"
    val words = file.caption?.takeIf { !it.equals(file.name, ignoreCase = true) && !it.equals(file.name?.substringBeforeLast('.'), ignoreCase = true) }
    return if (words == null) withExtras else "$words, $withExtras"
}

// The line that edges a picture, so that a white one stands out of a white card and a dark one of a dark card
@Composable
private fun edge(): Color = if (Notee.colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.09f)

// ---- THE MOSAIC ----

// One row of the mosaic: its files from first on, each by its proportions, at one height. A full row
// fills the width; the last one, short of files, keeps the height asked and stops where they end
internal class MosaicRow(val first: Int, val ratios: List<Float>, val height: Float, val isFull: Boolean) {
    val last: Int get() = first + ratios.size - 1

    // The middle of that file, from the row's left
    fun centreOf(index: Int, gap: Float): Float {
        var x = 0f
        for (i in 0 until index - first) x += ratios[i] * height + gap
        return x + ratios[index - first] * height / 2
    }

    // The file of this row the nearest to that place: where ↑ and ↓ go
    fun nearestTo(x: Float, gap: Float): Int = (first..last).minBy { abs(centreOf(it, gap) - x) }
}

// The rows of the mosaic: files are taken in order until the row, at the width, comes down to the
// height asked; with or without its last file, whichever leaves it the nearer to that height. While
// some files' proportions are still being read (isComplete false), a last row short of files waits.
// A row is never closed on a file that would leave one of its files narrower than minTile, too
// narrow for its words: it stays without that file, taller
internal fun mosaicRows(ratios: List<Float>, width: Float, target: Float, gap: Float, isComplete: Boolean = true, minTile: Float = 0f): List<MosaicRow> {
    val rows = ArrayList<MosaicRow>()
    var first = 0
    while (first < ratios.size) {
        fun heightOf(sum: Float, count: Int) = (width - gap * (count - 1)) / sum
        var end = first
        var sum = 0f
        while (end < ratios.size) {
            sum += ratios[end++]
            if (heightOf(sum, end - first) <= target) break
        }
        if (end - first > 1 && heightOf(sum, end - first) < target) {
            val with = heightOf(sum, end - first)
            val without = heightOf(sum - ratios[end - 1], end - first - 1)
            val isSqueezed = minTile > 0f && ratios.subList(first, end).min() * with < minTile
            if (isSqueezed || without / target < target / with) sum -= ratios[--end]
        }
        val height = heightOf(sum, end - first)
        val isFull = end < ratios.size || height <= target * 1.15f
        if (!isFull && !isComplete) break
        rows += MosaicRow(first, ratios.subList(first, end), if (isFull) height else target, isFull)
        first = end
    }
    return rows
}

// The proportions a file takes in the mosaic: a picture's own, between a tall strip (less tall at a
// phone's width, where its words stand on it) and a panorama; a
// video's screen; a square card for a sound or any other file. null while a picture's are not read yet
private fun NoteFilesGalleryState.mosaicRatioOf(file: GalleryFile, isNarrow: Boolean): Float? {
    if (!file.isLocal || file.isCorrupted || file.isMissing) return if (isNarrow) 1.35f else 1f
    return when (file.kind) {
        GalleryKind.Picture, GalleryKind.Gif -> ratios[file.storedName]?.coerceIn(if (isNarrow) 0.8f else 0.7f, if (isNarrow) 1.9f else 2.4f)
        GalleryKind.Video -> 16f / 9f
        GalleryKind.Sound, GalleryKind.Other -> if (isNarrow) 1.35f else 1f
    }
}

private const val RATIOS_AT_A_TIME = 4
private const val RATIO_PROBE = 96

// Reads the proportions of the gallery's pictures, in their order, four at a time: each decoded
// small by Coil, which opens a sealed one in memory as the pane does, and kept out of its cache
@Composable
private fun MosaicRatios(state: NoteFilesGalleryState) {
    val context = LocalPlatformContext.current
    LaunchedEffect(state, state.side) {
        val pictures = state.files.filter {
            (it.kind == GalleryKind.Picture || it.kind == GalleryKind.Gif) &&
                it.isLocal && !it.isCorrupted && !it.isMissing &&
                it.storedName !in state.ratios
        }
        if (pictures.isEmpty()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        var next = 0
        coroutineScope {
            repeat(RATIOS_AT_A_TIME) {
                launch {
                    while (true) {
                        val file = pictures.getOrNull(next++) ?: break
                        val image = try {
                            val request = ImageRequest.Builder(context).data(file.path).size(RATIO_PROBE, RATIO_PROBE).scale(Scale.FIT)
                                .precision(Precision.INEXACT).memoryCachePolicy(CachePolicy.DISABLED).build()
                            (loader.execute(request) as? SuccessResult)?.image
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                        // One that cannot be read keeps a square
                        state.ratios[file.storedName] = if (image != null && image.width > 0 && image.height > 0) image.width.toFloat() / image.height else 1f
                    }
                }
            }
        }
    }
}

@Composable
private fun MosaicFiles(
    state: NoteFilesGalleryState,
    shown: List<GalleryFile>,
    isNarrow: Boolean,
    hasAPointer: Boolean,
    side: Dp,
    gridFocus: FocusRequester,
    searchFocus: FocusRequester,
    onAdd: (List<GalleryFile>) -> Unit,
    library: GalleryLibrary?,
    media: GalleryMediaActions?,
    openFile: (GalleryFile, Boolean) -> Unit,
    lanPeers: List<LanPeer> = emptyList(),
) {
    MosaicRatios(state)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        // Laid out in whole pixels, so that every gap is the same and every edge is sharp
        val widthPx = with(density) { (maxWidth - side * 2).roundToPx() }
        val gapPx = with(density) { MOSAIC_GAP.roundToPx() }
        val targetPx = with(density) { (if (isNarrow) 112.dp else 128.dp).toPx() }
        val ratios = ArrayList<Float>(shown.size)
        for (file in shown) ratios += state.mosaicRatioOf(file, isNarrow) ?: break
        val minTilePx = with(density) { MOSAIC_MIN_TILE.toPx() }
        val rows = remember(ratios, widthPx, targetPx, gapPx) {
            mosaicRows(ratios, widthPx.toFloat(), targetPx, gapPx.toFloat(), isComplete = ratios.size == shown.size, minTile = minTilePx)
        }
        val placed = rows.lastOrNull()?.let { it.last + 1 } ?: 0
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        var hasFocus by remember { mutableStateOf(false) }
        // In the library a second click on a file lets it go: nothing is added by a double click
        val tap = rememberTap(state, gridFocus, onAdd, addsAtADoubleTap = library == null)
        val searchesByMeaning = searchesFilesByMeaning()

        fun moveTo(index: Int) {
            val at = index.coerceIn(0, placed - 1)
            state.current = at
            val row = rows.indexOfFirst { at <= it.last }
            scope.launch {
                val info = listState.layoutInfo
                val whole = info.visibleItemsInfo.any { it.index == row && it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset - info.afterContentPadding }
                if (!whole) listState.animateScrollToItem(row)
            }
        }

        fun onKey(key: Key): Boolean {
            if (placed == 0) return false
            val at = state.current.coerceIn(0, placed - 1)
            val row = rows.indexOfFirst { at <= it.last }
            when (key) {
                Key.DirectionRight -> moveTo(at + 1)
                Key.DirectionLeft -> moveTo(at - 1)
                Key.DirectionDown -> if (row < rows.lastIndex) moveTo(rows[row + 1].nearestTo(rows[row].centreOf(at, gapPx.toFloat()), gapPx.toFloat()))
                Key.DirectionUp -> if (row == 0) runCatching { searchFocus.requestFocus() } else moveTo(rows[row - 1].nearestTo(rows[row].centreOf(at, gapPx.toFloat()), gapPx.toFloat()))
                // In the library Enter opens any media large (or a document via FileOpener);
                // Space opens media that have a large view and chooses documents instead
                Key.Enter, Key.NumPadEnter -> if (library == null) return state.keyOn(key, shown[at], onAdd)
                    else if (canOpenFromGallery(shown[at], media)) openFile(shown[at], shown[at].kind == GalleryKind.Sound)
                    else state.toggle(shown[at])
                Key.Spacebar -> if (library == null) return state.keyOn(key, shown[at], onAdd)
                    else if (opensLarge(shown[at], media)) openFile(shown[at], false)
                    else state.toggle(shown[at])
                else -> return state.keyOn(key, shown[at], onAdd)
            }
            return true
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
                .focusRequester(gridFocus)
                .onFocusChanged { hasFocus = it.isFocused }
                .onKeyEvent { event -> event.type == KeyEventType.KeyDown && onKey(event.key).also { if (it) state.areKeysUsed = true } }
                .focusable(),
            verticalArrangement = Arrangement.spacedBy(with(density) { gapPx.toDp() }),
            contentPadding = PaddingValues(start = side, end = side, top = 2.dp, bottom = 14.dp),
        ) {
            items(count = rows.size, key = { shown[rows[it].first].storedName }) { at ->
                val row = rows[at]
                val heightPx = row.height.roundToInt()
                Row(horizontalArrangement = Arrangement.spacedBy(with(density) { gapPx.toDp() })) {
                    var left = widthPx - gapPx * (row.ratios.size - 1)
                    row.ratios.forEachIndexed { place, ratio ->
                        val index = row.first + place
                        val file = shown[index]
                        // A full row's last file takes what is left, to the pixel
                        val tilePx = if (row.isFull && place == row.ratios.lastIndex) left else (ratio * row.height).roundToInt().coerceAtMost(left)
                        left -= tilePx
                        val canOpen = canOpenFromGallery(file, media)
                        val openThis: (() -> Unit)? = if (canOpen) { { openFile(file, file.kind == GalleryKind.Sound) } } else null
                        val canShareTile = file.isLocal && !file.isBroken
                        val onSendFiles = library?.onSendFilesToLanPeer
                        val onEmailFiles = library?.onEmailFiles
                        val onDeleteStandalone = library?.onDeleteStandalone
                        val linkShare = library?.linkShare
                        val sendPeersForTile = if (library != null && onSendFiles != null && canShareTile) lanPeers else emptyList()
                        // The files chosen that can be sent, when this one is among them, or this one alone
                        val sharedWithThis: () -> List<GalleryFile> = {
                            if (file.storedName in state.chosen && state.chosen.size > 1) {
                                state.files.filter { it.storedName in state.chosen && it.isLocal && !it.isBroken }
                            } else {
                                listOf(file)
                            }
                        }
                        MosaicTile(
                            file = file,
                            state = state,
                            width = with(density) { tilePx.toDp() },
                            height = with(density) { heightPx.toDp() },
                            isChosen = file.storedName in state.chosen,
                            isCurrent = hasFocus && state.areKeysUsed && index == state.current,
                            isNarrow = isNarrow,
                            hasAPointer = hasAPointer,
                            saysWordsAtRest = !hasAPointer,
                            onTap = { tap(index, file) },
                            onLongPressOpen = if (library != null) openThis else null,
                            onOpenButton = openThis,
                            showsItsLock = library != null,
                            lanPeers = sendPeersForTile,
                            onSendLanPeer = if (library != null && onSendFiles != null && canShareTile) { peer ->
                                val targets = sharedWithThis()
                                if (targets.isNotEmpty()) onSendFiles(targets, peer)
                            } else null,
                            onShareByLink = if (library != null && linkShare != null && canShareTile) {
                                {
                                    val targets = sharedWithThis()
                                    if (targets.isNotEmpty()) library.sharingByLink = { linkShare.contentOf(targets) }
                                }
                            } else null,
                            onEmailFiles = if (library != null && onEmailFiles != null && canShareTile) {
                                {
                                    val targets = sharedWithThis()
                                    if (targets.isNotEmpty()) onEmailFiles(targets)
                                }
                            } else null,
                            onDeleteStandalone = if (library != null && file.canDeleteStandalone && onDeleteStandalone != null) {
                                { library.cleanupPrompt = LibraryCleanupPrompt.DeleteStandalone(listOf(file)) }
                            } else null,
                            isFilteredFrom = library != null && canFilterFrom(listOf(file), searchesByMeaning),
                        )
                    }
                }
            }
        }
        // A row cut by the bottom's hairline fades into the card there, over no more than what
        // shows of it: a sliver of the next row is never left sharp, a whole row never veiled
        val cutPx by remember(listState) {
            derivedStateOf {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()
                if (last != null && last.offset + last.size > info.viewportEndOffset) (info.viewportEndOffset - last.offset).coerceAtLeast(0) else 0
            }
        }
        if (cutPx > 0) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(with(density) { minOf(cutPx, FADE.roundToPx()).toDp() })
                .background(Brush.verticalGradient(listOf(Notee.colors.dialogBg.copy(alpha = 0f), Notee.colors.dialogBg)))
        )
    }
}

private val MOSAIC_GAP = 4.dp

// The narrowest a file of the mosaic may be for its words to stand on it whole
private val MOSAIC_MIN_TILE = 88.dp

// A file of the mosaic: the picture alone at rest where a pointer can come over it. Under the
// pointer, under the keys and once chosen its words come over its bottom, with its facts; where no
// pointer is, its words are there at rest. Chosen, it draws back inside a frame of the accent
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MosaicTile(
    file: GalleryFile,
    state: NoteFilesGalleryState,
    width: Dp,
    height: Dp,
    isChosen: Boolean,
    isCurrent: Boolean,
    isNarrow: Boolean,
    hasAPointer: Boolean,
    saysWordsAtRest: Boolean,
    onTap: () -> Unit,
    // The library's: a press held on any media or document opens it large (or in its viewer)
    onLongPressOpen: (() -> Unit)? = null,
    // Open/enlarge action exposed inside the tile's vertical three-dots menu (without selecting the tile)
    onOpenButton: (() -> Unit)? = null,
    showsItsLock: Boolean = false,
    lanPeers: List<LanPeer> = emptyList(),
    onSendLanPeer: ((LanPeer) -> Unit)? = null,
    onEmailFiles: (() -> Unit)? = null,
    onShareByLink: (() -> Unit)? = null,
    onDeleteStandalone: (() -> Unit)? = null,
    // The library's: its menu filters the view from this file
    isFilteredFrom: Boolean = false,
) {
    val hoverInteraction = remember { MutableInteractionSource() }
    val tileInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()
    var menuOpen by remember(file.storedName) { mutableStateOf(false) }
    val hasContextMenu = onOpenButton != null || onEmailFiles != null || onShareByLink != null || onSendLanPeer != null || onDeleteStandalone != null || isFilteredFrom
    val spoken = spokenOf(file)
    val shape = RoundedCornerShape(CornerShapeMinSize)
    val inset by animateDpAsState(if (isChosen) 6.dp else 0.dp, tween(durationMillis = 140))
    val accent = Notee.colors.accent
    val isDiagnosticCard = !file.isLocal || file.isCorrupted || file.isMissing
    val isACard = isDiagnosticCard || file.kind == GalleryKind.Sound || file.kind == GalleryKind.Other
    val isPointedAt = isHovered || isCurrent || isChosen
    // At rest a picture says the words written for it, or its name: never its bare kind
    val saysItsWords = isPointedAt || (saysWordsAtRest && (file.caption != null || file.name != null))
    // Outer non-merged Box holds hover state across both the tile and its menu button,
    // keeping the three-dots menu semantically separate from the tile's checkbox/long-press target.
    Box(
        modifier = Modifier
            .size(width, height)
            .hoverable(hoverInteraction)
            .onLanSecondaryPress(enabled = hasContextMenu, key = file.storedName) {
                menuOpen = true
            },
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
                .focusProperties { canFocus = false }
                .semantics(mergeDescendants = true) { contentDescription = spoken }
                .clip(shape)
                .background(if (isChosen) accent.copy(alpha = 0.2f).compositeOver(Notee.colors.dialogBg) else Color.Transparent)
                .then(
                    if (onLongPressOpen == null) Modifier.toggleable(value = isChosen, interactionSource = tileInteraction, indication = null, role = Role.Checkbox, onValueChange = { onTap() })
                    // The pane's own long press reads the click too: one reader, so that the release of a
                    // held press never also chooses the file
                    else Modifier
                        .semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(isChosen)
                            onClick { onTap(); true }
                        }
                        .noteeLongPress(file.storedName, onLongPress = { onLongPressOpen() }, onTap = { onTap() })
                )
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            val isPdfThumb = !isDiagnosticCard && file.extension.equals("pdf", ignoreCase = true) && state.pdfPreview != null
            val semanticMod = state.semanticOnlyModalityOf(file)
            val hasTopStartBadges = (showsItsLock && (file.isSealed || file.isOnlineOnly || file.hasAlertBadge)) || semanticMod != null
            Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(if (inset > 0.dp) 2.dp else 0.dp))) {
                when {
                    isDiagnosticCard -> FileCard(file, isNarrow = isNarrow, isLit = isHovered && !isChosen, hasTopBadges = hasTopStartBadges)
                    file.kind == GalleryKind.Picture || file.kind == GalleryKind.Gif -> PictureThumbnail(file)
                    file.kind == GalleryKind.Video -> VideoThumbnail(file, state, showsPlay = !saysItsWords || height >= 120.dp)
                    file.kind == GalleryKind.Other -> if (isPdfThumb) {
                        PdfThumbnail(
                            file = file,
                            state = state,
                            isNarrow = isNarrow,
                            isLit = isHovered && !isChosen,
                            showsWords = saysItsWords,
                            withFacts = isPointedAt && width - inset * 2 >= 150.dp,
                            isOnANarrowFile = width - inset * 2 < 116.dp,
                            hasTopBadges = hasTopStartBadges,
                        )
                    } else {
                        FileCard(file, isNarrow = isNarrow, isLit = isHovered && !isChosen, hasTopBadges = hasTopStartBadges)
                    }
                    else -> FileCard(file, isNarrow = isNarrow, isLit = isHovered && !isChosen, hasTopBadges = hasTopStartBadges)
                }
                if (saysItsWords && !isACard) MosaicWords(file, withFacts = isPointedAt && width - inset * 2 >= 150.dp, isOnANarrowFile = width - inset * 2 < 116.dp)
            }
            // Its edge: the keys' ring, else the accent's frame, else error tint on broken files, else hairline
            when {
                isCurrent -> Box(Modifier.fillMaxSize().border(2.dp, Notee.colors.focus, shape).padding(2.dp).border(1.dp, Notee.colors.dialogBg, RoundedCornerShape(2.dp)))
                isChosen -> Box(Modifier.fillMaxSize().border(2.dp, accent, shape))
                file.isBroken -> Box(Modifier.fillMaxSize().border(1.5.dp, Notee.colors.error.copy(alpha = 0.65f), shape))
                else -> Box(Modifier.fillMaxSize().border(1.dp, edge(), shape))
            }
            val checkBadgeShown = isChosen || isHovered || (hasAPointer && menuOpen)
            CheckBadge(isChosen = isChosen, isShown = checkBadgeShown, Modifier.align(Alignment.TopEnd).padding(6.dp))
            // Top-start horizontal badge row: padlock (sealed), subtle cloud (online-only),
            // alert badges (ONLY on corrupted/missing/unused/duplicates), and semantic modality badge.
            // Uses FlowRow so multiple badges stay on one clean top strip instead of overlapping card icons.
            val hasMediaCornerBadge = !isDiagnosticCard && (file.kind == GalleryKind.Gif || file.kind == GalleryKind.Video || isPdfThumb)
            if (hasTopStartBadges) {
                FlowRow(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = if (hasMediaCornerBadge) 28.dp else 6.dp, end = 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showsItsLock && file.isSealed) {
                        Badge(
                            text = null,
                            modifier = Modifier,
                            icon = ActionbarIconPack.Lock,
                            outerPadding = 0.dp,
                        )
                    }
                    if (showsItsLock && file.isOnlineOnly) {
                        Badge(
                            text = null,
                            modifier = Modifier,
                            icon = CloudOnlyIcon,
                            outerPadding = 0.dp,
                        )
                    }
                    if (showsItsLock && file.hasAlertBadge) {
                        val alertBg: Color
                        val alertIcon: ImageVector
                        val alertLabel: String?
                        when {
                            file.isCorrupted -> {
                                alertBg = Notee.colors.error.copy(alpha = 0.9f)
                                alertIcon = AlertTriangleIcon
                                alertLabel = stringResource(Res.string.gallery_badge_corrupted)
                            }
                            file.isMissing -> {
                                alertBg = Notee.colors.error.copy(alpha = 0.9f)
                                alertIcon = AlertTriangleIcon
                                alertLabel = stringResource(Res.string.gallery_badge_missing)
                            }
                            file.isUnused && file.trashNoteCount > 0 -> {
                                alertBg = AmberGoldColor.copy(alpha = 0.9f)
                                alertIcon = UnusedIcon
                                alertLabel = stringResource(Res.string.gallery_badge_trash_only)
                            }
                            file.isUnused -> {
                                alertBg = AmberGoldColor.copy(alpha = 0.9f)
                                alertIcon = UnusedIcon
                                alertLabel = stringResource(Res.string.gallery_badge_unused)
                            }
                            else -> {
                                alertBg = AmberGoldColor.copy(alpha = 0.9f)
                                alertIcon = DuplicatesIcon
                                alertLabel = stringResource(Res.string.gallery_badge_drive_copies, file.totalDriveCopies)
                            }
                        }
                        Badge(
                            text = if (width >= 112.dp) alertLabel else null,
                            modifier = Modifier,
                            icon = alertIcon,
                            background = alertBg,
                            outerPadding = 0.dp,
                        )
                        // If BOTH broken/unused AND has Drive duplicates, show the duplicate pill too when tall enough
                        if ((file.isBroken || file.isUnused) && file.hasDriveDuplicates && height >= 100.dp) {
                            Badge(
                                text = if (width >= 112.dp) stringResource(Res.string.gallery_badge_drive_copies, file.totalDriveCopies) else null,
                                modifier = Modifier,
                                icon = DuplicatesIcon,
                                background = AmberGoldColor.copy(alpha = 0.9f),
                                outerPadding = 0.dp,
                            )
                        }
                    }
                    semanticMod?.let { mod ->
                        val semRes = when (mod) {
                            SemanticModality.IMAGE, SemanticModality.VIDEO -> Res.string.semantic_badge_visual
                            SemanticModality.AUDIO -> Res.string.semantic_badge_audio
                            SemanticModality.TEXT -> Res.string.semantic_badge_text
                        }
                        Box(
                            modifier = Modifier
                                .height(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Notee.colors.accent.copy(alpha = 0.88f))
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(semRes),
                                style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.onAccent),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        val checkBadgeShown = isChosen || isHovered || (hasAPointer && menuOpen)
        val menuTopPad = if (hasAPointer || checkBadgeShown) 30.dp else 6.dp
        if (hasContextMenu && (!hasAPointer || isHovered || menuOpen)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = menuTopPad, end = 6.dp)
                    .size(width = 20.dp, height = 22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isACard) Notee.colors.dialogBg.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, if (isACard) Notee.colors.border else Color.White.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Dots,
                    contentDescription = stringResource(Res.string.a11y_gallery_file_menu),
                    tint = if (isACard) Notee.colors.icon else Color.White,
                    modifier = Modifier.size(13.dp).rotate(90f),
                )
            }
        }
        if (hasContextMenu && menuOpen) {
            val openEntry = onOpenButton?.let { open ->
                NoteeMenuEntry.Action(
                    label = stringResource(openActionLabelOf(file.kind)),
                    icon = openActionIconOf(file.kind),
                    onClick = open,
                )
            }
            val filterEntries = if (isFilteredFrom) viewFilterEntries(state, listOf(file)) else emptyList()
            val shareEntries = attachmentShareMenuEntries(
                lanPeers = lanPeers,
                onEmail = onEmailFiles,
                onSendLanPeer = onSendLanPeer,
                onShareByLink = onShareByLink,
            )
            val deleteEntry = onDeleteStandalone?.let { delete ->
                NoteeMenuEntry.Action(
                    label = pluralStringResource(Res.plurals.gallery_library_delete_standalone, 1, 1),
                    icon = ActionbarIconPack.Trash,
                    isDestructive = true,
                    onClick = delete,
                )
            }
            val entries = buildList<NoteeMenuEntry> {
                if (openEntry != null) {
                    add(openEntry)
                }
                if (filterEntries.isNotEmpty()) {
                    if (isNotEmpty()) add(NoteeMenuEntry.Divider)
                    addAll(filterEntries)
                }
                if (shareEntries.isNotEmpty()) {
                    if (isNotEmpty()) add(NoteeMenuEntry.Divider)
                    addAll(shareEntries)
                }
                if (deleteEntry != null) {
                    if (isNotEmpty()) add(NoteeMenuEntry.Divider)
                    add(deleteEntry)
                }
            }
            NoteeMenu(
                expanded = true,
                onDismissRequest = { menuOpen = false },
                entries = entries,
            )
        }
    }
}

// The words of a file of the mosaic, over the bottom of its picture: what it is called, and where
// there is room its facts
@Composable
private fun MosaicWords(file: GalleryFile, withFacts: Boolean, isOnANarrowFile: Boolean) {
    // On a narrow file the words are a little smaller, nearer its edges and on up to three lines, so
    // that none is broken
    val side = if (isOnANarrowFile) 6.dp else 8.dp
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.7f))))
                .padding(start = side, end = side, top = 18.dp, bottom = 6.dp)
        ) {
            Text(
                text = titleOf(file),
                maxLines = if (isOnANarrowFile) 3 else 2,
                overflow = TextOverflow.Ellipsis,
                style = if (isOnANarrowFile) words(11.sp, FontWeight.Medium, Color.White, 14.sp) else words(12.sp, FontWeight.Medium, Color.White, 15.sp),
            )
            if (withFacts) Text(text = factsOf(file), maxLines = 1, overflow = TextOverflow.Ellipsis, style = words(10.5.sp, FontWeight.Normal, Color.White.copy(alpha = 0.82f), 13.sp))
        }
    }
}

// A sound or any other file in the mosaic: a card of the inset's grey, its mark, what it is called, its facts
@Composable
private fun FileCard(
    file: GalleryFile,
    isNarrow: Boolean,
    isLit: Boolean,
    hasTopBadges: Boolean = false,
) {
    val base = Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isLit) Notee.colors.menuLit.compositeOver(base) else base)
            .padding(
                start = 8.dp,
                end = 8.dp,
                top = if (hasTopBadges) (if (isNarrow) 18.dp else 24.dp) else 0.dp,
                bottom = if (hasTopBadges) 4.dp else 0.dp,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KindMark(file, if (isNarrow) 26.dp else 40.dp)
        Text(
            modifier = Modifier.padding(top = if (isNarrow) 5.dp else 9.dp),
            text = titleOf(file),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = words(11.5.sp, FontWeight.Medium, Notee.colors.textDefault, 14.sp),
        )
        Text(
            modifier = Modifier.padding(top = 2.dp),
            text = factsOf(file, withNotes = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = quiet(10.5.sp),
        )
    }
}

// ---- WHAT A TILE SHOWS OF ITS FILE ----

// The round mark of a tile: the accent and a tick once chosen, an empty ring under the pointer to
// say it can be
@Composable
private fun CheckBadge(isChosen: Boolean, isShown: Boolean, modifier: Modifier) {
    if (!isShown) return
    Box(
        modifier = modifier.size(20.dp).clip(CircleShape)
            .background(if (isChosen) Notee.colors.accent else Color.Black.copy(alpha = 0.2f))
            .border(1.5.dp, Color.White.copy(alpha = if (isChosen) 1f else 0.92f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isChosen) Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Notee.colors.onAccent, modifier = Modifier.size(13.dp))
    }
}

private val PLAIN_LOOK = NoteePictureLook()

// The pane's own drawing of a picture, decoded at the tile's size by Coil and kept in its memory cache
@Composable
private fun PictureThumbnail(file: GalleryFile) {
    Box(Modifier.fillMaxSize().background(Notee.colors.insetBg)) {
        var isDecoded by remember(file.path) { mutableStateOf(false) }
        NoteePicture(
            path = file.path,
            look = PLAIN_LOOK,
            fill = true,
            modifier = Modifier.fillMaxSize(),
            onSize = { if (!isDecoded) isDecoded = true },
            animates = false,
            placeholderColor = Notee.colors.insetBg,
        )
        if (!isDecoded) Icon(
            imageVector = ToolbarIconPack.Polaroid,
            contentDescription = null,
            tint = Notee.colors.textHint.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.Center).size(24.dp),
        )
        if (file.kind == GalleryKind.Gif) Badge(stringResource(Res.string.gallery_badge_gif), Modifier.align(Alignment.TopStart))
    }
}

// A video's first picture as the pane reads it, a play mark where it has the room, and at the top
// left a small one with its length
@Composable
private fun VideoThumbnail(file: GalleryFile, state: NoteFilesGalleryState, showsPlay: Boolean) {
    // A video with no poster (or one the device cannot read) keeps a dark slate
    // that stands out of the dark theme's card too
    BoxWithConstraints(Modifier.fillMaxSize().background(if (Notee.colors.isDark) VIDEO_BACKDROP_ON_DARK else VIDEO_BACKDROP)) {
        val widthPx = constraints.maxWidth
        var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
        LaunchedEffect(file.path) { poster = state.posterOf(file, widthPx) }
        poster?.picture?.let { picture ->
            Image(bitmap = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (showsPlay) Box(
            Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Badge(poster?.durationMillis?.takeIf { it > 0 }?.let { noteeTimeOf(it) }, Modifier.align(Alignment.TopStart), icon = if (showsPlay) null else Icons.Filled.PlayArrow)
    }
}

@Composable
private fun PdfThumbnail(
    file: GalleryFile,
    state: NoteFilesGalleryState,
    isNarrow: Boolean,
    isLit: Boolean,
    showsWords: Boolean,
    withFacts: Boolean,
    isOnANarrowFile: Boolean,
    hasTopBadges: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth
        var page by remember(file.path) { mutableStateOf<PdfPageImage?>(null) }
        LaunchedEffect(file.path, widthPx) {
            if (widthPx > 0) page = state.pdfPreviewOf(file, widthPx)
        }
        val rendered = page
        if (rendered != null) {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                Image(
                    bitmap = rendered.picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Badge("PDF", Modifier.align(Alignment.TopStart))
                if (showsWords) {
                    MosaicWords(file, withFacts = withFacts, isOnANarrowFile = isOnANarrowFile)
                }
            }
        } else {
            FileCard(file, isNarrow = isNarrow, isLit = isLit, hasTopBadges = hasTopBadges)
        }
    }
}

private val VIDEO_BACKDROP = Color(0xFF26282D)
private val VIDEO_BACKDROP_ON_DARK = Color(0xFF40444D)

// The mark of a file that has no picture: a sound, a disc in a wash of the accent with a note of
// music; any other file, a sheet of paper with its icon (a PDF's own)
@Composable
private fun KindMark(file: GalleryFile, height: Dp) {
    if (file.isBroken) {
        Box(
            Modifier.size(height).clip(CircleShape).background(Notee.colors.error.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = AlertTriangleIcon, contentDescription = null, tint = Notee.colors.error, modifier = Modifier.size(height * 0.52f))
        }
        return
    }
    if (file.kind == GalleryKind.Sound) Box(Modifier.size(height).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(imageVector = MusicIcon, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(height * 0.5f))
    } else if (file.kind == GalleryKind.Picture || file.kind == GalleryKind.Gif) {
        Box(Modifier.size(height).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(imageVector = ToolbarIconPack.Polaroid, contentDescription = null, tint = Notee.colors.icon, modifier = Modifier.size(height * 0.52f))
        }
    } else if (file.kind == GalleryKind.Video) {
        Box(Modifier.size(height).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(height * 0.55f))
        }
    } else {
        val sheet = RoundedCornerShape(CornerShapeMinSize)
        Box(
            Modifier.size(width = height * 0.8f, height = height).shadow(if (Notee.colors.isDark) 0.dp else 3.dp, sheet, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)).clip(sheet)
                .background(if (Notee.colors.isDark) Notee.colors.selectedBg else Notee.colors.dialogBg)
                .border(1.dp, Notee.colors.border, sheet),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (file.extension.equals("pdf", ignoreCase = true)) ActionbarIconPack.FileTypePdf else ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = Notee.colors.icon,
                modifier = Modifier.size(height * 0.5f),
            )
        }
    }
}

@Composable
private fun Badge(
    text: String?,
    modifier: Modifier,
    icon: ImageVector? = null,
    background: Color = Color.Black.copy(alpha = 0.55f),
    outerPadding: Dp = 6.dp,
) {
    if (text == null && icon == null) return
    Row(
        modifier = modifier
            .then(if (outerPadding > 0.dp) Modifier.padding(outerPadding) else Modifier)
            .height(18.dp)
            .clip(RoundedCornerShape(CornerShapeMinSize))
            .background(background)
            .padding(start = if (icon != null) 3.dp else 5.dp, end = if (text != null) 5.dp else 3.dp)
            .widthIn(min = if (text == null) 14.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        if (text != null) Text(
            modifier = Modifier.padding(start = if (icon != null) 3.dp else 0.dp),
            text = text,
            maxLines = 1,
            style = words(10.sp, FontWeight.SemiBold, Color.White, 13.sp),
        )
    }
}

// ---- WHEN THERE IS NOTHING TO SHOW ----

// No note names a file yet: what the gallery is for, and the way to the first one
@Composable
private fun GalleryEmpty(side: GallerySide?, onNewFiles: (() -> Unit)?, isLibrary: Boolean = false) {
    val sealed = side as? GallerySide.Sealed
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyFan()
        Text(
            modifier = Modifier.padding(top = 22.dp).widthIn(max = 440.dp),
            text = if (sealed != null) stringResource(Res.string.gallery_empty_title_sealed, sealed.container.name) else stringResource(Res.string.gallery_empty_title),
            textAlign = TextAlign.Center,
            style = words(17.sp, FontWeight.SemiBold, Notee.colors.textDefault, 22.sp),
        )
        Text(
            modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp),
            text = stringResource(if (sealed != null) Res.string.gallery_empty_text_sealed else if (isLibrary) Res.string.gallery_library_empty_text else Res.string.gallery_empty_text),
            textAlign = TextAlign.Center,
            style = quiet(14.sp).copy(lineHeight = 21.sp),
        )
        if (onNewFiles != null) Button(
            modifier = Modifier.padding(top = 22.dp).height(CONTROL).pointerHoverIcon(PointerIcon.Hand),
            onClick = onNewFiles,
            shape = RoundedCornerShape(CornerShapeInSize),
            contentPadding = PaddingValues(horizontal = 22.dp),
        ) {
            Text(text = stringResource(Res.string.dialog_box_confirm_add_new_files))
        }
    }
}

// The empty gallery's drawing: the kinds of files it will hold, as three sheets held like cards, a
// picture in front in the accent, a sound and a document behind
@Composable
private fun EmptyFan() {
    Box(Modifier.size(width = 190.dp, height = 112.dp), contentAlignment = Alignment.Center) {
        FanSheet(MusicIcon, turn = -12f, x = (-52).dp, y = 8.dp, mark = (-10).dp, isInFront = false)
        FanSheet(ActionbarIconPack.FileDescription, turn = 12f, x = 52.dp, y = 8.dp, mark = 10.dp, isInFront = false)
        FanSheet(ToolbarIconPack.Polaroid, turn = 0f, x = 0.dp, y = 0.dp, mark = 0.dp, isInFront = true)
    }
}

@Composable
private fun FanSheet(icon: ImageVector, turn: Float, x: Dp, y: Dp, mark: Dp, isInFront: Boolean) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    val colors = Notee.colors
    val paper = if (colors.isDark) colors.selectedBg else colors.dialogBg
    Box(
        modifier = Modifier.offset(x, y).graphicsLayer { rotationZ = turn }
            .shadow(if (isInFront) 10.dp else 4.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
            .size(width = 76.dp, height = 94.dp).clip(shape)
            .background(if (isInFront) colors.accent.copy(alpha = 0.14f).compositeOver(paper) else paper)
            .border(1.dp, if (isInFront) colors.accent.copy(alpha = 0.45f) else colors.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isInFront) colors.accent else colors.textFaded.copy(alpha = 0.45f),
            modifier = Modifier.offset(x = mark).size(if (isInFront) 36.dp else 26.dp),
        )
    }
}

// The search, the filters of the view or the tags leave nothing: said, with the way back
@Composable
private fun GalleryNoMatch(state: NoteFilesGalleryState) {
    val isSearch = state.query.isNotBlank() || (state.viewFilters.isEmpty() && state.tags.isEmpty())
    val isFiltered = !isSearch && state.viewFilters.isNotEmpty()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = NoteeIconPack.SearchOff, contentDescription = null, tint = Notee.colors.textHint, modifier = Modifier.size(32.dp))
        Text(
            modifier = Modifier.padding(top = 14.dp).widthIn(max = 420.dp),
            text = when {
                isSearch -> stringResource(Res.string.gallery_no_match, state.query.trim())
                isFiltered -> stringResource(Res.string.gallery_no_match_filters)
                else -> stringResource(Res.string.gallery_no_match_tags)
            },
            textAlign = TextAlign.Center,
            style = words(15.sp, FontWeight.Medium, Notee.colors.textDefault, 20.sp),
        )
        TextButton(
            modifier = Modifier.padding(top = 6.dp).pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            onClick = {
                state.query = ""
                state.filter = GalleryFilter.All
                // What it names goes; the rest stays as long as it leaves something to see
                if (isFiltered) state.clearFilters()
                if (state.shown().isEmpty()) state.tags = emptySet()
                if (state.shown().isEmpty()) state.clearFilters()
            },
        ) {
            Text(
                text = stringResource(
                    when {
                        isSearch -> Res.string.gallery_clear_search
                        isFiltered -> Res.string.gallery_clear_filters
                        else -> Res.string.gallery_clear_tags
                    }
                ),
                color = Notee.colors.accent,
            )
        }
    }
}

// Files from the Finder over the window: the gallery says it takes them, in place of its files
@Composable
private fun GalleryDropOver(side: Dp) {
    Box(
        Modifier.fillMaxSize().padding(start = side, end = side, bottom = 12.dp).clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.dialogBg.copy(alpha = 0.92f))
            .border(1.5.dp, Notee.colors.accent.copy(alpha = 0.6f), RoundedCornerShape(CornerShapeInSize)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = stringResource(Res.string.dialog_box_text_file_drop), style = words(16.sp, FontWeight.Medium, Notee.colors.accent))
    }
}

// ---- THE BOTTOM: THE DESCRIPTION, ANNULER, AJOUTER ----

@Composable
private fun GalleryBottom(
    state: NoteFilesGalleryState,
    isNarrow: Boolean,
    side: Dp,
    showsLegend: Boolean,
    // With no file to choose, Annuler alone: the invitation above says the rest
    hasFiles: Boolean,
    onAdd: (List<GalleryFile>) -> Unit,
    onClose: () -> Unit,
) {
    val count = state.chosen.size
    val confirm: @Composable (Modifier) -> Unit = { modifier ->
        Button(
            onClick = { onAdd(state.chosenFiles()) },
            enabled = count > 0,
            modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            contentPadding = PaddingValues(horizontal = 20.dp),
            colors = ButtonDefaults.buttonColors(disabledContainerColor = Notee.colors.insetBg, disabledContentColor = Notee.colors.textHint),
        ) {
            Text(
                text = if (count == 0) stringResource(Res.string.gallery_confirm_none) else pluralStringResource(Res.plurals.gallery_confirm, count, count),
                maxLines = 1,
            )
        }
    }
    val dismiss: @Composable () -> Unit = {
        TextButton(
            onClick = onClose,
            modifier = Modifier.height(CONTROL).pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            contentPadding = PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
        ) {
            Text(text = stringResource(Res.string.dialog_box_dismiss_button), style = NoteeStyle())
        }
    }
    val around = Modifier.fillMaxWidth().padding(start = side, end = side, top = if (isNarrow) 12.dp else 14.dp, bottom = if (isNarrow) 14.dp else 16.dp)
    if (!hasFiles) Row(around, horizontalArrangement = Arrangement.End) {
        dismiss()
    } else if (isNarrow) Column(around) {
        if (showsLegend) LegendField(state, Modifier.fillMaxWidth().padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            dismiss()
            Spacer(Modifier.width(6.dp))
            confirm(Modifier.weight(1f).height(44.dp))
        }
    } else Row(around, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { LegendField(state, Modifier.widthIn(max = 380.dp).fillMaxWidth()) }
        Spacer(Modifier.width(16.dp))
        dismiss()
        Spacer(Modifier.width(6.dp))
        confirm(Modifier.height(CONTROL).widthIn(min = 196.dp))
    }
}

// The description of « Joindre des fichiers », the same: written as the legend of each line added
@Composable
private fun LegendField(state: NoteFilesGalleryState, modifier: Modifier) {
    val legend by state.legend.collectAsState()
    var isFocused by remember { mutableStateOf(false) }
    CompactField(
        value = legend,
        onValueChange = { state.legend.value = it },
        label = stringResource(Res.string.dialog_box_hint_legend),
        icon = ActionbarIconPack.Pencil,
        isFocused = isFocused,
        modifier = modifier,
        fieldModifier = Modifier.onFocusChanged { isFocused = it.isFocused },
    )
}

// ---- WORDS ----

// What a file is called on its tile: the words written for it (a legend of a note's line, the
// description typed when it was added), else its name, else its kind as the editor's fold says it
@Composable
internal fun titleOf(file: GalleryFile): String = file.caption ?: nameOf(file)

// The library header subtitle: stays clean when all files are healthy & used; summarizes
// unused remnants, corrupted/missing files, and Drive duplicates whenever any exist.
@Composable
private fun librarySubtitleOf(files: List<GalleryFile>): String {
    val unused = files.count { it.isUnused }
    val broken = files.count { it.isBroken }
    val duplicates = files.count { it.hasDriveDuplicates }
    if (unused == 0 && broken == 0 && duplicates == 0) {
        return pluralStringResource(Res.plurals.gallery_library_subtitle, files.size, files.size)
    }
    return buildList {
        add(pluralStringResource(Res.plurals.gallery_library_subtitle_total, files.size, files.size))
        if (unused > 0) add(pluralStringResource(Res.plurals.gallery_library_summary_unused, unused, unused))
        if (broken > 0) add(pluralStringResource(Res.plurals.gallery_library_summary_corrupted, broken, broken))
        if (duplicates > 0) add(pluralStringResource(Res.plurals.gallery_library_summary_duplicates, duplicates, duplicates))
    }.joinToString(" · ")
}

// The quiet line of a file: JPG · 1,2 Mo · 3 notes · 5 réf. · 2 copies Drive
@Composable
internal fun factsOf(file: GalleryFile, withNotes: Boolean = true): String = buildList {
    file.extension.uppercase().takeIf { it.isNotEmpty() }?.let(::add)
    file.size?.let { add(sizeText(it)) }
    if (withNotes) {
        when {
            file.noteCount > 0 -> {
                add(pluralStringResource(Res.plurals.gallery_notes, file.noteCount, file.noteCount))
                if (file.referenceCount > file.noteCount) {
                    add(pluralStringResource(Res.plurals.gallery_refs_count, file.referenceCount, file.referenceCount))
                }
                if (file.trashNoteCount > 0) {
                    add(pluralStringResource(Res.plurals.gallery_trash_notes, file.trashNoteCount, file.trashNoteCount))
                }
            }
            file.trashNoteCount > 0 -> add(pluralStringResource(Res.plurals.gallery_trash_notes, file.trashNoteCount, file.trashNoteCount))
            file.isStandalone -> add(stringResource(Res.string.gallery_standalone_label))
            else -> add(stringResource(Res.string.gallery_notes_zero))
        }
    }
    if (file.isCorrupted) add(stringResource(Res.string.gallery_badge_corrupted))
    else if (file.isMissing) add(stringResource(Res.string.gallery_badge_missing))
    if (file.driveCopyCount > 1) add(pluralStringResource(Res.plurals.gallery_drive_copies, file.driveCopyCount, file.driveCopyCount))
    if (file.residualPlainDriveCopyCount > 0) add(pluralStringResource(Res.plurals.gallery_drive_residual_plain, file.residualPlainDriveCopyCount, file.residualPlainDriveCopyCount))
}.joinToString(" · ")

@Composable
internal fun words(size: TextUnit, weight: FontWeight, color: Color, lineHeight: TextUnit = size * 1.3f) =
    NoteeStyle().copy(fontSize = size, lineHeight = lineHeight, fontWeight = weight, color = color)

// Its name as it was added, else its kind as the editor's fold says it: image.jpg, vidéo.mp4
@Composable
private fun nameOf(file: GalleryFile): String {
    file.name?.let { return it }
    val kind = stringResource(
        when (file.kind) {
            GalleryKind.Picture, GalleryKind.Gif -> Res.string.editor_fold_image
            GalleryKind.Video -> Res.string.editor_fold_video
            GalleryKind.Sound -> Res.string.editor_fold_sound
            GalleryKind.Other -> Res.string.editor_fold_file
        }
    )
    return if (file.extension.isEmpty()) kind else "$kind.${file.extension}"
}

private fun kindWordOf(kind: GalleryKind): StringResource = when (kind) {
    GalleryKind.Picture -> Res.string.a11y_gallery_kind_picture
    GalleryKind.Gif -> Res.string.a11y_gallery_kind_gif
    GalleryKind.Video -> Res.string.a11y_gallery_kind_video
    GalleryKind.Sound -> Res.string.a11y_gallery_kind_sound
    GalleryKind.Other -> Res.string.a11y_gallery_kind_file
}

// 840 Ko, 1,2 Mo: one decimal under ten of a unit
@Composable
internal fun sizeText(bytes: Long): String {
    val separator = stringResource(Res.string.gallery_decimal_separator)
    fun number(value: Double): String {
        if (value >= 10) return value.roundToLong().toString()
        val tenths = (value * 10).roundToLong()
        return if (tenths % 10 == 0L) (tenths / 10).toString() else "${tenths / 10}$separator${tenths % 10}"
    }
    return when {
        bytes < 1_000 -> stringResource(Res.string.gallery_size_bytes, bytes.toString())
        bytes < 1_000_000 -> stringResource(Res.string.gallery_size_kb, number(bytes / 1_000.0))
        bytes < 1_000_000_000 -> stringResource(Res.string.gallery_size_mb, number(bytes / 1_000_000.0))
        else -> stringResource(Res.string.gallery_size_gb, number(bytes / 1_000_000_000.0))
    }
}

@Composable
internal fun quiet(size: TextUnit) =
    NoteeStyle().copy(fontSize = size, lineHeight = size * 1.3f, fontWeight = FontWeight.Normal, color = Notee.colors.textFaded)

// A note of music, drawn in lines as the app's icons are (Tabler's)
internal val MusicIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Music", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3f, 17f)
            arcTo(3f, 3f, 0f, true, false, 9f, 17f)
            arcTo(3f, 3f, 0f, true, false, 3f, 17f)
            moveTo(13f, 17f)
            arcTo(3f, 3f, 0f, true, false, 19f, 17f)
            arcTo(3f, 3f, 0f, true, false, 13f, 17f)
            moveTo(9f, 17f)
            lineTo(9f, 4f)
            lineTo(19f, 4f)
            lineTo(19f, 17f)
            moveTo(9f, 8f)
            lineTo(19f, 8f)
        }
    }.build()
}

@Composable
private fun ComicLibraryModeSwitcher(
    isComicMode: Boolean,
    comicCount: Int,
    onSelectComicMode: (Boolean) -> Unit,
) {
    val colors = Notee.colors
    val comicAccent = if (colors.isDark) Color(0xFF818CF8) else Color(0xFF4338CA)
    val shape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(colors.insetBg)
            .border(1.dp, colors.cardBorder, shape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(if (!isComicMode) colors.cardBg else Color.Transparent)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button) { onSelectComicMode(false) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = stringResource(Res.string.gallery_mode_all_media),
                maxLines = 1,
                softWrap = false,
                style = words(12.sp, FontWeight.SemiBold, if (!isComicMode) colors.textDefault else colors.textMuted),
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(if (isComicMode) colors.cardBg else Color.Transparent)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button) { onSelectComicMode(true) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = ComicBookIcon,
                contentDescription = null,
                tint = if (isComicMode) comicAccent else colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = stringResource(Res.string.gallery_mode_comic_library),
                maxLines = 1,
                softWrap = false,
                style = words(12.sp, FontWeight.SemiBold, if (isComicMode) comicAccent else colors.textMuted),
            )
            if (comicCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(comicAccent.copy(alpha = if (colors.isDark) 0.22f else 0.13f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "$comicCount",
                        maxLines = 1,
                        softWrap = false,
                        style = words(10.sp, FontWeight.Bold, comicAccent),
                    )
                }
            }
        }
    }
}
