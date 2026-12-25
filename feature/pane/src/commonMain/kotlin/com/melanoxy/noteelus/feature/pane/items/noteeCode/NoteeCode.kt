package com.melanoxy.noteelus.feature.pane.items.noteeCode

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.code.utils.highlightSearchText
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Copy
import com.melanoxy.noteelus.core.designsystem.theme.LocalDrawsPdf
import com.melanoxy.noteelus.core.notee.noteeCodeHtml
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.feature.pane.LocalPaneSearch
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.NoteeShownTextController
import com.melanoxy.noteelus.feature.pane.NoteeCopiedPaneSelection
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextField
import com.melanoxy.noteelus.feature.pane.writeRichToClipboard
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.LocalEditorFont
import com.melanoxy.noteelus.core.designsystem.theme.LocalPaneLineSpacing
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_code_copied
import com.melanoxy.noteelus.core.resources.composition_code_copy
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// A ``` block of the note: its lines as typed, in the font of the editor, and under them the hint
// it may have
@Composable
fun NoteeCode(
    modifier: Modifier = Modifier,
    code: AnnotatedString,
    hint: StringResource? = null,
    // What typing in it writes, null when it is read-only, as a component of a newer version
    editing: NoteeShownEditing? = null,
    menuKey: String? = null,
) {
    val lineSpacing = LocalPaneLineSpacing.current
    val editorFont = LocalEditorFont.current
    val forExport = LocalPictureLoads.current != null || LocalDrawsPdf.current

    if (editing != null) {
        val controller = remember { NoteeShownTextController() }
        val paneSelection = LocalPaneSelection.current
        // Typed in as plain text, in the same box and font as at rest
        NoteeCodeBox(
            modifier = modifier.fillMaxWidth(),
            codeText = code.text,
            forExport = forExport,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                    .pointerInput(controller, paneSelection) {
                        detectTapGestures {
                            if (!controller.isEditing) {
                                paneSelection?.clear()
                                controller.startEditingAt()
                            }
                        }
                    }
                    .padding(MediumPadding),
            ) {
                NoteeShownTextField(
                    modifier = Modifier.fillMaxWidth(),
                    text = code,
                    style = EditorStyle(font = editorFont, lineSpacing = lineSpacing).copy(color = Notee.colors.text, fontWeight = FontWeight.Normal),
                    editing = editing,
                    menuKey = menuKey,
                    controller = controller,
                )
            }
        }
        return
    }

    val activeSearch = LocalPaneSearch.current?.activeSearch
    val displayed = if (activeSearch == null || activeSearch.searchText.isBlank()) code else remember(code, activeSearch) {
        highlightSearchText(
            baseAnnotatedString = code,
            searchOptions = activeSearch.searchOptions,
            searchText = activeSearch.searchText,
            theme = activeSearch.theme,
            selectedMatchIndex = -1,
        ).annotatedString
    }

    Column(modifier = modifier.fillMaxWidth()) {
        NoteeCodeBox(
            modifier = Modifier.fillMaxWidth(),
            codeText = code.text,
            forExport = forExport,
        ) {
            SelectionContainer {
                Text(
                    modifier = Modifier.fillMaxWidth()
                        .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                        .padding(MediumPadding),
                    text = displayed,
                    style = EditorStyle(font = editorFont, lineSpacing = lineSpacing).copy(
                        color = Notee.colors.text,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }

        if (hint != null) {
            SelectionContainer {
                Text(
                    modifier = Modifier.padding(horizontal = MediumPadding),
                    text = stringResource(hint),
                    style = NoteeStyle().copy(
                        color = Notee.colors.textFaded,
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }
    }
}

@Composable
private fun NoteeCodeBox(
    modifier: Modifier,
    codeText: String,
    forExport: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    var isHovered by remember { mutableStateOf(false) }
    var copyCount by remember { mutableIntStateOf(0) }
    var justCopied by remember { mutableStateOf(false) }
    LaunchedEffect(copyCount) {
        if (copyCount > 0) {
            justCopied = true
            delay(1500L)
            justCopied = false
        }
    }
    val latestCode by rememberUpdatedState(codeText)
    val clipboardManager = LocalClipboardManager.current
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()

    Box(
        modifier = modifier.then(
            if (forExport) Modifier else Modifier.pointerInput(Unit) {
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
        )
    ) {
        content()
        if (!forExport && codeText.isNotEmpty()) {
            CodeCopyButton(
                visible = isHovered || justCopied,
                copied = justCopied,
                onCopy = {
                    NoteeCopiedPaneSelection.clear()
                    writeRichToClipboard(latestCode, noteeCodeHtml(latestCode), systemClipboard, clipboardManager)
                    copyCount++
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            )
        }
    }
}

@Composable
private fun CodeCopyButton(
    visible: Boolean,
    copied: Boolean,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(160))
    if (!visible && alpha <= 0f) return

    val interactionSource = remember { MutableInteractionSource() }
    val isButtonHovered by interactionSource.collectIsHoveredAsState()
    val isButtonPressed by interactionSource.collectIsPressedAsState()
    val lit = Notee.colors.menuLit
    val targetBg = when {
        isButtonPressed -> lit.copy(alpha = lit.alpha * 2f)
        isButtonHovered -> lit.copy(alpha = lit.alpha * 1.3f)
        else -> lit.copy(alpha = 0f)
    }
    val bg by animateColorAsState(targetBg, tween(150))
    val tint by animateColorAsState(
        targetValue = when {
            copied -> Notee.colors.accent
            isButtonHovered -> Notee.colors.icon.copy(alpha = 0.85f)
            else -> Notee.colors.icon.copy(alpha = 0.42f)
        },
        animationSpec = tween(150),
    )
    val shape = RoundedCornerShape(6.dp)
    val labelRes = if (copied) Res.string.composition_code_copied else Res.string.composition_code_copy
    val label = stringResource(labelRes)

    NoteeTooltip(modifier = modifier, labelResourceId = labelRes) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .alpha(alpha)
                .clip(shape)
                .background(bg, shape)
                .hoverable(interactionSource)
                .pointerHoverIcon(PointerIcon.Hand)
                .focusProperties { canFocus = false }
                .semantics { contentDescription = label }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onCopy,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(targetState = copied, animationSpec = tween(140)) { isCopied ->
                Icon(
                    imageVector = if (isCopied) Icons.Filled.Check else ActionbarIconPack.Copy,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
