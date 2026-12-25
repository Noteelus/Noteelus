package com.melanoxy.noteelus.feature.pane.items.noteeDetails

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.feature.pane.NoteeInlineText
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextController
import com.melanoxy.noteelus.feature.pane.NoteeShownTextField
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_details_close
import com.melanoxy.noteelus.core.resources.composition_details_open
import com.melanoxy.noteelus.core.resources.composition_details_title
import org.jetbrains.compose.resources.stringResource

// How deep a section is in other sections: a section inside another is drawn a little quieter
private val LocalDetailsDepth = compositionLocalOf { 0 }
private const val DetailsDoubleClickMaxMillis = 300L

// A :::details section: a row with its title and an arrow, which a click opens or closes and a
// double click on its title edits, then what it holds while it is open. A section with no title is
// called Détails.
//
// Open or closed it is one container, in the call-outs' and code blocks' family: a rounded outline
// around the header bar and what it holds, so that the eye sees where the section ends. Closed, the
// outline is the header's own, so nothing moves when it opens; open, the header's lower corners are
// square against the body, whose words start under the title's
@Composable
fun NoteeDetails(
    modifier: Modifier = Modifier,
    title: AnnotatedString?,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    // What typing in its title writes, null when it is read-only
    titleEditing: NoteeShownEditing? = null,
    menuKey: String? = null,
    onEmptyBodyClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {

    val depth = LocalDetailsDepth.current
    val shape = RoundedCornerShape(CornerShapeInSize)
    val outline = Notee.colors.borderSoft.let { if (depth == 0) it else it.copy(alpha = it.alpha * 0.6f) }
    val headerFill = if (depth == 0) Notee.colors.insetBg else Notee.colors.insetBgSoft

    // Only the header is cut to the shape: what the body holds may draw past it, as the pane's
    // « + » under a section's last block does
    val headerShape = if (isOpen) RoundedCornerShape(topStart = CornerShapeInSize, topEnd = CornerShapeInSize) else shape
    val openOrCloseLabel = stringResource(if (isOpen) Res.string.composition_details_close else Res.string.composition_details_open)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(DetailsOutline, outline, shape)
    ) {

        val titleController = if (titleEditing != null) remember { NoteeShownTextController() } else null
        val isEditingTitle = titleController?.isEditing == true
        val latestIsOpen by rememberUpdatedState(isOpen)
        val latestOnOpenChange by rememberUpdatedState(onOpenChange)
        val latestIsEditingTitle by rememberUpdatedState(isEditingTitle)
        val paneSelection = LocalPaneSelection.current
        val isTouch = LocalPaneIsTouch.current ?: !platformIsDesktop()
        val scope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current
        var headerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val caretRightEdgePx = with(LocalDensity.current) { (MediumPadding + SmallIconSize + MediumPadding / 2).toPx() }

        val headerModifier = Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .background(headerFill)
            .then(
                if (titleController == null) {
                    Modifier.clickable(
                        onClickLabel = openOrCloseLabel,
                        role = Role.Button
                    ) { onOpenChange(!isOpen) }
                } else {
                    Modifier
                        .onGloballyPositioned { headerCoords = it }
                        .pointerHoverIcon(if (isEditingTitle) PointerIcon.Default else PointerIcon.Hand)
                        .semantics {
                            if (!isEditingTitle) {
                                role = Role.Button
                                onClick(label = openOrCloseLabel) {
                                    latestOnOpenChange(!latestIsOpen)
                                    true
                                }
                            }
                        }
                        .pointerInput(titleController, caretRightEdgePx, isTouch) {
                            val doubleTapSlop = maxOf(viewConfiguration.touchSlop, if (isTouch) 36.dp.toPx() else 12.dp.toPx())
                            val doubleClickWindow = minOf(viewConfiguration.doubleTapTimeoutMillis, if (isTouch) 400L else DetailsDoubleClickMaxMillis)
                            var lastTapUptime = 0L
                            var lastTapPos = Offset.Unspecified
                            var openBeforeLastTap = false
                            var pendingToggleJob: Job? = null
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val isSecondaryOrTertiary = currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed
                                val isMouseShift = down.type == PointerType.Mouse && currentEvent.keyboardModifiers.isShiftPressed
                                if (isSecondaryOrTertiary || isMouseShift) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    return@awaitEachGesture
                                }
                                val isOnCaret = down.position.x < caretRightEdgePx
                                val up = waitForUpOrCancellation()
                                if (up == null) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    return@awaitEachGesture
                                }
                                val isDragging = paneSelection?.isDraggingSelection == true
                                val isLongPress = up.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                                val movedPastSlop = (up.position - down.position).getDistance() >= viewConfiguration.touchSlop
                                if (isDragging || isLongPress || movedPastSlop) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    return@awaitEachGesture
                                }
                                if (latestIsEditingTitle) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    if (isOnCaret) {
                                        focusManager.clearFocus()
                                        latestOnOpenChange(!latestIsOpen)
                                    }
                                    return@awaitEachGesture
                                }
                                if (isOnCaret) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    latestOnOpenChange(!latestIsOpen)
                                    return@awaitEachGesture
                                }
                                val windowPos = headerCoords?.takeIf { it.isAttached }?.localToWindow(up.position)
                                if (windowPos != null && titleController.hasLinkAt(windowPos)) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    return@awaitEachGesture
                                }
                                val isDouble = lastTapPos != Offset.Unspecified &&
                                    (up.position - lastTapPos).getDistance() < doubleTapSlop &&
                                    up.uptimeMillis - lastTapUptime < doubleClickWindow
                                if (isDouble) {
                                    pendingToggleJob?.cancel()
                                    pendingToggleJob = null
                                    lastTapPos = Offset.Unspecified
                                    if (!isTouch) latestOnOpenChange(openBeforeLastTap)
                                    paneSelection?.clear()
                                    titleController.startEditingAt(windowPos)
                                } else {
                                    lastTapUptime = up.uptimeMillis
                                    lastTapPos = up.position
                                    openBeforeLastTap = latestIsOpen
                                    if (isTouch) {
                                        pendingToggleJob?.cancel()
                                        pendingToggleJob = scope.launch {
                                            delay(220L)
                                            lastTapPos = Offset.Unspecified
                                            latestOnOpenChange(!latestIsOpen)
                                        }
                                    } else {
                                        latestOnOpenChange(!latestIsOpen)
                                    }
                                }
                            }
                        }
                }
            )
            .padding(MediumPadding)

        Row(
            modifier = headerModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {

            // It points down while the section is open
            Icon(
                modifier = Modifier.size(SmallIconSize).rotate(if (isOpen) 90f else 0f),
                imageVector = NoteeIconPack.CaretRight,
                contentDescription = null,
                tint = Notee.colors.text
            )

            Spacer(modifier = Modifier.width(MediumPadding))

            // A section with no title is called Détails, where a typed title goes. A click on the
            // title bar opens or closes the section, and a double click opens title editing
            val placeholder = AnnotatedString(stringResource(Res.string.composition_details_title))
            val style = NoteeStyle().copy(color = Notee.colors.text)
            if (titleEditing != null) Box(modifier = Modifier.weight(1f)) {
                NoteeShownTextField(
                    modifier = Modifier.fillMaxWidth(),
                    text = title ?: AnnotatedString(""),
                    style = style,
                    editing = titleEditing,
                    menuKey = menuKey,
                    placeholder = placeholder,
                    activateOnSingleTap = false,
                    controller = titleController,
                )
            } else NoteeInlineText(
                modifier = Modifier.weight(1f),
                text = title ?: placeholder,
                style = style
            )

        }

        if (isOpen) Column(
            modifier = Modifier
                .fillMaxWidth()
                .let {
                    if (onEmptyBodyClick != null) {
                        it.testTag(com.melanoxy.noteelus.feature.pane.PANE_DETAILS_EMPTY_BODY_TAG)
                            .pointerHoverIcon(PointerIcon.Text)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onEmptyBodyClick,
                            )
                    } else {
                        it
                    }
                }
                .padding(
                    start = MediumPadding + SmallIconSize + MediumPadding,
                    end = DetailsBodyEnd,
                    top = MediumPadding,
                    bottom = DetailsBodyBottom,
                )
        ) {
            CompositionLocalProvider(LocalDetailsDepth provides depth + 1) { content() }
        }

    }

}

// The section's outline, and the room after its body's words and under them
val DetailsOutline = 1.dp
private val DetailsBodyEnd = 12.dp
// As much as above the body, so that it sits in the middle; the gap under the section, where the
// pane shows its « + », starts under the outline
val DetailsBodyBottom = 8.dp
