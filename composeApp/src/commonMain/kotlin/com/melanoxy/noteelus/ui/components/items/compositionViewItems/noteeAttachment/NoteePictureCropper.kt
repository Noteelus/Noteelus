package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuLook
import com.melanoxy.noteelus.core.designsystem.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonLook
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_CROP
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.notee.noteePictureCropFrameValue
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_crop_apply
import com.melanoxy.noteelus.core.resources.composition_crop_cancel
import com.melanoxy.noteelus.core.resources.composition_crop_frame
import com.melanoxy.noteelus.core.resources.composition_crop_reset
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.absolutePadding
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.designsystem.utils.rememberGestureClearance
import kotlin.math.roundToInt

// The smallest frame, as a share of a side of the picture, and in points on a small picture
private const val MIN_CROP_SHARE = 0.1f
private val MinCropSide = 32.dp

// What the pane keeps under the picture for the bar and a margin, and the least height it takes
private val CropBarRoom = 96.dp
private val MinCropHeight = 160.dp

// How far a finger reaches around a handle's middle, and how large a handle is drawn on a phone:
// a finger's size. The mouse's are smaller
internal val TouchHandleReach = 24.dp
private val TouchHandleSize = 24.dp

// What an arrow moves or sizes the frame by, a share of the picture
private const val KEY_STEP = 0.01f

// What a press in the crop mode holds: a handle, which moves the edges it is on, or the frame
private enum class CropHold(val left: Boolean = false, val top: Boolean = false, val right: Boolean = false, val bottom: Boolean = false) {
    TopStart(left = true, top = true),
    Top(top = true),
    TopEnd(top = true, right = true),
    End(right = true),
    BottomEnd(right = true, bottom = true),
    Bottom(bottom = true),
    BottomStart(left = true, bottom = true),
    Start(left = true),
    Frame,
}

// Where a handle is on the frame, as shares of its width and height
private val CropHold.place: Offset
    get() = Offset(
        x = when { left -> 0f; right -> 1f; else -> 0.5f },
        y = when { top -> 0f; bottom -> 1f; else -> 0.5f },
    )

// The crop mode of a picture (lot 6g-3): the whole picture, turned as it is, dimmed outside a frame
// with a handle at each corner and side. A drag of a handle or of the frame changes the frame, never
// smaller than a few points nor out of the picture; arrows move it, Shift and arrows size it.
// Valider (Enter) writes crop in one step of Annuler, Annuler (Esc) writes nothing, Réinitialiser
// takes the crop out. On a phone the picture stands in from the sides, so that no handle is under
// the system's Back gesture, and Back is Annuler: it never leaves the app with the crop lost
@Composable
internal fun NoteePictureCropper(controls: NoteePictureControls, file: NoteeAttachedFile) {
    val draft = controls.cropDraft ?: return
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = controls.isTouch,
        onBackCompleted = { controls.endCrop() },
    )
    val clearance = rememberGestureClearance(isOn = controls.isTouch, reach = TouchHandleReach)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The menu that opened the mode gives the focus back as it closes: take it after
        runCatching { focus.requestFocus() }
    }
    var held by remember { mutableStateOf<CropHold?>(null) }
    val density = LocalDensity.current
    val label = stringResource(Res.string.composition_crop_frame)
    // The whole picture and its bar fit in the pane, so that a tall photo shows all its handles and
    // Valider: its height is capped there, its width follows its proportions, read off its size
    var ratio by remember { mutableStateOf<Float?>(null) }
    // The picture's size as shown, which the keys size the frame against, as a handle's drag does
    var shown by remember { mutableStateOf(Size.Zero) }
    val minSide = with(density) { MinCropSide.toPx() }
    val paneHeight = controls.dragger?.listCoordinates?.takeIf { it.isAttached }?.size?.height
    val maxWidth = ratio?.let { proportions ->
        paneHeight?.let { with(density) { (it.toDp() - CropBarRoom).coerceAtLeast(MinCropHeight) * proportions } }
    } ?: Dp.Unspecified
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(ratio) { if (ratio != null) runCatching { view.bringIntoView() } }

    Column(Modifier.fillMaxWidth().then(clearance.measure).bringIntoViewRequester(view), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier
                .absolutePadding(left = with(density) { clearance.left.toDp() }, right = with(density) { clearance.right.toDp() })
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .onSizeChanged {
                    if (it.width > 0 && it.height > 0) {
                        ratio = it.width.toFloat() / it.height
                        shown = it.toSize()
                    }
                }
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event -> controls.onCropKey(event.key, event.type == KeyEventType.KeyDown, event.isShiftPressed, file, shown, minSide) }
                .semantics { contentDescription = label }
        ) {
            // A gif is cropped on its first frame, which holds still
            NoteePicture(
                path = file.path,
                look = NoteePictureLook(rotation = file.look.rotation),
                fill = false,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(CornerShapeInSize)),
                animates = false,
            )
            CropFrame(controls, draft, held, onHold = { held = it }, minSide = minSide)
        }
        CropBar(controls, file)
    }
}

// The dim, the frame and its handles over the picture, and the drag that changes it
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CropFrame(
    controls: NoteePictureControls,
    draft: NoteePictureCrop,
    held: CropHold?,
    onHold: (CropHold?) -> Unit,
    minSide: Float,
) {
    val isTouch = controls.isTouch
    val density = LocalDensity.current
    // A finger needs a larger target than the mouse, and a handle it can see under it
    val hitRadius = with(density) { (if (isTouch) TouchHandleReach else 14.dp).toPx() }
    val handleSize = if (isTouch) TouchHandleSize else 14.dp
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    // Light over any picture, in both themes
    val line = Notee.colors.onAccent
    val lit = Notee.colors.accent
    var size by remember { mutableStateOf(Size.Zero) }

    // The drag is read around the handles, which take no press of their own, over the picture and
    // a handle's reach around it: a finger on a corner's handle is half outside the picture
    val reach = hitRadius.roundToInt()
    val pad = Offset(reach.toFloat(), reach.toFloat())
    Box(
        Modifier
            .matchParentSize()
            .onSizeChanged { size = it.toSize() }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * reach, constraints.maxHeight + 2 * reach))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-reach, -reach) }
            }
            .pointerInput(controls) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val box = Size(this.size.width - 2f * reach, this.size.height - 2f * reach)
                    val start = controls.cropDraft ?: return@awaitEachGesture
                    val hold = holdAt(down.position - pad, start, box, hitRadius) ?: return@awaitEachGesture
                    // Past the slop only, so that a finger that only taps does nothing; then the drag
                    // is the frame's, never the list's scroll
                    val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    onHold(hold)
                    try {
                        controls.cropDraft = dragged(start, hold, moved.position - down.position, box, minSide)
                        drag(moved.id) { change ->
                            change.consume()
                            controls.cropDraft = dragged(start, hold, change.position - down.position, box, minSide)
                        }
                    } finally {
                        onHold(null)
                    }
                }
            }
    ) {
        Canvas(Modifier.matchParentSize().padding(with(density) { reach.toDp() })) {
            val frame = androidx.compose.ui.geometry.Rect(
                left = draft.left * size.width,
                top = draft.top * size.height,
                right = (draft.left + draft.width) * size.width,
                bottom = (draft.top + draft.height) * size.height,
            )
            // Dimmed around the frame, in one piece, so that no seam shows where pieces would meet
            clipRect(frame.left, frame.top, frame.right, frame.bottom, clipOp = ClipOp.Difference) { drawRect(scrim) }
            val stroke = 1.5.dp.toPx()
            drawRect(if (held == null) line else lit, frame.topLeft, frame.size, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            // The thirds, while the frame is held, to place it by
            if (held != null) for (third in 1..2) {
                val x = frame.left + frame.width * third / 3
                val y = frame.top + frame.height * third / 3
                drawLine(line.copy(alpha = 0.6f), Offset(x, frame.top), Offset(x, frame.bottom), strokeWidth = 1.dp.toPx())
                drawLine(line.copy(alpha = 0.6f), Offset(frame.left, y), Offset(frame.right, y), strokeWidth = 1.dp.toPx())
            }
        }

        // The handles, in the family of the size grip
        val half = with(density) { handleSize.toPx() / 2 }
        CropHold.entries.filter { it != CropHold.Frame }.forEach { hold ->
            val place = hold.place
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            ((draft.left + draft.width * place.x) * size.width - half).roundToInt() + reach,
                            ((draft.top + draft.height * place.y) * size.height - half).roundToInt() + reach,
                        )
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
                    // The whole reach of a finger around it is the app's, never the Back gesture's
                    .notSystemGestures(outset = with(density) { (hitRadius - half).toDp() })
            ) {
                NoteeRoundControl(size = handleSize, isLit = held == hold || held == CropHold.Frame, label = null) { tint ->
                    Box(Modifier.size(if (isTouch) 8.dp else 5.dp).background(tint, CircleShape))
                }
            }
        }
    }
}

// The handle nearest the press within its reach, else the frame when the press is inside it
private fun holdAt(at: Offset, crop: NoteePictureCrop, box: Size, hitRadius: Float): CropHold? {
    val handles = CropHold.entries.filter { it != CropHold.Frame }.map { hold ->
        val centre = Offset((crop.left + crop.width * hold.place.x) * box.width, (crop.top + crop.height * hold.place.y) * box.height)
        hold to (centre - at).getDistance()
    }
    handles.filter { it.second <= hitRadius }.minByOrNull { it.second }?.let { return it.first }
    val inside = at.x >= crop.left * box.width && at.x <= (crop.left + crop.width) * box.width &&
        at.y >= crop.top * box.height && at.y <= (crop.top + crop.height) * box.height
    return if (inside) CropHold.Frame else null
}

// The frame from start once the pointer moved by delta: the frame moves whole, a handle moves its
// edges; never out of the picture nor smaller than its minimum
private fun dragged(start: NoteePictureCrop, hold: CropHold, delta: Offset, box: Size, minSide: Float): NoteePictureCrop {
    if (box.width <= 0f || box.height <= 0f) return start
    val dx = delta.x / box.width
    val dy = delta.y / box.height
    if (hold == CropHold.Frame) return start.copy(
        left = (start.left + dx).coerceIn(0f, 1f - start.width),
        top = (start.top + dy).coerceIn(0f, 1f - start.height),
    )
    return edged(start, minShareOf(box.width, minSide), minShareOf(box.height, minSide),
        left = if (hold.left) start.left + dx else null,
        top = if (hold.top) start.top + dy else null,
        right = if (hold.right) start.left + start.width + dx else null,
        bottom = if (hold.bottom) start.top + start.height + dy else null,
    )
}

// The least share of a side of the picture the frame keeps: a tenth, and never fewer than minSide
// pixels on a small picture
private fun minShareOf(side: Float, minSide: Float): Float =
    if (side <= 0f) MIN_CROP_SHARE else maxOf(MIN_CROP_SHARE, minSide / side).coerceAtMost(1f)

// The frame with the edges given moved there, each kept inside the picture and the minimum away
// from the edge across
private fun edged(crop: NoteePictureCrop, minWidth: Float, minHeight: Float, left: Float?, top: Float?, right: Float?, bottom: Float?): NoteePictureCrop {
    val oldRight = crop.left + crop.width
    val oldBottom = crop.top + crop.height
    val newLeft = left?.coerceIn(0f, (oldRight - minWidth).coerceAtLeast(0f)) ?: crop.left
    val newTop = top?.coerceIn(0f, (oldBottom - minHeight).coerceAtLeast(0f)) ?: crop.top
    val newRight = right?.coerceIn((crop.left + minWidth).coerceAtMost(1f), 1f) ?: oldRight
    val newBottom = bottom?.coerceIn((crop.top + minHeight).coerceAtMost(1f), 1f) ?: oldBottom
    return NoteePictureCrop(newLeft, newTop, newRight - newLeft, newBottom - newTop)
}

// The keys of the crop mode: Enter is Valider, Esc Annuler, an arrow moves the frame and Shift and
// an arrow sizes it from its right or bottom edge, down to the handles' minimum on the picture as
// shown. True for a key it takes, down and up
private fun NoteePictureControls.onCropKey(
    key: Key, isDown: Boolean, isShift: Boolean, file: NoteeAttachedFile, shown: Size, minSide: Float,
): Boolean {
    val draft = cropDraft ?: return false
    val isArrow = key == Key.DirectionLeft || key == Key.DirectionRight || key == Key.DirectionUp || key == Key.DirectionDown
    val isTaken = isArrow || key == Key.Enter || key == Key.NumPadEnter || key == Key.Escape
    if (!isTaken || !isDown) return isTaken
    when {
        key == Key.Escape -> endCrop()
        key == Key.Enter || key == Key.NumPadEnter -> applyCrop(file)
        isShift -> {
            val dx = when (key) { Key.DirectionRight -> KEY_STEP; Key.DirectionLeft -> -KEY_STEP; else -> 0f }
            val dy = when (key) { Key.DirectionDown -> KEY_STEP; Key.DirectionUp -> -KEY_STEP; else -> 0f }
            cropDraft = edged(draft, minShareOf(shown.width, minSide), minShareOf(shown.height, minSide), left = null, top = null,
                right = if (dx != 0f) draft.left + draft.width + dx else null,
                bottom = if (dy != 0f) draft.top + draft.height + dy else null)
        }
        else -> cropDraft = dragged(draft, CropHold.Frame, Offset(
            when (key) { Key.DirectionRight -> KEY_STEP; Key.DirectionLeft -> -KEY_STEP; else -> 0f },
            when (key) { Key.DirectionDown -> KEY_STEP; Key.DirectionUp -> -KEY_STEP; else -> 0f },
        ), Size(1f, 1f), 0f)
    }
    return true
}

// Valider: the frame written as crop, in one step of Annuler; nothing when it is the crop the
// picture has, and the key taken out when the frame is the whole picture
internal fun NoteePictureControls.applyCrop(file: NoteeAttachedFile) {
    val draft = cropDraft ?: return
    val value = noteePictureCropFrameValue(draft)
    val current = file.look.crop?.let(::noteePictureCropFrameValue)
    if (value != current) uiState?.onPictureKey?.invoke(file, NOTEE_PICTURE_CROP, value)
    endCrop()
}

// Réinitialiser of the crop mode: only crop is taken out, the picture's size and turn stay
internal fun NoteePictureControls.resetCrop(file: NoteeAttachedFile) {
    if (file.look.crop != null) uiState?.onPictureKey?.invoke(file, NOTEE_PICTURE_CROP, null)
    endCrop()
}

// Annuler, Réinitialiser and Valider under the picture, on the card of the menus. Under a narrow
// picture it reaches past the picture's free side, as the picture is aligned
@Composable
private fun CropBar(controls: NoteePictureControls, file: NoteeAttachedFile) {
    NoteeBarUnder(controls.sized?.look?.align) {
        NoteeBarButton(stringResource(Res.string.composition_crop_cancel), isMain = false, isEnabled = true) { controls.endCrop() }
        NoteeBarButton(stringResource(Res.string.composition_crop_reset), isMain = false, isEnabled = file.look.crop != null) {
            controls.resetCrop(file)
        }
        NoteeBarButton(stringResource(Res.string.composition_crop_apply), isMain = true, isEnabled = true) { controls.applyCrop(file) }
    }
}

// A bar of the pictures under them, its middle under theirs: the crop mode's, the framing's
@Composable
internal fun NoteeBarUnder(align: NoteePictureAlign?, content: @Composable RowScope.() -> Unit) {
    val overflow = when (align) {
        NoteePictureAlign.Center -> Alignment.CenterHorizontally
        NoteePictureAlign.Right -> Alignment.End
        NoteePictureAlign.Left, null -> Alignment.Start
    }
    Box(Modifier.fillMaxWidth().padding(top = DefaultPadding * 2), contentAlignment = Alignment.Center) {
        NoteeBarCard(Modifier.wrapContentWidth(overflow, unbounded = true), content = content)
    }
}

// The card of the menus (menuBg, its hairline, its corners and inset; docs/design/menus.md) holding
// words side by side, never narrower than them: the crop bar, the framing's, the picture's sizes
@Composable
internal fun NoteeBarCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(NoteeMenuLook.CornerRadius)
    Row(
        modifier
            .shadow(NoteeBarShadow, shape)
            .background(Notee.colors.menuBg, shape)
            .border(NoteeMenuLook.Border, Notee.colors.menuBorder, shape)
            .padding(NoteeMenuLook.Inset),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// The bar's shadow: the tooltip's, softer than a menu's, since the bar sits in the note
private val NoteeBarShadow = 4.dp

// A word of the bar, lit as a menu's entry (menuLit, its corners, a finger's height on a phone),
// in a menu's words; the main one in the accent. A choice of several shows the chosen one lit, as
// a menu's entry under the pointer, its word heavier
@Composable
internal fun NoteeBarButton(text: String, isMain: Boolean, isEnabled: Boolean, isSelected: Boolean? = null, onClick: () -> Unit) {
    val sizes = LocalNoteeMenuSizes.current
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isPressed by interaction.collectIsPressedAsState()
    val background by animateColorAsState(
        when {
            isMain && (isHovered || isPressed) -> colors.accent.copy(alpha = 0.85f)
            isMain -> colors.accent
            !isEnabled -> Color.Transparent
            isPressed || isSelected == true -> colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.7f)
            isHovered -> colors.menuLit
            else -> colors.menuLit.copy(alpha = 0f)
        },
        tween(NoteeIconButtonLook.FadeMillis),
    )
    val color = when {
        isMain -> colors.onAccent
        !isEnabled -> colors.text.copy(alpha = 0.38f)
        isSelected == false -> colors.textMuted
        else -> colors.text
    }
    Box(
        Modifier
            .height(sizes.entryHeight)
            .clip(RoundedCornerShape(NoteeMenuLook.LitRadius))
            .background(background)
            .hoverable(interaction)
            .then(if (isEnabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .then(if (isSelected != null) Modifier.semantics { selected = isSelected } else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = isEnabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoteeMenuLook.EntryPadding + 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = NoteeStyle().copy(
                fontSize = sizes.labelSize,
                lineHeight = sizes.labelSize * 1.3f,
                letterSpacing = 0.sp,
                fontWeight = if (isMain || isSelected == true) FontWeight.Medium else FontWeight.Normal,
                color = color,
            ),
        )
    }
}
