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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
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
import noteelus.composeapp.generated.resources.gallery_in_notes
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

// The gallery of « Utiliser d'anciens fichiers » (docs/design/files-gallery.md): the second step of
// « Joindre des fichiers », in its place, larger. The files the notes of this device name already,
// the most recently added first: pictures, gifs (still) and videos (their poster, a play mark) as
// thumbnails, sounds and any other file as a card; under each its name and in how many notes it is
// used. One or several are chosen and written into the note with no copy. Esc and Back go back to
// the first step, Annuler and a click beside close both. Nothing of it is composed until asked, and
// what it holds goes with it

// How the gallery's files show: thumbnails with their names under them (the one built), or a
// tighter mosaic whose names show under the pointer (the alternative drawn for the owner)
enum class GalleryLook { Cards, Mosaic }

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
    look: GalleryLook = GalleryLook.Cards,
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
private val MIN_HEIGHT = 260.dp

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
        val padding = if (isNarrow) 12.dp else 20.dp
        Column(Modifier.fillMaxSize().padding(start = padding, end = padding, top = if (isNarrow) 8.dp else 14.dp, bottom = padding)) {
            GalleryHeader(state, onBack, showsSubtitle = !isTight)
            val filters = remember(state.side) { state.filters() }
            val search: @Composable (Modifier) -> Unit = { modifier ->
                GallerySearch(state, searchFocus, modifier, onSearching = { isSearching = it }, toTheGrid = { runCatching { gridFocus.requestFocus() } })
            }
            if (state.files.isNotEmpty()) {
                if (isNarrow) {
                    search(Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (filters.isNotEmpty() && !isTight) GalleryFilters(state, filters, Modifier.fillMaxWidth().padding(top = 8.dp), showsCounts = false)
                } else Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    search(Modifier.weight(1f).widthIn(max = 360.dp))
                    if (filters.isNotEmpty()) GalleryFilters(state, filters, Modifier.padding(start = 16.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = if (isNarrow) 10.dp else 14.dp)) {
                val shown by remember(state) { derivedStateOf { state.shown() } }
                when {
                    !state.isLoaded -> Unit
                    state.files.isEmpty() -> GalleryEmpty(state.side, onNewFiles)
                    shown.isEmpty() -> GalleryNoMatch(state)
                    else -> GalleryGrid(state, shown, look, isNarrow, gridFocus, searchFocus, onAdd)
                }
                if (areFilesOver) GalleryDropOver()
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Notee.colors.dividerSoft))
            GalleryBottom(state, isNarrow, showsLegend = !isTight, hasFiles = !state.isLoaded || state.files.isNotEmpty(), onAdd, onClose)
        }
    }
}

// ---- THE HEADER ----

@Composable
private fun GalleryHeader(state: NoteFilesGalleryState, onBack: () -> Unit, showsSubtitle: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp).pointerHoverIcon(PointerIcon.Hand)) {
            Icon(
                imageVector = ActionbarIconPack.ArrowLeft,
                contentDescription = stringResource(Res.string.a11y_gallery_back),
                tint = Notee.colors.icon,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text(
                text = stringResource(Res.string.dialog_box_confirm_add_old_files),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = Notee.colors.textDefault),
            )
            val side = state.side
            if (showsSubtitle && side != null && (side is GallerySide.Sealed || side.files.isNotEmpty())) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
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
        if (state.query.isNotEmpty()) IconButton(onClick = { state.query = "" }, modifier = Modifier.size(32.dp).pointerHoverIcon(PointerIcon.Hand)) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = stringResource(Res.string.a11y_gallery_clear_search),
                tint = Notee.colors.icon,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

// A field of one line, lower than the app's outlined fields, in the inset's grey: the search and the
// description of the gallery. Its label is its placeholder, and what a screen reader says of it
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
    val border by animateColorAsState(if (isFocused) Notee.colors.focus else Color.Transparent, tween(durationMillis = 120))
    Row(
        modifier = modifier.height(40.dp).clip(shape).background(Notee.colors.insetBg).border(1.5.dp, border, shape).padding(start = 11.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Notee.colors.textHint, modifier = Modifier.size(17.dp))
        Box(Modifier.weight(1f).padding(start = 9.dp, end = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textHint))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textDefault),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = fieldModifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        trailing()
    }
}

@Composable
private fun GalleryFilters(state: NoteFilesGalleryState, filters: List<Pair<GalleryFilter, Int>>, modifier: Modifier, showsCounts: Boolean = true) {
    // At a phone's width, without the counts and a little tighter, so that the five fit in 360 dp
    val padding = if (showsCounts) 12.dp else 9.dp
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(if (showsCounts) 6.dp else 5.dp)) {
        filters.forEach { (filter, count) ->
            val isSelected = state.filter == filter
            val background by animateColorAsState(if (isSelected) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.insetBg, tween(durationMillis = 120))
            Row(
                modifier = Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(background)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .selectable(selected = isSelected, role = Role.Tab) {
                        state.filter = filter
                        state.current = 0
                    }
                    .padding(horizontal = padding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(labelOf(filter)),
                    maxLines = 1,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium, color = if (isSelected) Notee.colors.accent else Notee.colors.textDefault),
                )
                if (showsCounts) Text(
                    modifier = Modifier.padding(start = 6.dp),
                    text = count.toString(),
                    maxLines = 1,
                    style = quiet(12.sp).copy(color = if (isSelected) Notee.colors.accent.copy(alpha = 0.8f) else Notee.colors.textFaded),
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

// ---- THE GRID ----

@Composable
private fun GalleryGrid(
    state: NoteFilesGalleryState,
    shown: List<GalleryFile>,
    look: GalleryLook,
    isNarrow: Boolean,
    gridFocus: FocusRequester,
    searchFocus: FocusRequester,
    onAdd: (List<GalleryFile>) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = if (look == GalleryLook.Mosaic) 3.dp else if (isNarrow) 8.dp else 12.dp
        val minTile = if (look == GalleryLook.Mosaic) (if (isNarrow) 84.dp else 104.dp) else if (isNarrow) 96.dp else 124.dp
        val columns = max(2, ((maxWidth + gap) / (minTile + gap)).toInt())
        val gridState = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        var hasFocus by remember { mutableStateOf(false) }
        val isDesktop = remember { platformIsDesktop() }
        var lastTap by remember { mutableStateOf<Pair<String, TimeSource.Monotonic.ValueTimeMark>?>(null) }
        val currentShown by rememberUpdatedState(shown)

        fun moveTo(index: Int) {
            val at = index.coerceIn(0, currentShown.lastIndex)
            state.current = at
            scope.launch {
                val visible = gridState.layoutInfo.visibleItemsInfo
                val whole = visible.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= gridState.layoutInfo.viewportEndOffset }
                if (whole.none { it.index == at }) gridState.animateScrollToItem(at)
            }
        }

        fun onKey(key: Key): Boolean {
            val files = currentShown
            if (files.isEmpty()) return false
            val at = state.current.coerceIn(0, files.lastIndex)
            when (key) {
                Key.DirectionRight -> moveTo(at + 1)
                Key.DirectionLeft -> moveTo(at - 1)
                Key.DirectionDown -> moveTo(at + columns)
                Key.DirectionUp -> if (at - columns < 0) runCatching { searchFocus.requestFocus() } else moveTo(at - columns)
                Key.Spacebar -> state.toggle(files[at])
                Key.Enter, Key.NumPadEnter -> {
                    if (state.chosen.isEmpty()) state.choose(files[at])
                    onAdd(state.chosenFiles())
                }
                else -> return false
            }
            return true
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize()
                .focusRequester(gridFocus)
                .onFocusChanged { hasFocus = it.isFocused }
                .onKeyEvent { event -> event.type == KeyEventType.KeyDown && onKey(event.key) }
                .focusable(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(if (look == GalleryLook.Mosaic) gap else if (isNarrow) 12.dp else 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp, start = 3.dp, end = 3.dp),
        ) {
            itemsIndexed(shown, key = { _, file -> file.storedName }) { index, file ->
                GalleryTile(
                    file = file,
                    state = state,
                    isChosen = file.storedName in state.chosen,
                    isCurrent = hasFocus && index == state.current,
                    hasAChoice = state.chosen.isNotEmpty(),
                    look = look,
                    onTap = {
                        state.current = index
                        // The keys go on from the file clicked
                        if (isDesktop) runCatching { gridFocus.requestFocus() }
                        val now = TimeSource.Monotonic.markNow()
                        val last = lastTap
                        lastTap = file.storedName to now
                        // A second tap on it adds it at once, with those chosen before
                        if (last != null && last.first == file.storedName && last.second.elapsedNow() < DOUBLE_TAP) {
                            lastTap = null
                            state.choose(file)
                            onAdd(state.chosenFiles())
                        } else state.toggle(file)
                    },
                )
            }
        }
    }
}

@Composable
private fun GalleryTile(
    file: GalleryFile,
    state: NoteFilesGalleryState,
    isChosen: Boolean,
    isCurrent: Boolean,
    hasAChoice: Boolean,
    look: GalleryLook,
    onTap: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val name = nameOf(file)
    val description = pluralStringResource(Res.plurals.a11y_gallery_file, file.noteCount, name, stringResource(kindWordOf(file.kind)), file.noteCount)
    val isMosaic = look == GalleryLook.Mosaic
    val corner = if (isMosaic) 4.dp else 10.dp
    // Chosen, the thumbnail draws back inside a frame of the accent
    val inset by animateDpAsState(if (isChosen && !isMosaic) 5.dp else 0.dp, tween(durationMillis = 140))
    val accent = Notee.colors.accent
    val focusRing = Notee.colors.focus
    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .semantics(mergeDescendants = true) { contentDescription = description }
            .toggleable(value = isChosen, interactionSource = interaction, indication = null, role = Role.Checkbox, onValueChange = { onTap() })
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                // The keys' file: a ring around it
                .drawBehind {
                    if (isCurrent) {
                        val out = with(density) { (if (isMosaic) 1.5.dp else 3.dp).toPx() }
                        val stroke = with(density) { 2.dp.toPx() }
                        val radius = with(density) { (corner + 3.dp).toPx() }
                        drawRoundRect(focusRing, topLeft = Offset(-out, -out), size = Size(size.width + 2 * out, size.height + 2 * out), cornerRadius = CornerRadius(radius), style = Stroke(stroke))
                    }
                }
                .clip(RoundedCornerShape(corner))
                .background(if (isChosen) accent.copy(alpha = 0.16f) else Color.Transparent)
                .border(if (isChosen) 2.dp else 0.dp, if (isChosen) accent else Color.Transparent, RoundedCornerShape(corner)),
        ) {
            Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(if (inset > 0.dp) corner - 3.dp else corner))) {
                // In the mosaic, the name over the bottom of a picture takes the place of its badges
                Thumbnail(file, state, nameOnCard = if (isMosaic) name else null, showsBadges = !(isMosaic && (isHovered || isChosen)))
                // Under the pointer, a quiet veil
                if (isHovered && !isChosen) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.06f)))
                if (isMosaic && (isHovered || isChosen) && file.kind != GalleryKind.Sound && file.kind != GalleryKind.Other) MosaicName(name, file)
            }
            CheckBadge(isChosen = isChosen, isShown = isChosen || isHovered || hasAChoice, Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        if (!isMosaic) {
            Text(
                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                text = name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textDefault),
            )
            Text(
                modifier = Modifier.padding(start = 2.dp, end = 2.dp),
                text = pluralStringResource(Res.plurals.gallery_in_notes, file.noteCount, file.noteCount),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = quiet(11.5.sp),
            )
        }
    }
}

// The mosaic's name, over the bottom of its tile, under the pointer or once chosen
@Composable
private fun MosaicName(name: String, file: GalleryFile) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))))
                .padding(start = 7.dp, end = 7.dp, top = 14.dp, bottom = 5.dp)
        ) {
            Text(text = name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = NoteeStyle().copy(fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = Color.White))
            Text(
                text = pluralStringResource(Res.plurals.gallery_in_notes, file.noteCount, file.noteCount),
                maxLines = 1,
                style = NoteeStyle().copy(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.8f)),
            )
        }
    }
}

// The round mark of a tile: the accent and a tick once chosen, an empty ring to say it can be
@Composable
private fun CheckBadge(isChosen: Boolean, isShown: Boolean, modifier: Modifier) {
    if (!isShown) return
    val accent = Notee.colors.accent
    Box(
        modifier = modifier.size(22.dp).clip(CircleShape)
            .background(if (isChosen) accent else Color.Black.copy(alpha = 0.18f))
            .border(1.5.dp, if (isChosen) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.95f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isChosen) Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Notee.colors.onAccent, modifier = Modifier.size(15.dp))
    }
}

// What a tile shows of its file: the pane's own drawing of a picture, decoded at the tile's size by
// Coil and kept in its memory cache; a video's first picture as the pane reads it; a card for the rest
@Composable
private fun Thumbnail(file: GalleryFile, state: NoteFilesGalleryState, nameOnCard: String?, showsBadges: Boolean) {
    when (file.kind) {
        GalleryKind.Picture, GalleryKind.Gif -> PictureThumbnail(file, showsBadges)
        GalleryKind.Video -> VideoThumbnail(file, state, showsBadges)
        GalleryKind.Sound -> FileCard(file, MusicIcon, isSound = true, nameOnCard)
        GalleryKind.Other -> FileCard(file, if (file.extension.equals("pdf", ignoreCase = true)) ActionbarIconPack.FileTypePdf else ActionbarIconPack.FileDescription, isSound = false, nameOnCard)
    }
}

private val PLAIN_LOOK = NoteePictureLook()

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
            modifier = Modifier.align(Alignment.Center).size(26.dp),
        )
        if (file.kind == GalleryKind.Gif && showsBadges) Badge(stringResource(Res.string.gallery_badge_gif), Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun VideoThumbnail(file: GalleryFile, state: NoteFilesGalleryState, showsBadges: Boolean) {
    // A video with no poster (a sealed one, or one the device cannot read) keeps a dark slate
    // that stands out of the dark theme's card too
    BoxWithConstraints(Modifier.fillMaxSize().background(if (Notee.colors.isDark) VIDEO_BACKDROP_ON_DARK else VIDEO_BACKDROP)) {
        val widthPx = constraints.maxWidth
        var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
        if (!file.isSealed) LaunchedEffect(file.path) { poster = state.posterOf(file, widthPx) }
        poster?.picture?.let { picture ->
            Image(bitmap = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        poster?.durationMillis?.takeIf { it > 0 && showsBadges }?.let { Badge(noteeTimeOf(it), Modifier.align(Alignment.BottomEnd)) }
    }
}

private val VIDEO_BACKDROP = Color(0xFF26282D)
private val VIDEO_BACKDROP_ON_DARK = Color(0xFF40444D)

// A sound or another file: its icon, its kind and its size (in the mosaic, its name above them).
// A sound in a wash of the accent
@Composable
private fun FileCard(file: GalleryFile, icon: ImageVector, isSound: Boolean, name: String?) {
    val accent = Notee.colors.accent
    val base = Notee.colors.insetBg.compositeOver(Notee.colors.dialogBg)
    Column(
        modifier = Modifier.fillMaxSize().background(if (isSound) accent.copy(alpha = 0.13f).compositeOver(base) else base).padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = if (isSound) accent else Notee.colors.icon, modifier = Modifier.size(30.dp))
        if (name != null) Text(
            modifier = Modifier.padding(top = 8.dp),
            text = name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = NoteeStyle().copy(fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textDefault),
        )
        Text(
            modifier = Modifier.padding(top = if (name != null) 2.dp else 9.dp),
            text = listOfNotNull(file.extension.uppercase().takeIf { it.isNotEmpty() }, file.size?.let { sizeText(it) }).joinToString(" · "),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = quiet(11.sp).copy(fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier) {
    Text(
        modifier = modifier.padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 1.dp),
        text = text,
        maxLines = 1,
        style = NoteeStyle().copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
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
        Box(Modifier.size(76.dp).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(imageVector = ToolbarIconPack.Polaroid, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(36.dp))
        }
        Text(
            modifier = Modifier.padding(top = 18.dp).widthIn(max = 440.dp),
            text = if (sealed != null) stringResource(Res.string.gallery_empty_title_sealed, sealed.container.name) else stringResource(Res.string.gallery_empty_title),
            textAlign = TextAlign.Center,
            style = NoteeStyle().copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textDefault),
        )
        Text(
            modifier = Modifier.padding(top = 8.dp).widthIn(max = 440.dp),
            text = stringResource(if (sealed != null) Res.string.gallery_empty_text_sealed else Res.string.gallery_empty_text),
            textAlign = TextAlign.Center,
            style = quiet(14.sp).copy(lineHeight = 20.sp),
        )
        Button(
            modifier = Modifier.padding(top = 20.dp).heightIn(min = 44.dp).pointerHoverIcon(PointerIcon.Hand),
            onClick = onNewFiles,
            shape = RoundedCornerShape(CornerShapeInSize),
        ) {
            Text(text = stringResource(Res.string.dialog_box_confirm_add_new_files))
        }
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
        Icon(imageVector = NoteeIconPack.SearchOff, contentDescription = null, tint = Notee.colors.textHint, modifier = Modifier.size(34.dp))
        Text(
            modifier = Modifier.padding(top = 12.dp).widthIn(max = 420.dp),
            text = stringResource(Res.string.gallery_no_match, state.query.trim()),
            textAlign = TextAlign.Center,
            style = NoteeStyle().copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textDefault),
        )
        TextButton(modifier = Modifier.padding(top = 6.dp).pointerHoverIcon(PointerIcon.Hand), onClick = {
            state.query = ""
            state.filter = GalleryFilter.All
        }) {
            Text(text = stringResource(Res.string.gallery_clear_search), color = Notee.colors.accent)
        }
    }
}

// Files from the Finder over the window: the gallery says it takes them, in place of its files
@Composable
private fun GalleryDropOver() {
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.dialogBg.copy(alpha = 0.92f))
            .border(1.5.dp, Notee.colors.accent.copy(alpha = 0.6f), RoundedCornerShape(CornerShapeInSize)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = stringResource(Res.string.dialog_box_text_file_drop), style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent))
    }
}

// ---- THE BOTTOM: THE DESCRIPTION, ANNULER, AJOUTER ----

@Composable
private fun GalleryBottom(
    state: NoteFilesGalleryState,
    isNarrow: Boolean,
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
            colors = ButtonDefaults.buttonColors(disabledContainerColor = Notee.colors.insetBg, disabledContentColor = Notee.colors.textHint),
        ) {
            Text(
                text = if (count == 0) stringResource(Res.string.gallery_confirm_none) else pluralStringResource(Res.plurals.gallery_confirm, count, count),
                maxLines = 1,
            )
        }
    }
    val dismiss: @Composable () -> Unit = {
        TextButton(onClick = onClose, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
            Text(text = stringResource(Res.string.dialog_box_dismiss_button), style = NoteeStyle())
        }
    }
    if (!hasFiles) Row(Modifier.fillMaxWidth().padding(top = if (isNarrow) 10.dp else 14.dp), horizontalArrangement = Arrangement.End) {
        dismiss()
    } else if (isNarrow) Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (showsLegend) LegendField(state, Modifier.fillMaxWidth().padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            dismiss()
            Spacer(Modifier.width(8.dp))
            confirm(Modifier.weight(1f).height(48.dp))
        }
    } else Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { LegendField(state, Modifier.widthIn(max = 420.dp).fillMaxWidth()) }
        Spacer(Modifier.width(16.dp))
        dismiss()
        Spacer(Modifier.width(8.dp))
        confirm(Modifier.height(44.dp).widthIn(min = 200.dp))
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
private fun quiet(size: androidx.compose.ui.unit.TextUnit) =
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
