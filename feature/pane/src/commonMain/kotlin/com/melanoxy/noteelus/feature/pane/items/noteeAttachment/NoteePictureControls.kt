package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import com.melanoxy.noteelus.core.designsystem.utils.LocalDragKeys
import com.melanoxy.noteelus.core.designsystem.utils.RegisterDragEsc
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Size
import com.melanoxy.noteelus.core.designsystem.theme.BigIconSize
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.isNoteeGifName
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_ALIGN
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_ROTATION
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_RATIO
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_RATIO_ORIGINAL
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.resources.composition_picture_ratio_original
import com.melanoxy.noteelus.core.resources.composition_picture_ratio_mosaic
import com.melanoxy.noteelus.core.resources.composition_picture_ratio_frame
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_WIDTH
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.feature.shell.drive.attachmentShareMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignCenter
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlignRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowsDiagonal
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowBarToDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ColumnInsertRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Crop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.TextScan
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RotateClockwise
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.VideoFrame
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Eraser
import androidx.compose.ui.focus.FocusRequester
import com.melanoxy.noteelus.feature.pane.ItemMenuState
import com.melanoxy.noteelus.feature.pane.LocalPaneBlockDragger
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.LocalPaneBlocks
import com.melanoxy.noteelus.feature.pane.PaneBlockDragger
import com.melanoxy.noteelus.feature.pane.PaneGalleryTarget
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.NoteeMosaicArrangement
import com.melanoxy.noteelus.core.designsystem.icons.MagicEraserIcon
import com.melanoxy.noteelus.core.designsystem.icons.ScissorsIcon
import com.melanoxy.noteelus.core.resources.local_ai_edit_image
import com.melanoxy.noteelus.feature.pane.LocalPaneItemInsert
import com.melanoxy.noteelus.feature.pane.LocalPaneItemMenuEntries
import com.melanoxy.noteelus.feature.pane.LocalPaneMenuScope
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.PaneBlocks
import com.melanoxy.noteelus.feature.pane.PaneMenuArea
import com.melanoxy.noteelus.feature.pane.paneDeleteEntry
import com.melanoxy.noteelus.feature.pane.groupedMenuEntries
import com.melanoxy.noteelus.core.designsystem.theme.DefaultElevation
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.TAP_SHOWN_MILLIS
import com.melanoxy.noteelus.core.common.platformIsDesktop
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_large_fullscreen
import com.melanoxy.noteelus.core.resources.composition_menu_choose_preview
import com.melanoxy.noteelus.core.resources.composition_menu_crop
import com.melanoxy.noteelus.core.resources.composition_menu_download
import com.melanoxy.noteelus.core.resources.composition_menu_edit_caption
import com.melanoxy.noteelus.core.resources.image_text_action
import com.melanoxy.noteelus.core.resources.composition_menu_edit_video
import com.melanoxy.noteelus.core.resources.composition_menu_reset
import com.melanoxy.noteelus.core.resources.composition_menu_rotate
import com.melanoxy.noteelus.core.resources.composition_picture_large
import com.melanoxy.noteelus.core.resources.composition_picture_open_large
import com.melanoxy.noteelus.core.resources.composition_picture_medium
import com.melanoxy.noteelus.core.resources.composition_picture_options
import com.melanoxy.noteelus.core.resources.composition_picture_add_beside
import com.melanoxy.noteelus.core.resources.composition_picture_take_out
import com.melanoxy.noteelus.core.resources.composition_menu_frame
import com.melanoxy.noteelus.core.resources.composition_picture_resize
import com.melanoxy.noteelus.core.resources.composition_picture_small
import com.melanoxy.noteelus.core.resources.composition_table_align_center
import com.melanoxy.noteelus.core.resources.composition_table_align_left
import com.melanoxy.noteelus.core.resources.composition_table_align_right
import com.melanoxy.noteelus.core.resources.composition_table_column_align
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

// The three sizes of the pill, as the share of the pane each writes: Grand writes no w at all
private val PILL_SHARES = listOf(0.33f, 0.66f, null)

// The narrowest a grip's drag makes a picture, as w reads it (4.14)
private const val MIN_SHARE = 0.05f

// The controls of the pictures of a gallery, or of a video, in the editable pane: while the pointer
// is over them, or after a tap on a phone, the « ··· » of the picture under it, the pill of the three
// sizes and the grip that sizes it. Size and side are those of sized, the first picture of a gallery
// (4.14). Nothing is written while the grip is held
internal class NoteePictureControls(val isTouch: Boolean) {
    var uiState by mutableStateOf<NoteeAttachmentUiState?>(null)
    var itemKey: String? = null
    // The pane's blocks, whose selected one is the block a finger tapped last
    var blocks: PaneBlocks? = null

    var isHovered by mutableStateOf(false)
    var isPillHovered by mutableStateOf(false)
    var isTapped by mutableStateOf(false)
    var pointed by mutableStateOf(0) // the index of the picture under the pointer, or tapped
    var openMenu by mutableStateOf<Int?>(null)
    var isDragging by mutableStateOf(false)

    // The share of the pane the grip's drag shows, until the note holds what it wrote
    var preview by mutableStateOf<Float?>(null)

    // The pane's width, where the frame of w is measured from, in pixels
    var frame: LayoutCoordinates? = null
    var frameWindowTop by mutableStateOf<Float?>(null)

    // Where the pictures' box is in the frame, which the pill is laid out by
    var picturesBox by mutableStateOf<Rect?>(null)

    // A video's picture, without its bar: its grip is at its corner
    var videoPicture: LayoutCoordinates? = null
    var videoPictureBox by mutableStateOf<Rect?>(null)

    fun updateVideoPicture(coordinates: LayoutCoordinates) {
        videoPicture = coordinates
        val currentFrame = frame?.takeIf { it.isAttached }
        if (currentFrame != null && coordinates.isAttached) {
            videoPictureBox = currentFrame.localBoundingBoxOf(coordinates, clipBounds = false)
        }
    }

    val sized get() = uiState?.files?.firstOrNull()

    // The crop mode of lot 6g-3: the rank of the picture whose whole shows with its frame, and the
    // frame as dragged, until Valider writes it or Annuler drops it
    var cropping by mutableStateOf<Int?>(null)
    var cropDraft by mutableStateOf<NoteePictureCrop?>(null)

    // Opens the crop mode on the picture at index, its frame where its crop is, or the whole picture
    fun startCrop(index: Int) {
        val file = uiState?.files?.getOrNull(index) ?: return
        openMenu = null
        cropDraft = file.look.crop ?: NoteePictureCrop(0f, 0f, 1f, 1f)
        cropping = index
        blocks?.cropped = itemKey
    }

    fun endCrop() {
        cropping = null
        cropDraft = null
        if (blocks?.cropped == itemKey) blocks?.cropped = null
    }

    // Inline video preview frame picker: index of the video currently being picked, and draft timestamp
    var pickingPoster by mutableStateOf<Int?>(null)
    var posterDraftMillis by mutableStateOf(0L)

    fun startPosterPicker(index: Int, initialMillis: Long) {
        if (uiState?.files?.getOrNull(index) == null) return
        openMenu = null
        posterDraftMillis = initialMillis.coerceAtLeast(0L)
        pickingPoster = index
        blocks?.cropped = itemKey
    }

    fun endPosterPicker() {
        pickingPoster = null
        if (blocks?.cropped == itemKey) blocks?.cropped = null
    }

    // The move of a picture: alone, up or down as its block; in a mosaic, from the place reorderFrom
    // to the place reorderTarget, or out of it above (outEdge true) or under it (false)
    var isMoving by mutableStateOf(false)
    var reorderFrom by mutableStateOf<Int?>(null)
    var reorderTarget by mutableStateOf<Int?>(null)
    var outEdge by mutableStateOf<Boolean?>(null)

    // The order the mosaic shows while a picture is dragged in it, kept once dropped until the note
    // holds it (settled), so that the pictures do not slide back for a frame
    var arrangement by mutableStateOf<NoteeMosaicArrangement?>(null)
    var settled: NoteeMosaicArrangement? = null

    // The mosaic's places at rest, in the pictures' box, as it was last laid out
    var slots: List<Rect> = emptyList()

    // This mosaic as a place a picture alone joins, and the mosaic the picture dragged from here
    // would join
    var galleryTarget: PaneGalleryTarget? = null
    var joining: PaneGalleryTarget? = null

    // The rank of the picture framed in its tile (« Cadrer »), until Valider or Annuler, the part
    // of it that shows as it is moved and zoomed, and what the framing began with
    var framing by mutableStateOf<Int?>(null)
    var frameDraft by mutableStateOf<NoteePictureCrop?>(null)
    var framingOf: NoteeFraming? = null

    // The block's drag, the pane's menus a move closes, and where the pictures and each tile are
    var dragger: PaneBlockDragger? = null
    var menus: ItemMenuState? = null
    var picturesCoordinates: LayoutCoordinates? = null
    val tiles = HashMap<Int, LayoutCoordinates>()

    // The theme's accent, which outlines where a picture of a gallery would go, and the card's
    // colour, a rim around the line where a picture would join it
    var accent: Color = Color.Unspecified
    var rim: Color = Color.Unspecified

    // Takes Esc while a move goes on
    val moveFocus = FocusRequester()

    // Esc: nothing moves, and the rest of the gesture is ignored
    fun cancelMove() {
        dragger?.end()
        isMoving = false
        reorderTarget = null
    }

    // Framing a tile, cropping, picking a video poster, or moving a picture: a click opens nothing then
    val isBusy: Boolean get() = framing != null || cropping != null || pickingPoster != null || isMoving || openMenu != null

    // The look the frame shows: the grip's preview over the note's w
    fun lookOf(look: NoteePictureLook): NoteePictureLook = preview?.let { look.copy(width = it) } ?: look

    // Toggles tap-shown controls for a video on touch devices
    fun toggleTap(index: Int) {
        if (isBusy) return
        val currentBlocks = blocks
        val isTapShown = isTapped && (currentBlocks == null || currentBlocks.selected == itemKey)
        val isCurrentlyShown = (isTapShown || isHovered || isPillHovered) && pointed == index
        if (isCurrentlyShown) {
            isTapped = false
            isHovered = false
            isPillHovered = false
            if (currentBlocks != null && currentBlocks.selected == itemKey) currentBlocks.selected = null
        } else {
            isTapped = true
            pointed = index
            currentBlocks?.selected = itemKey
        }
    }
}

// The controls of an attachment, or null where it has none: in an export, in a read-only note, or
// outside the pane's menus
@Composable
internal fun rememberNoteePictureControls(uiState: NoteeAttachmentUiState, itemKey: String?): NoteePictureControls? {
    val blocks = LocalPaneBlocks.current
    val controls = remember { NoteePictureControls(isTouch = blocks?.isTouch ?: !platformIsDesktop()) }
    controls.uiState = uiState
    controls.itemKey = itemKey
    controls.blocks = blocks
    controls.dragger = LocalPaneBlockDragger.current
    controls.menus = LocalPaneMenuScope.current?.menus
    controls.accent = Notee.colors.accent
    controls.rim = Notee.colors.cardBg
    // A picture moved leaves the keys where they were, Esc reaching it all the same, and takes them
    // only when nothing has them
    val dragKeys = LocalDragKeys.current
    RegisterDragEsc(dragKeys, isGoing = { controls.isMoving }, cancel = { controls.cancelMove() })
    LaunchedEffect(controls.isMoving) {
        if (controls.isMoving && (dragKeys == null || !dragKeys.hasKeys)) runCatching { controls.moveFocus.requestFocus() }
    }
    // The note holds the order a drop wrote, or it changed otherwise: the mosaic shows it
    LaunchedEffect(uiState.files) {
        controls.settled = null
        // A framing begun on what the note held before shows nothing it can write
        if (controls.framing != null) controls.endFrame()
        if (!controls.isMoving) controls.arrangement = null
    }
    // A mosaic is a place a picture alone dragged over the pane joins, and any picture a place files
    // dropped on it join
    val canJoin = uiState.kind == NoteeAttachmentKind.Gallery && uiState.files.size > 1 && uiState.onJoin != null
    val takesFiles = uiState.kind == NoteeAttachmentKind.Gallery && uiState.gallery != null
    DisposableEffect(blocks, itemKey, canJoin, takesFiles) {
        val target = if (blocks != null && itemKey != null && (canJoin || takesFiles)) PaneGalleryTarget(
            coordinates = { controls.picturesCoordinates },
            slots = { controls.slots },
            join = { picture, at -> controls.uiState?.onJoin?.invoke(picture, at) == true },
            isMosaic = canJoin,
            place = { controls.uiState?.gallery },
        ) else null
        controls.galleryTarget = target
        if (target != null) blocks?.galleries?.set(requireNotNull(itemKey), target)
        onDispose {
            if (itemKey != null && blocks?.cropped == itemKey) blocks.cropped = null
            if (target != null && blocks?.galleries?.get(itemKey) === target) blocks.galleries.remove(itemKey)
            if (controls.galleryTarget === target) controls.galleryTarget = null
        }
    }
    val width = uiState.files.firstOrNull()?.look?.width
    // The note now holds what the grip wrote, or it changed otherwise: the preview gives way to it
    LaunchedEffect(width) { if (!controls.isDragging) controls.preview = null }
    val isEditable = uiState.onPictureKey != null && uiState.onPictureReset != null
    return controls.takeIf { isEditable && LocalPictureLoads.current == null && LocalPaneMenuScope.current != null }
}

// Whether the controls show now: the pointer over the pictures, the tap of a phone on them while
// their block is the one selected, an open menu or a held grip
@Composable
private fun NoteePictureControls.isShown(): Boolean {
    val blocks = LocalPaneBlocks.current
    val isTapShown = isTapped && (blocks == null || blocks.selected == itemKey)
    // The crop mode, poster picker and the framing have their own bar, and nothing else; a move shows only where
    // it lands
    if (cropping != null || pickingPoster != null || framing != null || isMoving) return false
    return isHovered || isPillHovered || isTapShown || openMenu != null || isDragging
}

// Whether the controls of the picture at index show now: its « ··· », and a gif's play and pause
@Composable
internal fun NoteePictureControls.showsOn(index: Int): Boolean = isShown() && pointed == index || openMenu == index

// Where the pane measures w from: the whole width a picture's frame can take
internal fun Modifier.noteePictureFrameOf(controls: NoteePictureControls?): Modifier =
    if (controls == null) this else onGloballyPositioned {
        controls.frame = it
        controls.frameWindowTop = it.positionInWindow().y
        val video = controls.videoPicture?.takeIf { v -> v.isAttached }
        if (video != null) controls.videoPictureBox = it.localBoundingBoxOf(video, clipBounds = false)
    }

// The pictures' box: the pointer over it shows the controls. Read without consuming, so that a
// click, a scroll or a long press goes on as without it
internal fun Modifier.noteePictureHover(controls: NoteePictureControls?): Modifier =
    if (controls == null) this else onGloballyPositioned { coordinates ->
        val frame = controls.frame
        if (frame != null && frame.isAttached && coordinates.isAttached) controls.picturesBox = frame.localBoundingBoxOf(coordinates, clipBounds = false)
    }.pointerInput(controls) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val isMouse = event.changes.firstOrNull()?.type != PointerType.Touch
                when (event.type) {
                    PointerEventType.Enter, PointerEventType.Move -> if (isMouse) controls.isHovered = true
                    PointerEventType.Exit -> controls.isHovered = false
                }
            }
        }
    }

// One picture of the box: the pointer over it, or a tap of a finger on it, makes its « ··· » the one
// that shows. A finger that moves past the slop scrolls, or stays down for the long press of the
// item's menu, and is no tap
internal fun Modifier.noteePicturePointed(controls: NoteePictureControls?, index: Int): Modifier =
    if (controls == null) this else pointerInput(controls, index) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: continue
                if (change.type != PointerType.Touch) {
                    if (event.type == PointerEventType.Enter || event.type == PointerEventType.Move) controls.pointed = index
                    continue
                }
                if (controls.uiState?.isVideoCard == true) continue
                if (event.type != PointerEventType.Press) continue
                var isTap = true
                while (true) {
                    val next = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == change.id } ?: break
                    if ((next.position - change.position).getDistance() > viewConfiguration.touchSlop ||
                        next.uptimeMillis - change.uptimeMillis > viewConfiguration.longPressTimeoutMillis
                    ) isTap = false
                    if (!next.pressed) break
                }
                if (isTap) {
                    val blocks = controls.blocks
                    // Without the pane's blocks nothing unselects them: a second tap hides them
                    controls.isTapped = blocks != null || !(controls.isTapped && controls.pointed == index)
                    controls.pointed = index
                    // The block is selected on the release, after a press elsewhere unselected another
                    blocks?.selected = controls.itemKey
                }
            }
        }
    }

// One picture of a gallery, or a video's card: its menu on a right click or its « ··· », framing on
// a mosaic's double click, and the large view on a long press (or « Agrandir » on a finger's pane)
@Composable
internal fun NoteePictureTile(
    controls: NoteePictureControls?,
    file: NoteeAttachedFile,
    index: Int,
    modifier: Modifier,
    // What opens it in the large view. A video's card takes it on its picture only
    onOpen: (() -> Unit)? = null,
    // What opens it directly in full screen mode
    onOpenFullScreen: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isVideo = controls?.uiState?.isVideoCard == true
    if (controls == null) {
        // Nothing selects here (a note that cannot change, or an export): on a finger's pane a tap
        // shows « Agrandir » and « Plein écran » for a moment and a double-tap opens it large; with a
        // mouse hover shows « Plein écran » and a long press opens it large
        val isTouch = noteePaneIsTouch()
        val tap = if ((onOpen != null || onOpenFullScreen != null) && isTouch) rememberNoteeTapShown() else null
        var isHovered by remember { mutableStateOf(false) }
        val hover = if (!isTouch && onOpenFullScreen != null) {
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val isMouse = event.changes.firstOrNull()?.type != PointerType.Touch
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> if (isMouse) isHovered = true
                            PointerEventType.Exit -> isHovered = false
                        }
                    }
                }
            }
        } else Modifier
        val longPress = Modifier.noteeLongPress(
            key = tap ?: (onOpen != null),
            onLongPress = onOpen?.let { open -> { _ -> open() } },
            onTap = tap?.let { shown -> { _ -> shown.taps++ } },
            onTouchDoubleTap = onOpen?.let { open -> { _ -> open() } },
        )
        Box(modifier.then(hover).then(longPress).noteeOpensLargeForAccessibility(onOpen)) {
            content()
            if (tap != null && onOpen != null) NoteePictureOpenButton(null, index, tap, isNoteeGifName(file.path), onOpen)
            if (onOpenFullScreen != null) NoteePictureFullScreenButton(
                controls = null,
                index = index,
                tap = tap,
                isHovered = isHovered,
                isTouch = isTouch,
                isGif = isNoteeGifName(file.path),
                isGripLeft = file.look.align == NoteePictureAlign.Right,
                onOpenFullScreen = onOpenFullScreen,
            )
        }
        return
    }
    val entries = noteePictureMenuEntries(controls, file)
    // In a mosaic a mouse double click frames the picture in its tile at once; on touch, double tap
    // opens the large view and « Cadrer » lives in the ··· / long-press submenu
    val isMosaic = controls.uiState?.kind == NoteeAttachmentKind.Gallery && (controls.uiState?.files?.size ?: 0) > 1
    val focus = rememberFramingFocus(controls, index)
    val label = framingLabel()
    val framing = when {
        !isMosaic -> Modifier
        controls.framing == index -> Modifier.noteeFraming(controls, index, file, focus, label)
        else -> Modifier.noteeDoubleClickFrames(controls, index).noteeFramingDims(controls, index)
    }
    // Mouse long press or touch double tap opens the large view when not framing, cropping, moving or menu open
    val longPress = if (onOpen == null || isVideo) Modifier else Modifier.noteeLongPress(
        key = Pair(controls, index),
        onLongPress = { _ -> if (!controls.isBusy) onOpen() },
        onTouchDoubleTap = { _ -> if (!controls.isBusy) onOpen() },
        shows = { !controls.isBusy },
    )
    PaneMenuArea(
        key = "${controls.itemKey} picture $index",
        entries = entries,
        modifier = modifier.noteePicturePointed(controls, index).noteePictureTileOf(controls, index).then(framing).then(longPress).noteeOpensLargeForAccessibility(onOpen?.takeIf { !isVideo }),
        opensOnLongPress = false,
        opensOnTouchLongPress = !controls.isBusy,
    ) {
        Box {
            content()
            if (controls.isTouch && onOpen != null && !isVideo) NoteePictureOpenButton(controls, index, null, isNoteeGifName(file.path), onOpen)
            if (!isVideo && onOpenFullScreen != null) NoteePictureFullScreenButton(
                controls = controls,
                index = index,
                tap = null,
                isHovered = false,
                isTouch = controls.isTouch,
                isGif = isNoteeGifName(file.path),
                isGripLeft = (controls.sized ?: file).look.align == NoteePictureAlign.Right,
                onOpenFullScreen = onOpenFullScreen,
            )
        }
    }
}

// The « ··· » of the picture at index, at the top right of its box, when the controls show and
// that picture is the one pointed at
@Composable
internal fun BoxScope.NoteePictureMenuButton(controls: NoteePictureControls?, file: NoteeAttachedFile, index: Int) {
    if (controls == null) return
    val shows = controls.showsOn(index)
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    if (!shows && alpha == 0f) return
    val entries = noteePictureMenuEntries(controls, file)
    val isMenuOpen = controls.openMenu == index
    // A finger's button is drawn as it was, in a target of 44 dp, which reaches the same corner
    val round = if (controls.isTouch) 32.dp else 24.dp
    val target = if (controls.isTouch) NoteeTouchTarget else round
    Box(
        Modifier.align(Alignment.TopEnd).padding(MediumPadding - (target - round) / 2).alpha(alpha).size(target)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                controls.openMenu = index
            },
        contentAlignment = Alignment.Center,
    ) {
        NoteeRoundControl(
            size = round,
            isLit = isMenuOpen,
            label = stringResource(Res.string.composition_picture_options),
        ) { tint ->
            Icon(ActionbarIconPack.Dots, contentDescription = null, tint = tint, modifier = Modifier.size(if (controls.isTouch) 20.dp else 16.dp))
        }
        NoteeMenu(
            expanded = isMenuOpen,
            onDismissRequest = { if (controls.openMenu == index) controls.openMenu = null },
            entries = entries,
            at = null,
        )
    }
}

// Whether the pane is a finger's: the phone's, or the one a test draws as such
@Composable
internal fun noteePaneIsTouch(): Boolean = LocalPaneIsTouch.current ?: LocalPaneBlocks.current?.isTouch ?: !platformIsDesktop()

// The taps of a finger on a picture that nothing selects, which show its « Agrandir » for a moment
@Stable
internal class NoteeTapShown {
    var taps by mutableIntStateOf(0)
    var isShown by mutableStateOf(false)

    fun toggle() {
        if (isShown) {
            isShown = false
            taps = 0
        } else {
            taps++
        }
    }
}

@Composable
internal fun rememberNoteeTapShown(): NoteeTapShown {
    val tap = remember { NoteeTapShown() }
    LaunchedEffect(tap.taps) {
        if (tap.taps == 0) return@LaunchedEffect
        tap.isShown = true
        delay(TAP_SHOWN_MILLIS)
        tap.isShown = false
    }
    return tap
}

// Where « Agrandir » sits on a picture's box: on the top row, just left of the « ··· » at the top right
// (a disc of `control` at `padding` from the edge, `step` from the « ··· »'s), so that it is with the
// other controls of the picture and nowhere near the grip and the pill, which go along the bottom
// row. A gif has its play button at the top left: the button stays on the top row when it leaves
// `gap` clear of that one, and goes to the bottom row when the tile is too narrow for three discs: at
// the bottom left, or in the middle of the bottom edge on a tile too low for two discs one above the
// other (the gif's button at the top left), which the grip and that button leave free. A tile too
// narrow even for two discs (a few dp) has it at the bottom left. noteePillPlace is given the same rect
internal fun noteeOpenButtonRect(box: Rect, hasTopLeftButton: Boolean, control: Float, padding: Float, step: Float, gap: Float): Rect {
    val left = box.right - padding - control - step
    val clear = if (hasTopLeftButton) box.left + padding + control + gap else box.left + padding
    if (left >= clear) return Rect(left, box.top + padding, left + control, box.top + padding + control)
    val isShort = hasTopLeftButton && box.height < 2 * (control + padding) + gap
    val bottomLeft = if (isShort) box.center.x - control / 2 else box.left + padding
    return Rect(bottomLeft, box.bottom - padding - control, bottomLeft + control, box.bottom - padding)
}

// « Agrandir », on a finger's pane: a round button of the « ··· »'s family, left of it on the top
// row, which opens the picture in the large view. It shows with the picture's controls
// where it has some (a tap selects its block), else for a moment after a tap (tap). On a mouse's pane
// the click opens the picture and the button is not there
@Composable
internal fun BoxScope.NoteePictureOpenButton(controls: NoteePictureControls?, index: Int, tap: NoteeTapShown?, isGif: Boolean, onOpen: () -> Unit) {
    val shows = if (controls != null) controls.showsOn(index) else tap?.isShown == true
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    if (!shows && alpha == 0f) return
    // The « ··· »'s measures: a disc of 32 dp in a target of 44 dp, which reaches the same corner
    val round = 32.dp
    val target = NoteeTouchTarget
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    // Where noteeOpenButtonRect says, in the box this is drawn over: its target around the disc
    val density = LocalDensity.current
    val place = remember(isGif, density) {
        Alignment { size, space, _ ->
            val disc = with(density) {
                noteeOpenButtonRect(Rect(0f, 0f, space.width.toFloat(), space.height.toFloat()), isGif, round.toPx(), MediumPadding.toPx(), target.toPx(), DefaultPadding.toPx())
            }
            IntOffset((disc.left - (size.width - disc.width) / 2).roundToInt(), (disc.top - (size.height - disc.height) / 2).roundToInt())
        }
    }
    Box(
        Modifier.align(place).alpha(alpha).size(target)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button) { onOpen() },
        contentAlignment = Alignment.Center,
    ) {
        NoteeRoundControl(size = round, isLit = isPressed, label = stringResource(Res.string.composition_picture_open_large)) { tint ->
            Icon(ActionbarIconPack.ArrowsDiagonal, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

// Where « Plein écran » sits on a picture's box: on the top row left of any « ··· » / « Agrandir »
// buttons, falling back to the bottom row opposite the grip on narrow tiles without overlapping
// the GIF play button or « Agrandir ».
internal fun noteeFullScreenButtonRect(
    box: Rect,
    hasTopLeftButton: Boolean,
    hasRightButtonsCount: Int,
    isGripLeft: Boolean,
    control: Float,
    padding: Float,
    step: Float,
    gap: Float,
): Rect {
    val left = box.right - padding - control - step * hasRightButtonsCount
    val clear = if (hasTopLeftButton) box.left + padding + control + gap else box.left + padding
    if (left >= clear) return Rect(left, box.top + padding, left + control, box.top + padding + control)
    val openRect = if (hasRightButtonsCount >= 2) {
        noteeOpenButtonRect(box, hasTopLeftButton, control, padding, step, gap)
    } else null
    val candidateLeft = if (isGripLeft) box.right - padding - control else box.left + padding
    val candidate = Rect(candidateLeft, box.bottom - padding - control, candidateLeft + control, box.bottom - padding)
    if (openRect == null || !candidate.overlaps(openRect)) return candidate
    val shiftedLeft = if (isGripLeft) openRect.left - step else openRect.right + (step - control)
    val minLeft = box.left + padding
    val maxLeft = (box.right - padding - control).coerceAtLeast(minLeft)
    val clampedLeft = shiftedLeft.coerceIn(minLeft, maxLeft)
    return Rect(clampedLeft, box.bottom - padding - control, clampedLeft + control, box.bottom - padding)
}

// Dedicated « Plein écran » round control on a picture or gif tile (both desktop and mobile,
// editable and read-only).
@Composable
internal fun BoxScope.NoteePictureFullScreenButton(
    controls: NoteePictureControls?,
    index: Int,
    tap: NoteeTapShown?,
    isHovered: Boolean,
    isTouch: Boolean,
    isGif: Boolean,
    isGripLeft: Boolean,
    onOpenFullScreen: () -> Unit,
) {
    val shows = when {
        controls != null -> controls.showsOn(index)
        isTouch -> tap?.isShown == true
        else -> isHovered
    }
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    if (!shows && alpha == 0f) return
    val round = if (isTouch) 32.dp else 24.dp
    val target = if (isTouch) NoteeTouchTarget else round
    val step = if (isTouch) NoteeTouchTarget else 28.dp
    val rightButtonsCount = when {
        isTouch -> 2
        controls != null -> 1
        else -> 0
    }
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val density = LocalDensity.current
    val place = remember(isGif, rightButtonsCount, isGripLeft, isTouch, density) {
        Alignment { size, space, _ ->
            val disc = with(density) {
                noteeFullScreenButtonRect(
                    box = Rect(0f, 0f, space.width.toFloat(), space.height.toFloat()),
                    hasTopLeftButton = isGif,
                    hasRightButtonsCount = rightButtonsCount,
                    isGripLeft = isGripLeft,
                    control = round.toPx(),
                    padding = MediumPadding.toPx(),
                    step = step.toPx(),
                    gap = DefaultPadding.toPx(),
                )
            }
            IntOffset((disc.left - (size.width - disc.width) / 2).roundToInt(), (disc.top - (size.height - disc.height) / 2).roundToInt())
        }
    }
    Box(
        Modifier.align(place).alpha(alpha).size(target)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button) { onOpenFullScreen() },
        contentAlignment = Alignment.Center,
    ) {
        NoteeRoundControl(size = round, isLit = isPressed, label = stringResource(Res.string.composition_large_fullscreen)) { tint ->
            Icon(ActionbarIconPack.Maximize, contentDescription = null, tint = tint, modifier = Modifier.size(if (isTouch) 20.dp else 15.dp))
        }
    }
}

// The grip at the corner of the pictures' box that moves: the bottom right, or the bottom left of
// a picture held to the right
@Composable
internal fun BoxScope.NoteePictureGripControl(controls: NoteePictureControls?, minWidth: Dp = 0.dp) {
    if (controls == null) return
    val sized = controls.sized ?: return
    val shows = controls.isShown()
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    if (!shows && alpha == 0f) return
    val isRight = sized.look.align == NoteePictureAlign.Right
    NoteePictureGrip(
        controls = controls,
        minWidth = minWidth,
        modifier = Modifier.align(if (isRight) Alignment.BottomStart else Alignment.BottomEnd).alpha(alpha),
    )
}

// The pill of the three sizes, by the grip it works with: inside the picture on the grip's row when it
// holds it, else under, above, or over the grip, never beside the picture (noteePillPlace)
@Composable
internal fun BoxScope.NoteePicturePill(controls: NoteePictureControls?) {
    if (controls == null) return
    val sized = controls.sized ?: return
    val shows = controls.isShown()
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    val isShowing = shows || alpha > 0f
    val blocks = controls.blocks
    val key = controls.itemKey
    DisposableEffect(blocks, key, isShowing) {
        if (isShowing && blocks != null) blocks.raised = key
        onDispose { if (blocks != null && blocks.raised == key) blocks.raised = null }
    }
    if (!isShowing) return
    val width = sized.look.width
    val selected = if (controls.preview != null) -1 else PILL_SHARES.indexOfFirst { share ->
        if (share == null) width == null else width != null && abs(width - share) < 0.0005f
    }
    val options = listOf(
        stringResource(Res.string.composition_picture_small),
        stringResource(Res.string.composition_picture_medium),
        stringResource(Res.string.composition_picture_large),
    )
    // A mouse goes on from the pictures to the pill through its margin. On a phone the pill sits
    // inside the pictures and the margin takes no touch: a finger beside the pill reaches the picture
    val margin = Modifier.padding(PillMargin)
    val window = LocalWindowInfo.current
    Box(
        Modifier
            .matchParentSize()
            .byTheGrip(controls, window)
            .then(if (controls.isTouch) margin else Modifier)
            .pointerInput(controls) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val isMouse = event.changes.firstOrNull()?.type != PointerType.Touch
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> if (isMouse) controls.isPillHovered = true
                            PointerEventType.Exit -> controls.isPillHovered = false
                            // A finger on the pill, out of its block's bounds, keeps the block selected
                            PointerEventType.Press -> controls.blocks?.isPressOnTheSelected = true
                        }
                    }
                }
            }
            .then(if (controls.isTouch) Modifier else margin)
            .alpha(alpha)
    ) {
        // The card of the crop bar, floating, the size the picture has lit
        NoteeBarCard {
            options.forEachIndexed { index, option ->
                NoteeBarButton(option, isMain = false, isEnabled = true, isSelected = index == selected) {
                    val uiState = controls.uiState ?: return@NoteeBarButton
                    val file = controls.sized ?: return@NoteeBarButton
                    val share = PILL_SHARES[index]
                    if (share == null) {
                        if (file.look.width != null) uiState.onPictureKey?.invoke(file, NOTEE_PICTURE_WIDTH, null)
                    } else if (index != selected) {
                        uiState.onPictureKey?.invoke(file, NOTEE_PICTURE_WIDTH, "${(share * 100).roundToInt()}%")
                    }
                }
            }
        }
    }
}

// Lays the pill out where noteePillPlace says, from where the pictures, the grip and the window are
// now: never from where the pointer is, so that it does not move as the pointer goes to it
private fun Modifier.byTheGrip(controls: NoteePictureControls, window: WindowInfo) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val margin = PillMargin.roundToPx()
    val place = noteePillPlace(controls.pillInput(this, Size((placeable.width - 2 * margin).toFloat(), (placeable.height - 2 * margin).toFloat()), constraints.maxWidth.toFloat(), window))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(place.x.roundToInt() - margin, place.y.roundToInt() - margin) }
}

// What noteePillPlace reads, in the frame's pixels: the picture the grip sizes (a video's without its
// bar), the grip's box at its corner as NoteePictureGrip lays it out, the window, and the controls
// over the pictures: each tile's « ··· », a gif's button, a finger's « Agrandir » beside the « ··· », a video's round mark
internal fun NoteePictureControls.pillInput(density: Density, pill: Size, frameWidth: Float, window: WindowInfo): NoteePillPlaceInput = with(density) {
    val card = picturesBox ?: Rect(0f, 0f, frameWidth, 0f)
    val frame = this@pillInput.frame?.takeIf { it.isAttached }
    val video = videoPicture?.takeIf { it.isAttached }
    val trackedVideoBox = videoPictureBox
    val picture = if (frame != null && video != null) frame.localBoundingBoxOf(video, clipBounds = false) else trackedVideoBox ?: card
    val isLeft = sized?.look?.align == NoteePictureAlign.Right
    val inset = if (isTouch) 0f else (MediumPadding / 2).toPx()
    val side = (if (isTouch) NoteeTouchTarget else 28.dp).toPx()
    val grip = if (isLeft) Rect(picture.left + inset, picture.bottom - inset - side, picture.left + inset + side, picture.bottom - inset)
    else Rect(picture.right - inset - side, picture.bottom - inset - side, picture.right - inset, picture.bottom - inset)
    val trackedTop = frameWindowTop
    val top = frame?.positionInWindow()?.y ?: trackedTop ?: 0f
    val winTop = -top
    val winBottom = window.containerSize.height - top
    val listBounds = blocks?.listWindowBounds ?: blocks?.listCoordinates?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.height > 0f }
    val rawTop = if (frame != null && listBounds != null) maxOf(listBounds.top - top, winTop) else winTop
    val rawBottom = if (frame != null && listBounds != null) minOf(listBounds.bottom - top, winBottom) else winBottom
    val margin = PillMargin.toPx()
    val viewportInset = ((rawBottom - rawTop - pill.height) / 2f).coerceIn(0f, margin)
    val viewportTop = rawTop + viewportInset
    val viewportBottom = rawBottom - viewportInset
    // The discs as drawn, a medium padding in from their corners: a finger's target around them may
    // lie under the pill's edge
    val control = (if (isTouch) 32.dp else 24.dp).toPx()
    val padding = MediumPadding.toPx()
    val files = uiState?.files.orEmpty()
    val tiles = if (files.size > 1 && slots.size == files.size) slots.map { it.translate(card.topLeft) } else listOf(picture)
    val avoid = buildList {
        tiles.forEachIndexed { index, tile ->
            add(Rect(tile.right - padding - control, tile.top + padding, tile.right - padding, tile.top + padding + control))
            val isGif = files.getOrNull(index)?.path?.let(::isNoteeGifName) == true
            if (isGif) add(Rect(tile.left + padding, tile.top + padding, tile.left + padding + control, tile.top + padding + control))
            // « Agrandir », left of the « ··· », on a finger's pane
            if (isTouch) add(noteeOpenButtonRect(tile, isGif, control, padding, NoteeTouchTarget.toPx(), DefaultPadding.toPx()))
            // « Plein écran » on non-video tiles
            if (video == null) {
                val fsStep = (if (isTouch) NoteeTouchTarget else 28.dp).toPx()
                val fsRightCount = if (isTouch) 2 else 1
                add(noteeFullScreenButtonRect(tile, isGif, fsRightCount, isLeft, control, padding, fsStep, DefaultPadding.toPx()))
            }
        }
        if (video != null) {
            val mark = BigIconSize.toPx()
            add(Rect(picture.center.x - mark / 2, picture.center.y - mark / 2, picture.center.x + mark / 2, picture.center.y + mark / 2))
        }
    }
    NoteePillPlaceInput(
        picture = picture,
        card = card,
        grip = grip,
        isGripLeft = isLeft,
        pill = pill,
        frameWidth = frameWidth,
        windowTop = viewportTop,
        windowBottom = viewportBottom,
        avoid = avoid,
        gap = DefaultPadding.toPx(),
        maxShare = if (isTouch) 0.75f else 0.5f,
        // The tile the grip is in: with a finger the pill stays inside it, never over the picture beside
        gripTile = tiles.firstOrNull { it.contains(grip.center) } ?: picture,
        staysInItsTile = isTouch,
    )
}

// Around the pill, between it and the pictures
private val PillMargin = DefaultPadding

// The least a finger's target is, in each direction
internal val NoteeTouchTarget = 44.dp

// The round grip that a drag sizes the picture by, keeping its proportions: the frame follows the
// pointer, and on release w is written as a whole percent of the pane's width
@Composable
private fun NoteePictureGrip(controls: NoteePictureControls, minWidth: Dp, modifier: Modifier) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val minWidthPx = with(LocalDensity.current) { minWidth.toPx() }
    val currentMinWidth by rememberUpdatedState(minWidthPx)
    val label = stringResource(Res.string.composition_picture_resize)
    val hitSize = if (controls.isTouch) NoteeTouchTarget else 28.dp

    // The pointer's x in the frame, which does not move while the picture is sized
    fun xInFrame(position: Offset): Float? {
        val frame = controls.frame?.takeIf { it.isAttached } ?: return null
        val here = coordinates?.takeIf { it.isAttached } ?: return null
        return frame.localPositionOf(here, position).x
    }

    Box(
        modifier = modifier
            // A finger's target is bigger than the one it replaced, by its margin
            .padding(if (controls.isTouch) 0.dp else MediumPadding / 2)
            .size(hitSize)
            .onGloballyPositioned { coordinates = it }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label }
            // A click on the grip that does not drag is the grip's: it opens nothing under it
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    waitForUpOrCancellation()?.consume()
                }
            }
            .pointerInput(controls) {
                var startX = 0f
                var startShare = 1f
                var factor = 1f
                fun end(write: Boolean) {
                    val share = controls.preview
                    controls.isDragging = false
                    val file = controls.sized
                    val uiState = controls.uiState
                    if (!write || share == null || file == null || uiState == null) {
                        controls.preview = null
                        return
                    }
                    val percent = (share * 100).roundToInt().coerceIn(5, 100)
                    val current = file.look.width?.let { (it * 100).roundToInt() }
                    controls.preview = percent / 100f
                    val isWritten = percent != current && uiState.onPictureKey?.invoke(file, NOTEE_PICTURE_WIDTH, "$percent%") == true
                    if (!isWritten) controls.preview = null
                }
                try {
                    detectDragGestures(
                        onDragStart = { start ->
                            val x = xInFrame(start) ?: return@detectDragGestures
                            val look = controls.sized?.look ?: return@detectDragGestures
                            val pane = controls.frame?.size?.width?.toFloat()?.takeIf { it > 0f } ?: return@detectDragGestures
                            startX = x
                            startShare = controls.preview ?: look.width ?: 1f
                            // The corner moves as much as the pointer: a centred picture grows on
                            // both sides, one held to the right grows to the left
                            factor = when (look.align) {
                                NoteePictureAlign.Center -> 2f
                                NoteePictureAlign.Right -> -1f
                                else -> 1f
                            } / pane
                            controls.isDragging = true
                            controls.preview = startShare
                        },
                        onDrag = { change, _ ->
                            if (!controls.isDragging) return@detectDragGestures
                            change.consume()
                            val x = xInFrame(change.position) ?: return@detectDragGestures
                            val pane = controls.frame?.size?.width?.toFloat() ?: return@detectDragGestures
                            val narrowest = maxOf(MIN_SHARE, currentMinWidth / pane).coerceAtMost(1f)
                            controls.preview = (startShare + (x - startX) * factor).coerceIn(narrowest, 1f)
                        },
                        onDragEnd = { end(write = true) },
                        onDragCancel = { end(write = false) },
                    )
                } finally {
                    if (controls.isDragging) end(write = false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        NoteeRoundControl(size = if (controls.isTouch) 18.dp else 14.dp, isLit = controls.isDragging, label = null) { tint ->
            Box(Modifier.size(if (controls.isTouch) 6.dp else 5.dp).background(tint, CircleShape))
        }
    }
}

// A round control in the family of the pane's « + »: the card's colour with a soft rim at rest, the
// accent once the pointer is over it or it is held
@Composable
internal fun NoteeRoundControl(
    size: Dp,
    isLit: Boolean,
    label: String?,
    modifier: Modifier = Modifier,
    content: @Composable (tint: Color) -> Unit,
) {
    var isHovered by remember { mutableStateOf(false) }
    val lit = isLit || isHovered
    val background by animateColorAsState(if (lit) Notee.colors.accent else Notee.colors.cardBg)
    val tint by animateColorAsState(if (lit) Notee.colors.onAccent else Notee.colors.textMuted)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(DefaultElevation, CircleShape)
            .background(background, CircleShape)
            .border(1.dp, if (lit) Color.Transparent else Notee.colors.borderSoft, CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent(PointerEventPass.Initial).type) {
                            PointerEventType.Enter -> isHovered = true
                            PointerEventType.Exit -> isHovered = false
                        }
                    }
                }
            }
            .then(modifier)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

// The menu of one picture, the same from its « ··· » and from a right click: Pivoter, Rogner,
// Réinitialiser, then Modifier la légende, then what its block's menu does (with Aligner below Insérer), then Supprimer. Size and
// side are written on the first picture of a gallery, which holds them for all of it (4.14)
@Composable
internal fun noteePictureMenuEntries(controls: NoteePictureControls, file: NoteeAttachedFile): List<NoteeMenuEntry> {
    val uiState = controls.uiState ?: return emptyList()
    val onKey = uiState.onPictureKey ?: return emptyList()
    val onReset = uiState.onPictureReset ?: return emptyList()
    val sized = controls.sized ?: file
    val isVideo = uiState.isVideoCard
    val side = sized.look.align ?: NoteePictureAlign.Left
    val align = NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.composition_table_column_align),
        icon = ActionbarIconPack.AlignLeft,
        entries = listOf(
            Triple(NoteePictureAlign.Left, Res.string.composition_table_align_left, ActionbarIconPack.AlignLeft),
            Triple(NoteePictureAlign.Center, Res.string.composition_table_align_center, ActionbarIconPack.AlignCenter),
            Triple(NoteePictureAlign.Right, Res.string.composition_table_align_right, ActionbarIconPack.AlignRight),
        ).map { (to, words, icon) ->
            NoteeMenuEntry.Action(
                label = stringResource(words),
                icon = icon,
                isEnabled = to != side,
                onClick = { onKey(sized, NOTEE_PICTURE_ALIGN, to.name.lowercase()) },
            )
        },
    )
    // A quarter turn clockwise; back at the start, the key goes
    val turn = (file.look.rotation + 90) % 360
    val rotate = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_rotate),
        icon = ActionbarIconPack.RotateClockwise,
        onClick = { onKey(file, NOTEE_PICTURE_ROTATION, turn.takeIf { it != 0 }?.toString()) },
    )
    // Rogner opens the crop mode on this picture: nothing is written until Valider
    val crop = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_crop),
        icon = ActionbarIconPack.Crop,
        onClick = { controls.startCrop(uiState.files.indexOf(file)) },
    )
    val reset = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_reset),
        icon = ToolbarIconPack.Eraser,
        isEnabled = !file.look.isPlain || file.hasIgnoredAttributes,
        onClick = {
            val hadPoster = file.look.posterMillis != null
            if (onReset(file) && isVideo && hadPoster) {
                uiState.onCommitPoster?.invoke(file, 0L, null)
            }
        },
    )
    // The gallery's own: a picture added beside this one, this one taken out of it
    val index = uiState.files.indexOf(file)
    val choosePoster = if (isVideo && uiState.canChoosePoster && index >= 0) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_menu_choose_preview),
            icon = ActionbarIconPack.VideoFrame,
            onClick = {
                val activePlayback = uiState.playback.value?.takeIf { it.path == file.playbackKey }
                val initialMillis = if (activePlayback != null && !activePlayback.hasEnded && activePlayback.positionMillis > 0L) {
                    activePlayback.positionMillis
                } else {
                    file.look.posterMillis ?: 0L
                }
                if (activePlayback != null) uiState.onStopPlayback()
                controls.startPosterPicker(index, initialMillis)
            },
        )
    } else null
    val editVideo = if (isVideo && uiState.onEditVideo != null && index >= 0) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_menu_edit_video),
            icon = ScissorsIcon,
            onClick = {
                uiState.onStopPlayback()
                uiState.onEditVideo.invoke(file)
            },
        )
    } else null
    val addBeside = uiState.onAddBeside?.takeIf { controls.blocks != null }?.let { onAddBeside ->
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_picture_add_beside),
            icon = ActionbarIconPack.ColumnInsertRight,
            onClick = { controls.blocks?.onAddPicturesBeside?.invoke(onAddBeside(file)) },
        )
    }
    val takeOut = uiState.onTakeOut?.takeIf { uiState.files.size > 1 && index >= 0 }?.let { onTakeOut ->
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_picture_take_out),
            icon = ActionbarIconPack.ArrowBarToDown,
            onClick = { onTakeOut(index, false) },
        )
    }
    // « Cadrer »: the picture moved and zoomed in its tile, in a mosaic only, whose tiles keep their shape
    val frame = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_frame),
        icon = ActionbarIconPack.Focus2,
        onClick = { controls.startFrame(index) },
    ).takeIf { !isVideo && uiState.files.size > 1 && index >= 0 }
    // « Proportions d'origine »: a gallery's pictures, or a picture alone in its 16:9 tile, at their
    // file's own proportions, nothing cut, written on the first picture as w and align are; then back
    // to the mosaic, or to the 16:9 tile when the key was all its {…} held
    val isGallery = uiState.files.size > 1
    val ratio = when {
        isVideo || index < 0 -> null
        !sized.look.isOriginalRatio && (isGallery || sized.look.isPlain) -> NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_picture_ratio_original),
            icon = ToolbarIconPack.Polaroid,
            onClick = { onKey(sized, NOTEE_PICTURE_RATIO, NOTEE_PICTURE_RATIO_ORIGINAL) },
        )
        sized.look.isOriginalRatio && (isGallery || sized.look.copy(isOriginalRatio = false).isPlain) -> NoteeMenuEntry.Action(
            label = stringResource(if (isGallery) Res.string.composition_picture_ratio_mosaic else Res.string.composition_picture_ratio_frame),
            icon = ActionbarIconPack.Crop,
            onClick = { onKey(sized, NOTEE_PICTURE_RATIO, null) },
        )
        else -> null
    }
    val editImage = if (!isVideo && uiState.onEditImage != null && index >= 0) {
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.local_ai_edit_image),
            icon = MagicEraserIcon,
            onClick = { uiState.onEditImage.invoke(file) },
        )
    } else null
    val looks = if (isVideo) listOfNotNull(choosePoster, editVideo, reset) else listOfNotNull(editImage, rotate, crop, frame, ratio, reset)
    val gallery = listOfNotNull(addBeside, takeOut)
    val caption = uiState.onEditCaption?.let { onEditCaption ->
        listOf(NoteeMenuEntry.Action(label = stringResource(Res.string.composition_menu_edit_caption), icon = ActionbarIconPack.Pencil, onClick = { onEditCaption(file) }))
    }.orEmpty()
    val extractText = uiState.onExtractText?.takeIf { !isVideo }?.let { onExtractText ->
        listOf(NoteeMenuEntry.Action(label = stringResource(Res.string.image_text_action), icon = ActionbarIconPack.TextScan, onClick = { onExtractText(file) }))
    }.orEmpty()
    val saveCopy = uiState.onSaveCopy?.let { onSaveCopy ->
        listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_download),
                icon = ActionbarIconPack.Download,
                onClick = { onSaveCopy(file) },
            )
        )
    }.orEmpty()
    val shareEntry = listOfNotNull(
        attachmentShareMenuEntry(
            lanPeers = uiState.lanPeers,
            onSystemShare = uiState.onShareSystem?.let { share -> { share(file) } },
            onEmail = uiState.onEmailAttachment?.let { onEmail -> { onEmail(file) } },
            onSendLanPeer = uiState.onSendToLanPeer?.let { onSend -> { peer -> onSend(file, peer) } },
            onShareByLink = uiState.onShareByLink?.let { share -> { share(file) } },
        )
    )
    val delete = uiState.onDelete?.let { onDelete -> listOf(paneDeleteEntry { onDelete(file) }) }.orEmpty()
    // Supprimer comes last, under what its block's menu does, as in every menu of the pane
    val blockEntries = withAlignBelowInsert(
        itemEntries = LocalPaneItemMenuEntries.current,
        insertEntry = LocalPaneItemInsert.current?.entry,
        align = align,
    )
    return groupedMenuEntries(looks, gallery, caption + extractText + saveCopy + shareEntry, blockEntries, delete)
}

private fun withAlignBelowInsert(
    itemEntries: List<NoteeMenuEntry>,
    insertEntry: NoteeMenuEntry.SubMenu?,
    align: NoteeMenuEntry.SubMenu,
): List<NoteeMenuEntry> {
    val insertIndex = insertEntry?.let { itemEntries.indexOf(it) } ?: -1
    if (insertIndex >= 0) {
        val before = itemEntries.subList(0, insertIndex + 1)
        val after = itemEntries.subList(insertIndex + 1, itemEntries.size).dropWhile { it == NoteeMenuEntry.Divider }
        return groupedMenuEntries(before, listOf(align), after)
    }
    return groupedMenuEntries(listOf(align), itemEntries)
}
