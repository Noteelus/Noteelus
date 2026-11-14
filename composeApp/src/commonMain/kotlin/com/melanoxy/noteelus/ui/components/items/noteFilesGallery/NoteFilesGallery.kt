package com.melanoxy.noteelus.ui.components.items.noteFilesGallery

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GalleryKind
import com.melanoxy.noteelus.data.services.GallerySide
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.fileDrop.filesDropTarget
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_gallery_back
import noteelus.composeapp.generated.resources.a11y_gallery_clear_search
import noteelus.composeapp.generated.resources.a11y_gallery_file
import noteelus.composeapp.generated.resources.a11y_gallery_kind_file
import noteelus.composeapp.generated.resources.a11y_gallery_kind_gif
import noteelus.composeapp.generated.resources.a11y_gallery_kind_picture
import noteelus.composeapp.generated.resources.a11y_gallery_kind_sound
import noteelus.composeapp.generated.resources.a11y_gallery_kind_video
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_new_files
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_old_files
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_hint_legend
import noteelus.composeapp.generated.resources.dialog_box_text_file_drop
import noteelus.composeapp.generated.resources.editor_fold_file
import noteelus.composeapp.generated.resources.editor_fold_image
import noteelus.composeapp.generated.resources.editor_fold_sound
import noteelus.composeapp.generated.resources.editor_fold_video
import noteelus.composeapp.generated.resources.gallery_badge_gif
import noteelus.composeapp.generated.resources.gallery_clear_search
import noteelus.composeapp.generated.resources.gallery_confirm
import noteelus.composeapp.generated.resources.gallery_confirm_none
import noteelus.composeapp.generated.resources.gallery_decimal_separator
import noteelus.composeapp.generated.resources.gallery_empty_text
import noteelus.composeapp.generated.resources.gallery_empty_text_sealed
import noteelus.composeapp.generated.resources.gallery_empty_title
import noteelus.composeapp.generated.resources.gallery_empty_title_sealed
import noteelus.composeapp.generated.resources.gallery_filter_all
import noteelus.composeapp.generated.resources.gallery_filter_others
import noteelus.composeapp.generated.resources.gallery_filter_pictures
import noteelus.composeapp.generated.resources.gallery_filter_sounds
import noteelus.composeapp.generated.resources.gallery_filter_videos
import noteelus.composeapp.generated.resources.gallery_no_match
import noteelus.composeapp.generated.resources.gallery_search
import noteelus.composeapp.generated.resources.gallery_size_bytes
import noteelus.composeapp.generated.resources.gallery_size_gb
import noteelus.composeapp.generated.resources.gallery_size_kb
import noteelus.composeapp.generated.resources.gallery_size_mb
import noteelus.composeapp.generated.resources.gallery_subtitle
import noteelus.composeapp.generated.resources.gallery_subtitle_sealed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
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
import noteelus.composeapp.generated.resources.gallery_notes

// The gallery of « Utiliser d'anciens fichiers » (docs/design/files-gallery.md): the second step of
// « Joindre des fichiers », in its place, larger. The files the notes of this device name already,
// the most recently added first. One or several are chosen and written into the note with no copy.
// Esc and Back go back to the first step, Annuler and a click beside close both. Nothing of it is
// composed until asked, and what it holds goes with it

// How the gallery's files show (drawn again on 14 November, docs/design/files-gallery/redesign):
// - Mosaic: the pictures at their own proportions, in rows that fill the width, nothing written at
//   rest; a file's words come over it under the pointer, under the keys and once it is chosen
// - Grid: a calm grid of thumbnails of one size, under each its words and a quiet line of facts
enum class GalleryLook { Mosaic, Grid }

// The look shown, while the owner chooses between the two
internal var filesGalleryLook = GalleryLook.Mosaic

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
) {
    var side by mutableStateOf<GallerySide?>(null)
        private set
    var isLoaded by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var filter by mutableStateOf(initialFilter)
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

    val files: List<GalleryFile> get() = side?.files.orEmpty()

    // The chips: All, then each kind there with its count; none when one kind alone is there
    fun filters(): List<Pair<GalleryFilter, Int>> {
        val counts = GalleryFilter.entries.drop(1).map { filter -> filter to files.count { filter.takes(it.kind) } }.filter { it.second > 0 }
        return if (counts.size < 2) emptyList() else listOf(GalleryFilter.All to files.size) + counts
    }

    // What shows: the filter's kinds whose name, legend, description or extension holds the search
    fun shown(): List<GalleryFile> {
        val typed = query.trim()
        return files.filter { file ->
            filter.takes(file.kind) && (typed.isEmpty() || file.name?.contains(typed, ignoreCase = true) == true ||
                file.description?.contains(typed, ignoreCase = true) == true || file.extension.equals(typed, ignoreCase = true) ||
                file.legends.any { it.contains(typed, ignoreCase = true) })
        }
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

    suspend fun posterOf(file: GalleryFile, widthPx: Int): VideoPoster? {
        if (file.isSealed) return null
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

    // The dialog went: nothing of what it listed stays
    fun forget() {
        side = null
        chosen.clear()
        posters.clear()
        ratios.clear()
        query = ""
    }
}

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
    look: GalleryLook = filesGalleryLook,
    // A computer's keys work at once; a phone's keyboard stays down until the search is touched
    takesKeysAtOnce: Boolean = remember { platformIsDesktop() },
) {
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(state) { if (!state.open()) close() }
    DisposableEffect(state) { onDispose { state.forget() } }

    // On Android the keyboard covers the dialog's bottom: the gallery keeps to the room left between
    // the bars and the keyboard, as the app's dialog box does
    val density = LocalDensity.current
    var roomLeft by remember { mutableStateOf(Dp.Infinity) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().onSizeChanged { roomLeft = with(density) { it.height.toDp() } })

    val configuration = LocalAppConfiguration.current
    val isNarrow = configuration.screenWidthInDp < NARROW
    val width = if (isNarrow) configuration.screenWidthInDp - 16.dp else min(configuration.screenWidthInDp * 0.92f, 900.dp)
    val height = if (isNarrow) min(configuration.screenHeightInDp, roomLeft) - 16.dp
        else min(min(configuration.screenHeightInDp * 0.9f, roomLeft - 24.dp), 780.dp)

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
                // A click beside the card closes both steps, as beside the first
                .pointerInput(Unit) { detectTapGestures { at -> if (!card.contains(at)) close() } },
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
                GalleryContent(state, isNarrow, look, takesKeysAtOnce, onBack, onClose, onAdd, onNewFiles, areFilesOver)
            }
        }
    }
}

private val NARROW = 600.dp

// Where the grid's files fade out above the bottom's hairline; that much stays free under the last row
private val FADE = 18.dp
private val MIN_HEIGHT = 260.dp

// The card: its header, the search and the kinds, the files from one edge to the other, and under a
// hairline that runs the card's whole width the description and the two buttons. Every block keeps
// the same margin (side), so that the title, the search, the first file and the description start
// on one line
@Composable
private fun GalleryContent(
    state: NoteFilesGalleryState,
    isNarrow: Boolean,
    look: GalleryLook,
    takesKeysAtOnce: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onAdd: (List<GalleryFile>) -> Unit,
    onNewFiles: () -> Unit,
    areFilesOver: Boolean,
) {
    val gridFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    var isSearching by remember { mutableStateOf(false) }
    if (takesKeysAtOnce) LaunchedEffect(state.isLoaded) { if (state.isLoaded) runCatching { gridFocus.requestFocus() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Short of room while searching on a phone, the keyboard up: the grid keeps the room
        val isTight = isSearching && maxHeight < 480.dp
        val side = if (isNarrow) 16.dp else 24.dp
        val showsCounts = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            GalleryHeader(state, onBack, showsSubtitle = !isTight, side = side, isNarrow = isNarrow)
            val filters = remember(state.side) { state.filters() }
            val search: @Composable (Modifier) -> Unit = { modifier ->
                GallerySearch(state, searchFocus, modifier, onSearching = { isSearching = it }, toTheGrid = { runCatching { gridFocus.requestFocus() } })
            }
            if (state.files.isNotEmpty()) {
                if (isNarrow) {
                    search(Modifier.fillMaxWidth().padding(start = side, end = side, top = 10.dp))
                    if (filters.isNotEmpty() && !isTight) GalleryFilters(state, filters, Modifier.fillMaxWidth().padding(start = side, end = side, top = 8.dp), showsCounts = false, fills = true)
                } else Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 12.dp)) { search(Modifier.widthIn(max = 320.dp).fillMaxWidth()) }
                    if (filters.isNotEmpty()) GalleryFilters(state, filters, Modifier, showsCounts = showsCounts, fills = false)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = if (isNarrow) 10.dp else 14.dp)) {
                val shown by remember(state) { derivedStateOf { state.shown() } }
                when {
                    !state.isLoaded -> Unit
                    state.files.isEmpty() -> GalleryEmpty(state.side, onNewFiles)
                    shown.isEmpty() -> GalleryNoMatch(state)
                    look == GalleryLook.Mosaic -> MosaicFiles(state, shown, isNarrow, side, gridFocus, searchFocus, onAdd)
                    else -> GridFiles(state, shown, isNarrow, side, gridFocus, searchFocus, onAdd)
                }
                if (look == GalleryLook.Grid && state.isLoaded && shown.isNotEmpty()) Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(FADE)
                        .background(Brush.verticalGradient(listOf(Notee.colors.dialogBg.copy(alpha = 0f), Notee.colors.dialogBg)))
                )
                if (areFilesOver) GalleryDropOver(side)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Notee.colors.dividerSoft))
            GalleryBottom(state, isNarrow, side, showsLegend = !isTight, hasFiles = !state.isLoaded || state.files.isNotEmpty(), onAdd, onClose)
        }
    }
}

// ---- THE HEADER ----

@Composable
private fun GalleryHeader(state: NoteFilesGalleryState, onBack: () -> Unit, showsSubtitle: Boolean, side: Dp, isNarrow: Boolean) {
    // The arrow's own box hangs into the margin, so that its drawing starts where the search does
    Row(Modifier.fillMaxWidth().padding(start = side - 11.dp, end = side, top = if (isNarrow) 10.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val interaction = remember { MutableInteractionSource() }
        val isHovered by interaction.collectIsHoveredAsState()
        Box(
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
        Column(Modifier.weight(1f).padding(start = 5.dp)) {
            Text(
                text = stringResource(Res.string.dialog_box_confirm_add_old_files),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = words(if (isNarrow) 18.sp else 20.sp, FontWeight.Bold, Notee.colors.textDefault, if (isNarrow) 22.sp else 24.sp),
            )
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
                    },
                    // The border's sentence whole, on two lines at a phone's width
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = quiet(13.sp),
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
private val CONTROL = 40.dp

// A field of one line, lower than the app's outlined fields, in the inset's grey inside a hairline:
// the search and the description of the gallery. Its label is its placeholder, and what a screen
// reader says of it
@Composable
private fun CompactField(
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
private fun rememberTap(state: NoteFilesGalleryState, gridFocus: FocusRequester, onAdd: (List<GalleryFile>) -> Unit): (Int, GalleryFile) -> Unit {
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
            if (last != null && last.first == file.storedName && last.second.elapsedNow() < DOUBLE_TAP) {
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

// What a tile says to a screen reader: « plage.png, image, utilisé dans 2 notes »
@Composable
private fun spokenOf(file: GalleryFile): String =
    pluralStringResource(Res.plurals.a11y_gallery_file, file.noteCount, nameOf(file), stringResource(kindWordOf(file.kind)), file.noteCount)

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
// some files' proportions are still being read (isComplete false), a last row short of files waits
internal fun mosaicRows(ratios: List<Float>, width: Float, target: Float, gap: Float, isComplete: Boolean = true): List<MosaicRow> {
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
            val without = heightOf(sum - ratios[end - 1], end - first - 1)
            if (without / target < target / heightOf(sum, end - first)) sum -= ratios[--end]
        }
        val height = heightOf(sum, end - first)
        val isFull = end < ratios.size || height <= target * 1.15f
        if (!isFull && !isComplete) break
        rows += MosaicRow(first, ratios.subList(first, end), if (isFull) height else target, isFull)
        first = end
    }
    return rows
}

// The proportions a file takes in the mosaic: a picture's own, between a tall strip and a panorama; a
// video's screen; a square card for a sound or any other file. null while a picture's are not read yet
private fun NoteFilesGalleryState.mosaicRatioOf(file: GalleryFile, isNarrow: Boolean): Float? = when (file.kind) {
    GalleryKind.Picture, GalleryKind.Gif -> ratios[file.storedName]?.coerceIn(0.62f, if (isNarrow) 1.9f else 2.4f)
    GalleryKind.Video -> 16f / 9f
    GalleryKind.Sound, GalleryKind.Other -> if (isNarrow) 1.35f else 1f
}

private const val RATIOS_AT_A_TIME = 4
private const val RATIO_PROBE = 96

// Reads the proportions of the gallery's pictures, in their order, four at a time: each decoded
// small by Coil, which opens a sealed one in memory as the pane does, and kept out of its cache
@Composable
private fun MosaicRatios(state: NoteFilesGalleryState) {
    val context = LocalPlatformContext.current
    LaunchedEffect(state, state.side) {
        val pictures = state.files.filter { (it.kind == GalleryKind.Picture || it.kind == GalleryKind.Gif) && it.storedName !in state.ratios }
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
    side: Dp,
    gridFocus: FocusRequester,
    searchFocus: FocusRequester,
    onAdd: (List<GalleryFile>) -> Unit,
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
        val rows = remember(ratios, widthPx, targetPx, gapPx) {
            mosaicRows(ratios, widthPx.toFloat(), targetPx, gapPx.toFloat(), isComplete = ratios.size == shown.size)
        }
        val placed = rows.lastOrNull()?.let { it.last + 1 } ?: 0
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        var hasFocus by remember { mutableStateOf(false) }
        val tap = rememberTap(state, gridFocus, onAdd)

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
                        MosaicTile(
                            file = file,
                            state = state,
                            width = with(density) { tilePx.toDp() },
                            height = with(density) { heightPx.toDp() },
                            isChosen = file.storedName in state.chosen,
                            isCurrent = hasFocus && state.areKeysUsed && index == state.current,
                            isNarrow = isNarrow,
                            onTap = { tap(index, file) },
                        )
                    }
                }
            }
        }
    }
}

private val MOSAIC_GAP = 4.dp

// A file of the mosaic: the picture alone at rest. Under the pointer, under the keys and once chosen,
// its words come over its bottom; chosen, it draws back inside a frame of the accent
@Composable
private fun MosaicTile(
    file: GalleryFile,
    state: NoteFilesGalleryState,
    width: Dp,
    height: Dp,
    isChosen: Boolean,
    isCurrent: Boolean,
    isNarrow: Boolean,
    onTap: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val spoken = spokenOf(file)
    val shape = RoundedCornerShape(CornerShapeMinSize)
    val inset by animateDpAsState(if (isChosen) 6.dp else 0.dp, tween(durationMillis = 140))
    val accent = Notee.colors.accent
    val isACard = file.kind == GalleryKind.Sound || file.kind == GalleryKind.Other
    val saysItsWords = isHovered || isCurrent || isChosen
    Box(
        modifier = Modifier.size(width, height)
            .focusProperties { canFocus = false }
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .clip(shape)
            .background(if (isChosen) accent.copy(alpha = 0.2f).compositeOver(Notee.colors.dialogBg) else Color.Transparent)
            .toggleable(value = isChosen, interactionSource = interaction, indication = null, role = Role.Checkbox, onValueChange = { onTap() })
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(if (inset > 0.dp) 2.dp else 0.dp))) {
            when (file.kind) {
                GalleryKind.Picture, GalleryKind.Gif -> PictureThumbnail(file, showsBadges = !saysItsWords)
                GalleryKind.Video -> VideoThumbnail(file, state, showsBadges = !saysItsWords, showsPlay = !saysItsWords || height >= 120.dp)
                else -> FileCard(file, isNarrow = isNarrow, isLit = isHovered && !isChosen)
            }
            if (saysItsWords && !isACard) MosaicWords(file, isWide = width - inset * 2 >= 150.dp)
        }
        // Its edge: the keys' ring, else the accent's frame, else the hairline of a picture
        when {
            isCurrent -> Box(Modifier.fillMaxSize().border(2.dp, Notee.colors.focus, shape).padding(2.dp).border(1.dp, Notee.colors.dialogBg, RoundedCornerShape(2.dp)))
            isChosen -> Box(Modifier.fillMaxSize().border(2.dp, accent, shape))
            else -> Box(Modifier.fillMaxSize().border(1.dp, edge(), shape))
        }
        CheckBadge(isChosen = isChosen, isShown = isChosen || isHovered, Modifier.align(Alignment.TopEnd).padding(7.dp))
    }
}

// The words of a file of the mosaic, over the bottom of its picture: what it is called, and where
// there is room its facts
@Composable
private fun MosaicWords(file: GalleryFile, isWide: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.7f))))
                .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 6.dp)
        ) {
            Text(text = titleOf(file), maxLines = 2, overflow = TextOverflow.Ellipsis, style = words(12.sp, FontWeight.Medium, Color.White, 15.sp))
            if (isWide) Text(text = factsOf(file), maxLines = 1, overflow = TextOverflow.Ellipsis, style = words(10.5.sp, FontWeight.Normal, Color.White.copy(alpha = 0.82f), 13.sp))
        }
    }
}

// A sound or any other file in the mosaic: a card of the inset's grey, its mark, what it is called, its facts
@Composable
private fun FileCard(file: GalleryFile, isNarrow: Boolean, isLit: Boolean) {
    val base = Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg)
    Column(
        modifier = Modifier.fillMaxSize().background(if (isLit) Notee.colors.menuLit.compositeOver(base) else base).padding(horizontal = 8.dp),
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
            text = factsOf(file, withNotes = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = quiet(10.5.sp),
        )
    }
}

// ---- THE GRID ----

@Composable
private fun GridFiles(
    state: NoteFilesGalleryState,
    shown: List<GalleryFile>,
    isNarrow: Boolean,
    side: Dp,
    gridFocus: FocusRequester,
    searchFocus: FocusRequester,
    onAdd: (List<GalleryFile>) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A cell holds its thumbnail inside a margin of its own (GRID_CELL), where its wash and the
        // keys' ring show: the cells start that much into the card's margin, the thumbnails on its line
        val room = maxWidth - (side - GRID_CELL) * 2
        val columns = max(2, ((room + GRID_GAP) / ((if (isNarrow) 150.dp else 160.dp) + GRID_GAP)).toInt())
        val gridState = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        var hasFocus by remember { mutableStateOf(false) }
        val tap = rememberTap(state, gridFocus, onAdd)

        fun moveTo(index: Int) {
            val at = index.coerceIn(0, shown.lastIndex)
            state.current = at
            scope.launch {
                val visible = gridState.layoutInfo.visibleItemsInfo
                val whole = visible.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= gridState.layoutInfo.viewportEndOffset }
                if (whole.none { it.index == at }) gridState.animateScrollToItem(at)
            }
        }

        fun onKey(key: Key): Boolean {
            if (shown.isEmpty()) return false
            val at = state.current.coerceIn(0, shown.lastIndex)
            when (key) {
                Key.DirectionRight -> moveTo(at + 1)
                Key.DirectionLeft -> moveTo(at - 1)
                Key.DirectionDown -> moveTo(at + columns)
                Key.DirectionUp -> if (at - columns < 0) runCatching { searchFocus.requestFocus() } else moveTo(at - columns)
                else -> return state.keyOn(key, shown[at], onAdd)
            }
            return true
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize()
                .focusRequester(gridFocus)
                .onFocusChanged { hasFocus = it.isFocused }
                .onKeyEvent { event -> event.type == KeyEventType.KeyDown && onKey(event.key).also { if (it) state.areKeysUsed = true } }
                .focusable(),
            horizontalArrangement = Arrangement.spacedBy(GRID_GAP),
            verticalArrangement = Arrangement.spacedBy(GRID_GAP),
            contentPadding = PaddingValues(top = 0.dp, bottom = FADE, start = side - GRID_CELL, end = side - GRID_CELL),
        ) {
            itemsIndexed(shown, key = { _, file -> file.storedName }) { index, file ->
                GridTile(
                    file = file,
                    state = state,
                    isChosen = file.storedName in state.chosen,
                    isCurrent = hasFocus && state.areKeysUsed && index == state.current,
                    onTap = { tap(index, file) },
                )
            }
        }
    }
}

private val GRID_CELL = 6.dp
private val GRID_GAP = 4.dp

// A file of the grid: its thumbnail, what it is called, and quietly its facts. Under the pointer the
// whole cell is lit; chosen, it takes a wash of the accent, its thumbnail the accent's frame and a
// tick; the keys' file has a ring around its cell
@Composable
private fun GridTile(
    file: GalleryFile,
    state: NoteFilesGalleryState,
    isChosen: Boolean,
    isCurrent: Boolean,
    onTap: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val spoken = spokenOf(file)
    val accent = Notee.colors.accent
    val cell = RoundedCornerShape(CornerShapeInSize)
    val thumbnail = RoundedCornerShape(CornerShapeMinSize)
    val wash by animateColorAsState(
        when {
            isChosen -> accent.copy(alpha = if (Notee.colors.isDark) 0.16f else 0.11f)
            isHovered -> Notee.colors.menuLit
            else -> Color.Transparent
        },
        tween(durationMillis = 120),
    )
    Column(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .clip(cell)
            .background(wash)
            .border(2.dp, if (isCurrent) Notee.colors.focus else Color.Transparent, cell)
            .toggleable(value = isChosen, interactionSource = interaction, indication = null, role = Role.Checkbox, onValueChange = { onTap() })
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(GRID_CELL),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
            Box(Modifier.fillMaxSize().clip(thumbnail)) {
                when (file.kind) {
                    GalleryKind.Picture, GalleryKind.Gif -> PictureThumbnail(file, showsBadges = true)
                    GalleryKind.Video -> VideoThumbnail(file, state, showsBadges = true)
                    else -> Box(Modifier.fillMaxSize().background(Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg)), contentAlignment = Alignment.Center) { KindMark(file, 52.dp) }
                }
            }
            Box(Modifier.fillMaxSize().border(if (isChosen) 2.dp else 1.dp, if (isChosen) accent else edge(), thumbnail))
            CheckBadge(isChosen = isChosen, isShown = isChosen || isHovered, Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        val hasWords = file.caption != null || file.name != null
        val twoLines = with(LocalDensity.current) { 34.sp.toDp() }
        var isTitleOnTwoLines by remember(file.storedName) { mutableStateOf(false) }
        Text(
            modifier = Modifier.padding(top = 8.dp, start = 1.dp, end = 1.dp),
            text = titleOf(file),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { isTitleOnTwoLines = it.lineCount > 1 },
            style = words(13.sp, if (hasWords) FontWeight.Medium else FontWeight.Normal, if (hasWords) Notee.colors.textDefault else Notee.colors.textFaded, 17.sp),
        )
        Text(
            modifier = Modifier.padding(top = 1.dp, start = 1.dp, end = 1.dp, bottom = 2.dp),
            text = factsOf(file),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = quiet(11.5.sp),
        )
        // What a second line of words would have taken
        if (!isTitleOnTwoLines) Spacer(Modifier.height(twoLines / 2))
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
private fun PictureThumbnail(file: GalleryFile, showsBadges: Boolean) {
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
        if (file.kind == GalleryKind.Gif && showsBadges) Badge(stringResource(Res.string.gallery_badge_gif), Modifier.align(Alignment.BottomStart))
    }
}

// A video's first picture as the pane reads it, a play mark, its length
@Composable
private fun VideoThumbnail(file: GalleryFile, state: NoteFilesGalleryState, showsBadges: Boolean, showsPlay: Boolean = true) {
    // A video with no poster (a sealed one, or one the device cannot read) keeps a dark slate
    // that stands out of the dark theme's card too
    BoxWithConstraints(Modifier.fillMaxSize().background(if (Notee.colors.isDark) VIDEO_BACKDROP_ON_DARK else VIDEO_BACKDROP)) {
        val widthPx = constraints.maxWidth
        var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
        if (!file.isSealed) LaunchedEffect(file.path) { poster = state.posterOf(file, widthPx) }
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
        poster?.durationMillis?.takeIf { it > 0 && showsBadges }?.let { Badge(noteeTimeOf(it), Modifier.align(Alignment.BottomEnd)) }
    }
}

private val VIDEO_BACKDROP = Color(0xFF26282D)
private val VIDEO_BACKDROP_ON_DARK = Color(0xFF40444D)

// The mark of a file that has no picture: a sound, a disc in a wash of the accent with a note of
// music; any other file, a sheet of paper with its icon (a PDF's own)
@Composable
private fun KindMark(file: GalleryFile, height: Dp) {
    if (file.kind == GalleryKind.Sound) Box(Modifier.size(height).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(imageVector = MusicIcon, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(height * 0.5f))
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
private fun Badge(text: String, modifier: Modifier) {
    Text(
        modifier = modifier.padding(6.dp).clip(RoundedCornerShape(CornerShapeMinSize)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 1.dp),
        text = text,
        maxLines = 1,
        style = words(10.sp, FontWeight.SemiBold, Color.White, 13.sp),
    )
}

// ---- WHEN THERE IS NOTHING TO SHOW ----

// No note names a file yet: what the gallery is for, and the way to the first one
@Composable
private fun GalleryEmpty(side: GallerySide?, onNewFiles: () -> Unit) {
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
            text = stringResource(if (sealed != null) Res.string.gallery_empty_text_sealed else Res.string.gallery_empty_text),
            textAlign = TextAlign.Center,
            style = quiet(14.sp).copy(lineHeight = 21.sp),
        )
        Button(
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

// The search finds nothing: said, with the way back
@Composable
private fun GalleryNoMatch(state: NoteFilesGalleryState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = NoteeIconPack.SearchOff, contentDescription = null, tint = Notee.colors.textHint, modifier = Modifier.size(32.dp))
        Text(
            modifier = Modifier.padding(top = 14.dp).widthIn(max = 420.dp),
            text = stringResource(Res.string.gallery_no_match, state.query.trim()),
            textAlign = TextAlign.Center,
            style = words(15.sp, FontWeight.Medium, Notee.colors.textDefault, 20.sp),
        )
        TextButton(
            modifier = Modifier.padding(top = 6.dp).pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            onClick = {
                state.query = ""
                state.filter = GalleryFilter.All
            },
        ) {
            Text(text = stringResource(Res.string.gallery_clear_search), color = Notee.colors.accent)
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
private fun titleOf(file: GalleryFile): String = file.caption ?: nameOf(file)

// The quiet line of a file: JPG · 1,2 Mo · 3 notes
@Composable
private fun factsOf(file: GalleryFile, withNotes: Boolean = true): String = listOfNotNull(
    file.extension.uppercase().takeIf { it.isNotEmpty() },
    file.size?.let { sizeText(it) },
    if (withNotes) pluralStringResource(Res.plurals.gallery_notes, file.noteCount, file.noteCount) else null,
).joinToString(" · ")

@Composable
private fun words(size: TextUnit, weight: FontWeight, color: Color, lineHeight: TextUnit = size * 1.3f) =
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
private fun sizeText(bytes: Long): String {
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
private fun quiet(size: TextUnit) =
    NoteeStyle().copy(fontSize = size, lineHeight = size * 1.3f, fontWeight = FontWeight.Normal, color = Notee.colors.textFaded)

// A note of music, drawn in lines as the app's icons are (Tabler's)
private val MusicIcon: ImageVector by lazy {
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
