package com.melanoxy.noteelus.ui.components.items.noteeDialogBox

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.ui.components.fileDrop.filesDropTarget
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val LocalDialogConfirm = compositionLocalOf<(() -> Unit)?> { null }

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
) {

    // On Android the keyboard does not make the dialog's window smaller, it covers its bottom. So
    // the dialog keeps to the room left between the bars and the keyboard, which an empty box
    // padded like the screen behind measures
    val density = LocalDensity.current
    var roomLeft by remember { mutableStateOf(Dp.Infinity) }
    Box(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .onSizeChanged { roomLeft = with(density) { it.height.toDp() } }
    )

    // Short of room, what the buttons are about scrolls above them and the buttons stay in sight.
    // Without room for the buttons and a whole field above them, as on a phone on its side with the
    // keyboard up, all of it scrolls: the field stays in sight as it is typed in, the buttons under it
    val maxHeight = min(LocalAppConfiguration.current.screenHeightInDp * 0.9f, roomLeft)
    var buttonsHeight by remember { mutableStateOf(0.dp) }
    var additionalContentHeight by remember { mutableStateOf(0.dp) }
    val isShortOfRoom = maxHeight < BigPadding * 2 + buttonsHeight + additionalContentHeight

    // What the dialog asks for (its fields, the lines under them) is what the person types in, so it
    // comes before the words above it: with too little room the dialog opens scrolled to it, and
    // again once the room changes, as when the keyboard comes up. The fields and the line under
    // them are in sight whole, the icon and the text above are what scrolls away. Once the room has
    // stopped moving, and not before: what the person scrolls to afterwards is left where it is, as
    // the room does not change then
    val contentInSight = remember { BringIntoViewRequester() }
    val contentScroll = rememberScrollState()
    val dialogScroll = rememberScrollState()
    if (additionalContent != null) LaunchedEffect(maxHeight) {
        delay(ROOM_SETTLES_MILLIS)
        contentInSight.bringIntoView()
    }

    // Only a dialog that takes files has anything to show of them: the others are as they were
    var areFilesOver by remember { mutableStateOf(false) }
    val outline = if (onFilesDropped == null) Color.Transparent
        else animateColorAsState(if (areFilesOver) Notee.colors.accent else Color.Transparent, tween(durationMillis = 150)).value

    Dialog(
        onDismissRequest = { onDismissRequest() },
        // A dialog that takes files is as wide as the window, to take them wherever they land
        properties = if (onFilesDropped == null) DialogProperties() else DialogProperties(usePlatformDefaultWidth = false),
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
                .width(LocalAppConfiguration.current.screenWidthInDp * 0.8f),
            shape = RoundedCornerShape(CornerShapeInSize),
            elevation = CardDefaults.cardElevation(
                defaultElevation = BigElevation
            ),
            colors = CardDefaults.cardColors(
                containerColor = Notee.colors.dialogBg
            ),
            border = if (onFilesDropped == null) null else BorderStroke(DropOutlineWidth, outline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .verticalScroll(dialogScroll)
                    .padding(BigPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {

                Column(
                    modifier = if (isShortOfRoom) Modifier else Modifier
                        .heightIn(max = maxHeight - BigPadding * 2 - buttonsHeight)
                        .verticalScroll(contentScroll),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    // Top Icon (if provided)
                    topCenterImageVector?.let { imageVector ->
                        Icon(
                            imageVector = imageVector,
                            contentDescription = null,
                            modifier = Modifier
                                .size(BigIconSize)
                                .padding(bottom = MediumPadding),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    // Dialog Title
                    dialogTitleResourceId?.let { titleResource ->
                        Text(
                            text = dialogTitleArgument?.let { stringResource(titleResource, it) } ?: stringResource(titleResource),
                            style = NoteeStyle().copy(
                                fontSize = BigTextSize,
                                fontWeight = FontWeight.Bold,
                                // The body text's line height would lay a title on two lines, as a
                                // phone's width does with a container's name, over itself
                                lineHeight = BigTextSize * 1.2,
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = MediumPadding)
                        )
                    }

                    // Dialog Text, or while files are over a dialog that takes them, the line that says so
                    dialogTextResourceId?.let { textResource ->
                        if (onFilesDropped == null) Text(
                            text = stringResource(textResource, dialogTextArgument ?: ""),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = MediumPadding)
                        ) else DialogText(
                            text = stringResource(textResource, dialogTextArgument ?: ""),
                            dropText = if (areFilesOver && dropTextResourceId != null) stringResource(dropTextResourceId) else null,
                        )
                    }

                    // Additional Content
                    additionalContent?.let { content ->
                        Box(
                            modifier = Modifier
                                .padding(vertical = DefaultPadding)
                                .onSizeChanged { additionalContentHeight = with(density) { it.height.toDp() } }
                                .fillMaxWidth()
                                .bringIntoViewRequester(contentInSight)
                        ) {
                            val confirmAction = if (confirmTextResourceId != null && isConfirmEnabled) onConfirmation else null
                            CompositionLocalProvider(LocalDialogConfirm provides confirmAction) {
                                content()
                            }
                        }
                    }
                }

                // Buttons
                Column(
                    modifier = Modifier
                        .onSizeChanged { buttonsHeight = with(density) { it.height.toDp() } }
                        .fillMaxWidth()
                        .padding(top = BigPadding),
                    verticalArrangement = Arrangement.spacedBy(MediumPadding)
                ) {
                    // Confirm Button
                    if (confirmTextResourceId != null) Button(
                        onClick = { onConfirmation() },
                        enabled = isConfirmEnabled,
                        colors = if (isConfirmDestructive) ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            disabledContainerColor = Notee.colors.insetBg,
                            disabledContentColor = Notee.colors.textHint,
                        ) else ButtonDefaults.buttonColors(
                            // The grey of a selector's track: on a white dialog the rest colour of a control does not show
                            disabledContainerColor = Notee.colors.insetBg,
                            disabledContentColor = Notee.colors.textHint,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(CornerShapeInSize)
                    ) {
                        Text(text = confirmText ?: stringResource(confirmTextResourceId))
                    }

                    // Additional Button (if provided)
                    additionalButtonTextResourceId?.let { buttonText ->
                        Button(
                            onClick = { onAdditionalButtonClicked() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(CornerShapeInSize)
                        ) {
                            Text(text = stringResource(buttonText))
                        }
                    }

                    // Dismiss Button (if provided)
                    dismissTextResourceId?.let { dismissText ->
                        TextButton(
                            onClick = { onDismissRequest() },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(dismissText),
                                style = NoteeStyle()
                            )
                        }
                    }
                }
            }
        }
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
private fun DialogText(text: String, dropText: String?) {
    val density = LocalDensity.current
    var height by remember { mutableStateOf(0.dp) }
    Box(
        modifier = Modifier.padding(bottom = MediumPadding).heightIn(min = height),
        contentAlignment = Alignment.Center,
    ) {
        if (dropText == null) {
            Text(
                text = text,
                textAlign = TextAlign.Center,
                modifier = Modifier.onSizeChanged { height = with(density) { it.height.toDp() } },
            )
        } else {
            Text(
                text = dropText,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.accent,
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