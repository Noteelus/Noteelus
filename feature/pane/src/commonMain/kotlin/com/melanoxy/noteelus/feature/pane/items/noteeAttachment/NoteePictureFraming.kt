package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_CROP
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.noteeTileCropValue
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureRatios
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSlider
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_crop_apply
import com.melanoxy.noteelus.core.resources.composition_crop_cancel
import com.melanoxy.noteelus.core.resources.composition_crop_reset
import com.melanoxy.noteelus.core.resources.composition_frame_tile
import com.melanoxy.noteelus.core.resources.composition_frame_zoom
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.utils.GestureClearance
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import kotlin.math.abs
import kotlin.math.exp

// A picture framed in its tile of a mosaic (« Cadrer », docs/design/pane-pictures.md): the tile keeps
// its shape, and the picture is zoomed (the wheel, a pinch, the bar's slider) and dragged inside it.
// It is the crop mode working in a tile of fixed shape: Valider writes the part that shows as that
// picture's crop, Annuler nothing, in one step of Annuler

// The most a picture is zoomed in its tile, from the zoom at which it just fills it
internal const val MAX_FRAME_ZOOM = 5f

// What a framing holds: the tile's proportions, the part of the picture that fills it at the least
// zoom, and the part that showed when it began, as shares of the picture turned
internal class NoteeFraming(val tileRatio: Float, val turnedRatio: Float, val cover: NoteePictureCrop, val initial: NoteePictureCrop)

// Opens the framing of the picture at index in its tile, the part that shows now as its start. Not
// before its file is decoded, whose proportions it needs
internal fun NoteePictureControls.startFrame(index: Int) {
    val file = uiState?.files?.getOrNull(index) ?: return
    val tile = tiles[index]?.takeIf { it.isAttached }?.size ?: return
    if (tile.width <= 0 || tile.height <= 0) return
    val natural = NoteePictureRatios[file.path] ?: return
    val turned = if (file.look.rotation % 180 == 0) natural else 1f / natural
    val tileRatio = tile.width.toFloat() / tile.height
    val shown = noteeTileWindowOf(turned, tileRatio, file.look.crop)
    openMenu = null
    framingOf = NoteeFraming(tileRatio, turned, noteeTileWindowOf(turned, tileRatio, null), shown)
    frameDraft = shown
    framing = index
}

internal fun NoteePictureControls.endFrame() {
    framing = null
    frameDraft = null
    framingOf = null
}

// Valider: the part that shows written as the picture's crop, in one step of Annuler; nothing when
// it is the part that showed, and the key taken out when it is what the tile shows without one
internal fun NoteePictureControls.applyFrame(file: NoteeAttachedFile) {
    val draft = frameDraft
    val framing = framingOf
    if (draft != null && framing != null && !draft.isNear(framing.initial)) {
        val value = if (draft.isNear(framing.cover)) null else noteeTileCropValue(draft)
        if (value != null || file.look.crop != null) uiState?.onPictureKey?.invoke(file, NOTEE_PICTURE_CROP, value)
    }
    endFrame()
}

// Réinitialiser: the crop taken out, the picture filling its tile from its middle
internal fun NoteePictureControls.resetFrame(file: NoteeAttachedFile) {
    if (file.look.crop != null) uiState?.onPictureKey?.invoke(file, NOTEE_PICTURE_CROP, null)
    endFrame()
}

// The zoom of the framing now: 1 when the picture just fills its tile
internal val NoteePictureControls.frameZoom: Float
    get() {
        val draft = frameDraft ?: return 1f
        val cover = framingOf?.cover ?: return 1f
        return (cover.width / draft.width).coerceIn(1f, MAX_FRAME_ZOOM)
    }

private fun NoteePictureControls.zoomFrameBy(factor: Float, focus: Offset) {
    val draft = frameDraft ?: return
    val cover = framingOf?.cover ?: return
    frameDraft = noteeWindowZoomed(draft, cover, factor, focus)
}

private fun NoteePictureControls.panFrameBy(pan: Offset, tile: Size) {
    val draft = frameDraft ?: return
    if (tile.width <= 0f || tile.height <= 0f) return
    // The picture follows the pointer: the part that shows goes the other way
    frameDraft = noteeWindowPanned(draft, -pan.x / tile.width * draft.width, -pan.y / tile.height * draft.height)
}

// The framed tile: a drag moves the picture, the wheel and a pinch zoom it around the pointer, Enter
// is Valider and Esc Annuler. The wheel is taken, so that the pane does not scroll. Outlined in the
// accent while it is framed
internal fun Modifier.noteeFraming(controls: NoteePictureControls, index: Int, file: NoteeAttachedFile, focus: FocusRequester, label: String): Modifier = this
    .drawWithContent {
        drawContent()
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = controls.accent,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(CornerShapeInSize.toPx()),
            style = Stroke(stroke),
        )
    }
    .semantics { contentDescription = label }
    // A drag that starts on it moves the picture, never the Back gesture of a phone
    .notSystemGestures()
    .focusRequester(focus)
    .focusable()
    .onPreviewKeyEvent { event ->
        val isTaken = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Escape
        if (isTaken && event.type == KeyEventType.KeyDown) {
            if (event.key == Key.Escape) controls.endFrame() else controls.applyFrame(file)
        }
        isTaken
    }
    .pointerInput(controls, index) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Scroll) continue
                val change = event.changes.firstOrNull() ?: continue
                val focusAt = Offset(change.position.x / size.width, change.position.y / size.height)
                controls.zoomFrameBy(exp(-change.scrollDelta.y * 0.15f), focusAt)
                event.changes.forEach { it.consume() }
            }
        }
    }
    .pointerInput(controls, index) {
        detectTransformGestures { centroid, pan, zoom, _ ->
            val tile = Size(size.width.toFloat(), size.height.toFloat())
            controls.panFrameBy(pan, tile)
            if (zoom != 1f) controls.zoomFrameBy(zoom, Offset(centroid.x / tile.width, centroid.y / tile.height))
        }
    }

// While a tile is framed on a phone, the mosaic is drawn smaller, clear of the system's gesture
// zones at the sides by the clearance's margins: drawn only, so that its tiles keep the shapes the
// framing read
internal fun Modifier.noteeFramingClear(clearance: GestureClearance): Modifier = graphicsLayer {
    val left = clearance.left
    val right = clearance.right
    if (size.width > 0f && left + right > 0f) {
        val scale = ((size.width - left - right) / size.width).coerceIn(0.5f, 1f)
        scaleX = scale
        scaleY = scale
        // The left edge comes in by left, the right one by right
        transformOrigin = TransformOrigin(left / (left + right), 0.5f)
    }
}

// The other tiles step back while one is framed
internal fun Modifier.noteeFramingDims(controls: NoteePictureControls, index: Int): Modifier =
    graphicsLayer { alpha = if (controls.framing != null && controls.framing != index) 0.35f else 1f }

// Annuler, the zoom's slider, Réinitialiser and Valider under the mosaic, on the crop bar's card
// On a phone Back is Annuler, as in the crop mode: it never leaves the app with the framing lost
@Composable
internal fun NoteeFrameBar(controls: NoteePictureControls, file: NoteeAttachedFile) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = controls.isTouch,
        onBackCompleted = { controls.endFrame() },
    )
    val zoomLabel = stringResource(Res.string.composition_frame_zoom)
    NoteeBarUnder(controls.sized?.look?.align) {
        NoteeBarButton(stringResource(Res.string.composition_crop_cancel), isMain = false, isEnabled = true) { controls.endFrame() }
        Box(Modifier.width(120.dp).semantics { contentDescription = zoomLabel }) {
            SettingsSlider(value = controls.frameZoom, range = 1f..MAX_FRAME_ZOOM) { zoom ->
                controls.zoomFrameBy(zoom / controls.frameZoom, Offset(0.5f, 0.5f))
            }
        }
        NoteeBarButton(stringResource(Res.string.composition_crop_reset), isMain = false, isEnabled = file.look.crop != null) {
            controls.resetFrame(file)
        }
        NoteeBarButton(stringResource(Res.string.composition_crop_apply), isMain = true, isEnabled = true) { controls.applyFrame(file) }
    }
}

// The framed tile takes the focus as the framing opens, for Enter and Esc
@Composable
internal fun rememberFramingFocus(controls: NoteePictureControls, index: Int): FocusRequester {
    val focus = remember { FocusRequester() }
    LaunchedEffect(controls.framing == index) {
        // The menu that opened it gives the focus back as it closes: take it after
        if (controls.framing == index) runCatching { focus.requestFocus() }
    }
    return focus
}

@Composable
internal fun framingLabel(): String = stringResource(Res.string.composition_frame_tile)

// ---- THE PART THAT SHOWS ----
// As shares of the picture turned: its left, top, width and height

// The part of a picture of those proportions that fills a tile of those proportions: the largest of
// the tile's proportions in the middle of its crop, or of the whole picture
internal fun noteeTileWindowOf(turnedRatio: Float, tileRatio: Float, crop: NoteePictureCrop?): NoteePictureCrop {
    val part = crop ?: NoteePictureCrop(0f, 0f, 1f, 1f)
    // In units of the picture's height
    val partWidth = part.width * turnedRatio
    val partHeight = part.height
    val (width, height) = if (partWidth / partHeight > tileRatio) partHeight * tileRatio to partHeight else partWidth to partWidth / tileRatio
    val widthShare = width / turnedRatio
    return NoteePictureCrop(
        left = part.left + (part.width - widthShare) / 2,
        top = part.top + (part.height - height) / 2,
        width = widthShare,
        height = height,
    )
}

// The part zoomed by factor around a point of the tile (its shares across and down), never larger
// than cover, the part at the least zoom, nor smaller than its fifth, and kept inside the picture
internal fun noteeWindowZoomed(window: NoteePictureCrop, cover: NoteePictureCrop, factor: Float, focus: Offset): NoteePictureCrop {
    if (!factor.isFinite() || factor <= 0f) return window
    val width = (window.width / factor).coerceIn(cover.width / MAX_FRAME_ZOOM, cover.width)
    val height = width * cover.height / cover.width
    val x = window.left + window.width * focus.x
    val y = window.top + window.height * focus.y
    return noteeWindowPanned(NoteePictureCrop(x - width * focus.x, y - height * focus.y, width, height), 0f, 0f)
}

// The part moved by dx and dy, kept inside the picture
internal fun noteeWindowPanned(window: NoteePictureCrop, dx: Float, dy: Float): NoteePictureCrop = window.copy(
    left = (window.left + dx).coerceIn(0f, (1f - window.width).coerceAtLeast(0f)),
    top = (window.top + dy).coerceIn(0f, (1f - window.height).coerceAtLeast(0f)),
)

private fun NoteePictureCrop.isNear(other: NoteePictureCrop): Boolean =
    abs(left - other.left) < 0.0005f && abs(top - other.top) < 0.0005f && abs(width - other.width) < 0.0005f && abs(height - other.height) < 0.0005f

// A double click on a tile frames its picture: read without taking anything, so that a click, a
// drag or a right click goes on as without it
internal fun Modifier.noteeDoubleClickFrames(controls: NoteePictureControls, index: Int): Modifier = pointerInput(controls, index) {
    var lastUp = 0L
    var lastAt = Offset.Unspecified
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Release) continue
            val change = event.changes.firstOrNull() ?: continue
            // On touch, double-tap opens the large view; « Cadrer » is in the ··· / long-press submenu.
            if (change.type == PointerType.Touch) continue
            val isNear = lastAt != Offset.Unspecified && (change.position - lastAt).getDistance() < viewConfiguration.touchSlop
            val isSoon = change.uptimeMillis - lastUp < viewConfiguration.doubleTapTimeoutMillis
            if (isNear && isSoon && controls.framing == null && controls.cropping == null && !controls.isMoving) {
                controls.startFrame(index)
                lastAt = Offset.Unspecified
            } else {
                lastUp = change.uptimeMillis
                lastAt = change.position
            }
        }
    }
}
