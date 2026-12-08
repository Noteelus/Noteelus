package com.melanoxy.noteelus.ui.components.items.noteeDialogBox

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.ui.components.fileDrop.filesDropTarget
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.delay
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_dialog_close
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val LocalDialogConfirm = compositionLocalOf<(() -> Unit)?> { null }

private val DialogCornerRadius = 12.dp
private val ButtonCornerRadius = 8.dp
private val HeaderHorizontalPadding = 18.dp
private val HeaderVerticalPadding = 12.dp
private val BodyHorizontalPadding = 18.dp
private val BodyVerticalPadding = 16.dp
private val FooterHorizontalPadding = 16.dp
private val FooterVerticalPadding = 10.dp

@Composable
fun NoteeDialogBox(
    topCenterImageVector: ImageVector?,
    dialogTitleResourceId: StringResource?,
    dialogTextResourceId: StringResource?,
    dialogTextArgument: String?,
    dismissTextResourceId: StringResource?,
    onDismissRequest: () -> Unit,
    // null: no such button, as while a dialog shows a progress or only why it cannot be done
    confirmTextResourceId: StringResource?,
    onConfirmation: () -> Unit,
    additionalButtonTextResourceId: StringResource?,
    onAdditionalButtonClicked: () -> Unit,
    sideBySideAdditionalButton: Boolean = false,
    // Off while what the dialog asks for is not filled in yet, as two passwords that differ
    isConfirmEnabled: Boolean = true,
    additionalContent: (@Composable () -> Unit)?,
    dialogTitleArgument: String? = null,
    // The confirm button in the error's red, for what cannot be undone by a click
    isConfirmDestructive: Boolean = false,
    // Its own text in place of confirmTextResourceId's, as « Vérification… » while a password is checked
    confirmText: String? = null,
    // Files dragged from the Finder or the Explorer and dropped anywhere on the window while the
    // dialog is open. null: the dialog takes none. While they are over it the dialog's outline
    // shows the accent and dropTextResourceId stands in place of its text
    onFilesDropped: ((List<PlatformFile>) -> Unit)? = null,
    dropTextResourceId: StringResource? = null,
    // Called once the files are handed over: the owner of the dialog closes it, as after a button
    onFilesTaken: () -> Unit = {},
    // Swiss Sheet customization options
    headerIconTint: Color? = null,
    maxWidth: Dp = 420.dp,
    showCloseButton: Boolean = dismissTextResourceId != null,
    footerLeadingContent: (@Composable () -> Unit)? = null,
    stackFooterLeading: Boolean = false,
) {
    // On Android the keyboard does not make the dialog's window smaller, it covers its bottom. So
    // the dialog keeps to the room left between the bars and the keyboard, computed directly from
    // WindowInsets.safeDrawing rather than an empty layout Box so dialogs composed inside
    // scrolling or bounded containers still get the full window height minus bars/keyboard.
    // Window dimensions come from LocalWindowInfo so dialogs work even outside the root App
    // composition (e.g. standalone tests).
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val windowWidth = with(density) { containerSize.width.toDp() }
    val windowHeight = with(density) { containerSize.height.toDp() }
    val safeDrawing = WindowInsets.safeDrawing
    val safeVerticalInsets = with(density) {
        (safeDrawing.getTop(density) + safeDrawing.getBottom(density)).toDp()
    }
    val roomLeft = (windowHeight - safeVerticalInsets).coerceAtLeast(0.dp)

    val maxHeight = min(windowHeight * 0.9f, roomLeft)
    val dialogWidth = min(windowWidth * 0.92f, maxWidth)
    var headerHeight by remember { mutableStateOf(0.dp) }
    var footerHeight by remember { mutableStateOf(0.dp) }
    var additionalContentHeight by remember { mutableStateOf(0.dp) }
    val isShortOfRoom = maxHeight < headerHeight + footerHeight + BodyVerticalPadding * 2 + additionalContentHeight

    val contentInSight = remember { BringIntoViewRequester() }
    val contentScroll = rememberScrollState()
    val dialogScroll = rememberScrollState()
    if (additionalContent != null) LaunchedEffect(maxHeight) {
        delay(ROOM_SETTLES_MILLIS)
        contentInSight.bringIntoView()
    }

    var areFilesOver by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (onFilesDropped != null && areFilesOver) Notee.colors.accent else Notee.colors.menuBorder,
        animationSpec = tween(durationMillis = 150),
    )
    val borderWidth = if (onFilesDropped != null && areFilesOver) DropOutlineWidth else 1.dp

    val hasHeader = dialogTitleResourceId != null || topCenterImageVector != null
    val hasFooter = confirmTextResourceId != null ||
        dismissTextResourceId != null ||
        additionalButtonTextResourceId != null ||
        footerLeadingContent != null

    Dialog(
        onDismissRequest = { onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FilesDropZone(
            onFilesDropped = onFilesDropped,
            onFilesOver = { areFilesOver = it },
            onFilesTaken = onFilesTaken,
            onDismissRequest = onDismissRequest,
        ) {
            Card(
                modifier = Modifier
                    .wrapContentHeight()
                    .heightIn(max = maxHeight)
                    .width(dialogWidth),
                shape = RoundedCornerShape(DialogCornerRadius),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
                border = BorderStroke(borderWidth, borderColor),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .verticalScroll(dialogScroll),
                ) {
                    // Zone 1: Swiss Sheet Header Strip
                    if (hasHeader) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = HeaderHorizontalPadding, vertical = HeaderVerticalPadding),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    topCenterImageVector?.let { imageVector ->
                                        val iconTint = headerIconTint
                                            ?: if (isConfirmDestructive) Notee.colors.error else Notee.colors.textMuted
                                        Icon(
                                            imageVector = imageVector,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = iconTint,
                                        )
                                        if (dialogTitleResourceId != null) {
                                            Spacer(Modifier.width(9.dp))
                                        }
                                    }
                                    dialogTitleResourceId?.let { titleResource ->
                                        val titleText = dialogTitleArgument?.let { stringResource(titleResource, it) }
                                            ?: stringResource(titleResource)
                                        Text(
                                            text = titleText,
                                            style = NoteeStyle().copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 20.sp,
                                                color = Notee.colors.text,
                                            ),
                                            textAlign = TextAlign.Start,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (showCloseButton) {
                                    Spacer(Modifier.width(8.dp))
                                    HeaderCloseButton(onClick = onDismissRequest)
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
                        }
                    }

                    // Zone 2: Scrollable Body
                    Column(
                        modifier = if (isShortOfRoom) {
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = BodyHorizontalPadding, vertical = BodyVerticalPadding)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = (maxHeight - headerHeight - footerHeight).coerceAtLeast(0.dp))
                                .verticalScroll(contentScroll)
                                .padding(horizontal = BodyHorizontalPadding, vertical = BodyVerticalPadding)
                        },
                        horizontalAlignment = Alignment.Start,
                    ) {
                        dialogTextResourceId?.let { textResource ->
                            val bodyBottomPadding = if (additionalContent != null) 12.dp else 0.dp
                            if (onFilesDropped == null) {
                                Text(
                                    text = stringResource(textResource, dialogTextArgument ?: ""),
                                    style = NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        lineHeight = 19.sp,
                                        color = Notee.colors.textMuted,
                                    ),
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = bodyBottomPadding),
                                )
                            } else {
                                DialogText(
                                    text = stringResource(textResource, dialogTextArgument ?: ""),
                                    dropText = if (areFilesOver && dropTextResourceId != null) stringResource(dropTextResourceId) else null,
                                    bottomPadding = bodyBottomPadding,
                                )
                            }
                        }

                        additionalContent?.let { content ->
                            Box(
                                modifier = Modifier
                                    .onSizeChanged { additionalContentHeight = with(density) { it.height.toDp() } }
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(contentInSight),
                            ) {
                                val confirmAction = if (confirmTextResourceId != null && isConfirmEnabled) onConfirmation else null
                                CompositionLocalProvider(LocalDialogConfirm provides confirmAction) {
                                    content()
                                }
                            }
                        }
                    }

                    // Zone 3: Tinted Footer Bar
                    if (hasFooter) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { footerHeight = with(density) { it.height.toDp() } },
                        ) {
                            HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Notee.colors.headerBg)
                                    .padding(horizontal = FooterHorizontalPadding, vertical = FooterVerticalPadding),
                            ) {
                                DialogFooterActions(
                                    dialogWidth = dialogWidth,
                                    dismissTextResourceId = dismissTextResourceId,
                                    onDismissRequest = onDismissRequest,
                                    confirmTextResourceId = confirmTextResourceId,
                                    confirmText = confirmText,
                                    isConfirmEnabled = isConfirmEnabled,
                                    isConfirmDestructive = isConfirmDestructive,
                                    onConfirmation = onConfirmation,
                                    additionalButtonTextResourceId = additionalButtonTextResourceId,
                                    onAdditionalButtonClicked = onAdditionalButtonClicked,
                                    sideBySideAdditionalButton = sideBySideAdditionalButton,
                                    footerLeadingContent = footerLeadingContent,
                                    stackFooterLeading = stackFooterLeading,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCloseButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isHovered) Notee.colors.menuLit else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = NoteeIconPack.X,
            contentDescription = stringResource(Res.string.a11y_dialog_close),
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun DialogFooterActions(
    dialogWidth: Dp,
    dismissTextResourceId: StringResource?,
    onDismissRequest: () -> Unit,
    confirmTextResourceId: StringResource?,
    confirmText: String?,
    isConfirmEnabled: Boolean,
    isConfirmDestructive: Boolean,
    onConfirmation: () -> Unit,
    additionalButtonTextResourceId: StringResource?,
    onAdditionalButtonClicked: () -> Unit,
    sideBySideAdditionalButton: Boolean = false,
    footerLeadingContent: (@Composable () -> Unit)?,
    stackFooterLeading: Boolean,
) {
    val actionButtons: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dismissTextResourceId?.let { dismissText ->
                DismissActionButton(
                    label = stringResource(dismissText),
                    onClick = onDismissRequest,
                )
            }
            if (confirmTextResourceId != null) {
                ConfirmActionButton(
                    label = confirmText ?: stringResource(confirmTextResourceId),
                    enabled = isConfirmEnabled,
                    isDestructive = isConfirmDestructive,
                    showEnterHint = platformIsDesktop() && confirmText == null && !isConfirmDestructive,
                    onClick = onConfirmation,
                )
            }
        }
    }

    when {
        additionalButtonTextResourceId != null && sideBySideAdditionalButton && dialogWidth >= 430.dp -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryDialogOutlineButton(
                    label = stringResource(additionalButtonTextResourceId),
                    onClick = onAdditionalButtonClicked,
                    fillWidth = false,
                )
                actionButtons()
            }
        }
        additionalButtonTextResourceId != null -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (footerLeadingContent != null) {
                    Box(Modifier.fillMaxWidth()) { footerLeadingContent() }
                }
                SecondaryDialogOutlineButton(
                    label = stringResource(additionalButtonTextResourceId),
                    onClick = onAdditionalButtonClicked,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actionButtons()
                }
            }
        }
        footerLeadingContent != null && (stackFooterLeading || dialogWidth < 380.dp) -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.fillMaxWidth()) { footerLeadingContent() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actionButtons()
                }
            }
        }
        footerLeadingContent != null -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    footerLeadingContent()
                }
                actionButtons()
            }
        }
        else -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actionButtons()
            }
        }
    }
}

@Composable
private fun SecondaryDialogOutlineButton(
    label: String,
    onClick: () -> Unit,
    fillWidth: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = ButtonDefaults.MinHeight)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = RoundedCornerShape(ButtonCornerRadius),
        border = BorderStroke(1.dp, Notee.colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Notee.colors.dialogBg,
            contentColor = Notee.colors.text,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
        )
    }
}

@Composable
private fun DismissActionButton(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = ButtonDefaults.MinHeight)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = RoundedCornerShape(ButtonCornerRadius),
        border = BorderStroke(1.dp, Notee.colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Notee.colors.dialogBg,
            contentColor = Notee.colors.text,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
        )
    }
}

@Composable
private fun ConfirmActionButton(
    label: String,
    enabled: Boolean,
    isDestructive: Boolean,
    showEnterHint: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (isDestructive) Notee.colors.error else Notee.colors.accent
    val contentColor = if (isDestructive) Notee.colors.onError else Notee.colors.onAccent
    val disabledBg = if (Notee.colors.isDark) Notee.colors.border else Notee.colors.text.copy(alpha = 0.09f)
    val disabledFg = if (Notee.colors.isDark) Notee.colors.textMuted.copy(alpha = 0.78f) else Notee.colors.textMuted
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = disabledBg,
            disabledContentColor = disabledFg,
        ),
        modifier = Modifier
            .heightIn(min = ButtonDefaults.MinHeight)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
        shape = RoundedCornerShape(ButtonCornerRadius),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = LocalContentColor.current,
            ),
        )
        if (showEnterHint) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "↵",
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = LocalContentColor.current.copy(alpha = if (enabled) 0.72f else 0.45f),
                ),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

// How long the room a dialog has stays the same before it scrolls to what it asks for: a keyboard
// takes a quarter of a second to come up
private const val ROOM_SETTLES_MILLIS = 120L

// The outline of a dialog that takes files, which only shows while they are over it
private val DropOutlineWidth = 2.dp

// The dialog's text. Over a dialog that takes files, the line that says so stands in its place, in
// the accent and in as much room, so that the dialog does not change size under the files
@Composable
private fun DialogText(text: String, dropText: String?, bottomPadding: Dp) {
    val density = LocalDensity.current
    var height by remember { mutableStateOf(0.dp) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
            .heightIn(min = height),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (dropText == null) {
            Text(
                text = text,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 19.sp,
                    color = Notee.colors.textMuted,
                ),
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { height = with(density) { it.height.toDp() } },
            )
        } else {
            Text(
                text = dropText,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 19.sp,
                    color = Notee.colors.accent,
                ),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// What takes the files dropped on a dialog: the whole window, since the dialog covers the note it
// was opened for. Without onFilesDropped, the content as it is
@Composable
private fun FilesDropZone(
    onFilesDropped: ((List<PlatformFile>) -> Unit)?,
    onFilesOver: (Boolean) -> Unit,
    onFilesTaken: () -> Unit,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (onFilesDropped == null) {
        content()
        return
    }
    var card by remember { mutableStateOf(Rect.Zero) }
    val dismiss by rememberUpdatedState(onDismissRequest)
    Box(
        modifier = Modifier.fillMaxSize()
            .filesDropTarget(
                canDrop = { true },
                onMove = { onFilesOver(true) },
                onExit = { onFilesOver(false) },
                onDrop = { files, _ ->
                    onFilesOver(false)
                    onFilesDropped(files)
                    onFilesTaken()
                },
            )
            // The dialog's content is the whole window now, so that the system finds nothing outside
            // it to dismiss on: a tap beside the card, on the dimmed window, does
            .pointerInput(Unit) { detectTapGestures { at -> if (!card.contains(at)) dismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.onGloballyPositioned { card = it.boundsInParent() }) { content() }
    }
}
