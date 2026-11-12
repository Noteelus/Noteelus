package com.melanoxy.noteelus.ui.components.items

import com.melanoxy.noteelus.ui.components.utils.NoSuggestions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.melanoxy.noteelus.ui.components.items.linkField.NoteeLinkField
import com.melanoxy.noteelus.ui.screens.editor.EditorLinkField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.melanoxy.noteelus.data.local.domain.model.isPasteKey
import com.melanoxy.noteelus.ui.components.fileDrop.filesDropTarget
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.screens.composition.landingLine
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.melanoxy.noteelus.ui.components.codeDetector.utils.EditorBandTag
import com.melanoxy.noteelus.ui.components.items.editorSuggestions.EditorSuggestionMenu
import com.melanoxy.noteelus.ui.components.items.editorSuggestions.EditorSuggestions
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import com.melanoxy.noteelus.ui.theme.Notee
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.TextMetrics
import com.melanoxy.noteelus.data.local.domain.model.toShortcut
import com.melanoxy.noteelus.ui.components.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.VerticalScrollbar
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.components.utils.LocalSoftKeyboardInUse
import androidx.compose.runtime.collectAsState
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MaxPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.EditorStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.utils.platformIsDesktop


@Composable
fun TextFieldWithLineCount(
    modifier: Modifier = Modifier,
    bufferId: Long,
    textFieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onKeyShortcutPressed: (KeyShortcut) -> Unit,
    // The field of whichever note is open, for the screen to give it the focus. The field it
    // focuses is still that of the note before when a note is on its way: the new one then
    // takes the focus over, as below
    focusRequester: FocusRequester = remember { FocusRequester() },
    showLineNumbers: Boolean = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value?.isEditorShowLineNumber ?: true,
    editorFont: EditorFont = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value?.editorFont ?: EditorFont.Mono,
    editorLineSpacing: Float = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value?.editorLineSpacing ?: EDITOR_LINE_SPACING_DEFAULT,
    // Réglages' typewriter mode: the line being written stays in the middle of the editor
    typewriterMode: Boolean = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value?.typewriterMode ?: false,
    // Held by the screen, for the pane beside it to scroll with the note
    scrollState: ScrollState = rememberScrollState(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    // The choices at the caret while a formula or a construct is typed: a menu there, and its keys
    suggestions: EditorSuggestions? = null,
    // The link field open on the selection, at its first line, and what Enter and Esc do in it
    linkField: EditorLinkField? = null,
    onLinkFieldConfirm: (label: String, address: String) -> Unit = { _, _ -> },
    onLinkFieldDismiss: () -> Unit = {},
    // Files dragged from the system: whether the note takes them now, and the drop at a line
    // boundary of this text. The line they would land at shows while they are over the field
    acceptsFiles: () -> Boolean = { false },
    onDropFiles: (files: List<PlatformFile>, text: String, offset: Int) -> Unit = { _, _, _ -> },
    fileDrop: EditorFileDrop = remember { EditorFileDrop() },
    // Cmd+V or Ctrl+V: true when files or a picture copied went into the note, and the field pastes nothing
    onPasteFiles: () -> Boolean = { false },
) {

    val editorStyle = EditorStyle(font = editorFont, lineSpacing = editorLineSpacing)

    //var enablePressToScroll by remember { mutableStateOf(false) }
    var isScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { isScrollInProgress = it }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isDragging by interactionSource.collectIsDraggedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val indicatorAlpha by animateFloatAsState(if (isDragging || isHovered) 1f else 0f)
    val scrollbarAlpha = remember { Animatable(0f) }

    LaunchedEffect(isDragging, isHovered, isScrollInProgress) {
        launch {
            if (isDragging || isHovered || isScrollInProgress) {
                scrollbarAlpha.animateTo(1f)
            } else {
                delay(1000L)
                scrollbarAlpha.animateTo(0f)
            }
        }
    }

    val (lineCount, setLineCount) = remember { mutableStateOf(0) }
    // The screen line each line of the note starts on: a line wrapped over several screen lines has
    // one number. An equal list keeps the one held, so that the numbers are not composed again
    val (noteLineStarts, setNoteLineStarts) = remember { mutableStateOf(listOf(0)) }
    val (lineHeight, setLineHeight) = remember { mutableStateOf(0f) }
    val (currentLine, setCurrentLine) = remember { mutableStateOf(0) }
    val textLayoutResultState = remember { mutableStateOf<TextLayoutResult?>(null) }
    var isFieldFocused by remember { mutableStateOf(false) }
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current
    val keyboardInUse = LocalSoftKeyboardInUse.current
    var keyboardOpenLast by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val windowInfo = LocalWindowInfo.current

    // Back closes the keyboard of a phone but leaves the field focused: the focus goes too, or
    // the keyboard would come back on its own. Only when it closes: a tap focuses the field
    // a few frames before its keyboard opens. And only with the window focused: leaving the
    // app closes the keyboard too, and it opens again on the way back. And only when the
    // keyboard is still the one that was open: switching to Google Voice Typing closes Gboard
    // first, and the caret stays in the note for the words it writes
    LaunchedEffect(isSoftKeyboardOpen) {
        if (isSoftKeyboardOpen == true) keyboardOpenLast = keyboardInUse()
        val isASwitch = keyboardInUse() != keyboardOpenLast
        if (isSoftKeyboardOpen == false && isFieldFocused && windowInfo.isWindowFocused && !isASwitch) {
            focusManager.clearFocus()
        }
    }

    val textMeasurer = rememberTextMeasurer()
    //val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    val lineNumberMetrics = with(LocalDensity.current) {
        val textLayoutResult = textMeasurer.measure(
            text = AnnotatedString((noteLineStarts.size).toString()),
            style = editorStyle
        )

        TextMetrics(
            width = textLayoutResult.size.width.toDp(),
            height = textLayoutResult.size.height.toDp()
        )
    }

    val totalLineSpacing = with(LocalDensity.current) {
        lineHeight.toDp()
    }

    textLayoutResultState.value?.let { textLayoutResult ->
        val cursorPosition = textFieldValue.selection.start
        setCurrentLine(textLayoutResult.getLineForOffset(cursorPosition))
    }

    // Auto-scroll handling
    /*LaunchedEffect(textFieldValue.selection, textLayoutResultState.value) {
        textLayoutResultState.value?.let { textLayoutResult ->
            val cursorPosition = textFieldValue.selection.start
            val cursorLine = textLayoutResult.getLineForOffset(cursorPosition)

            // Get the pixel position of the current line
            val lineTop = textLayoutResult.getLineTop(cursorLine)
            //val lineHeight = lineNumberMetrics.height

            // Calculate target scroll position
            val visibleHeight = scrollState.maxValue
            val currentScroll = scrollState.value
            val targetScroll = (lineTop - (visibleHeight / 2) + lineHeight)
                .toInt()
                .coerceIn(0, scrollState.maxValue)

            // Only scroll if needed
            if (targetScroll != currentScroll) {
                scope.launch {
                    scrollState.animateScrollTo(targetScroll)
                }
            }
        }
    }*/
    // The text the last scroll saw: typewriter mode centres the line only when the text changes,
    // so a click or an arrow key moves the caret without moving the page
    var textAtLastScroll by remember { mutableStateOf(textFieldValue.text) }
    // On the desktop, a field that starts scrolled was put back where the user left it, after the
    // lock or the pane shown alone: it stays there, though the caret is out of sight, until the
    // caret moves or the text changes. Its layouts while the split slides in move nothing. A phone
    // keeps bringing the caret back in sight, as it always did
    val startsScrolled = remember { platformIsDesktop() && scrollState.value > 0 }
    val startedWith = remember { textFieldValue.text to textFieldValue.selection }
    LaunchedEffect(textFieldValue.selection, textLayoutResultState.value) {
        textLayoutResultState.value?.let { textLayoutResult ->
            if (startsScrolled && startedWith == (textFieldValue.text to textFieldValue.selection)) return@let
            val cursorPosition = textFieldValue.selection.start
            val cursorLine = textLayoutResult.getLineForOffset(cursorPosition)

            // Get the pixel position of the current line
            val lineTop = textLayoutResult.getLineTop(cursorLine)
            val lineBottom = textLayoutResult.getLineBottom(cursorLine)

            val textChanged = textFieldValue.text != textAtLastScroll
            textAtLastScroll = textFieldValue.text
            if (typewriterMode && textChanged) {
                val target = ((lineTop + lineBottom) / 2 - scrollState.viewportSize / 2f).toInt()
                    .coerceIn(0, scrollState.maxValue)
                if (target != scrollState.value) scope.launch { scrollState.animateScrollTo(target) }
                return@let
            }

            // Get viewport dimensions
            val viewportHeight = scrollState.maxValue + scrollState.viewportSize
            val visibleTop = scrollState.value
            val visibleBottom = scrollState.value + scrollState.viewportSize

            // Check if line is outside visible area
            val isLineAboveView = lineTop < visibleTop
            val isLineBelowView = lineBottom > visibleBottom

            if (isLineAboveView || isLineBelowView) {
                // If line is above view, scroll to put it at the top with some padding
                val targetScroll = when {
                    isLineAboveView -> (lineTop - 50f).toInt()
                    else -> (lineBottom - scrollState.viewportSize + 50f).toInt()
                }.coerceIn(0, scrollState.maxValue)

                scope.launch {
                    scrollState.animateScrollTo(targetScroll)
                }
            }
        }
    }

    // The choices as a menu, at the word being typed, while its line is in sight: scrolled away, the
    // menu goes with it until it comes back, and its keys go to the note meanwhile
    val menuWord = suggestions?.takeIf { !it.asChips }?.let { shown ->
        textLayoutResultState.value?.takeIf { it.layoutInput.text.text == textFieldValue.text }
            ?.getCursorRect(shown.suggestions.trigger.from.coerceIn(0, textFieldValue.text.length))
            ?.takeIf { it.bottom > scrollState.value && it.top < scrollState.value + scrollState.viewportSize }
    }
    val menu = suggestions?.takeIf { menuWord != null }

    val takeShortcut: (KeyEvent) -> Boolean = { keyEvent ->
        val shortcut = keyEvent.toShortcut()
        if (shortcut != null) {
            onKeyShortcutPressed(shortcut)
            true
        } else {
            false
        }
    }

    // Before the field: Cmd+Z and the others go to the session's history and never reach the
    // field's own, so that the two cannot both act on one key. On Android a key reaches the soft
    // keyboard before the field, and Gboard undoes a letter of its own with Ctrl+Z: the shortcut is
    // taken before it there. A desktop has no such step and takes it in the preview
    // The list of choices goes first: while it shows, the arrows, Enter, Tab and Esc are its own
    Box(
        modifier = modifier
            .onInterceptKeyBeforeSoftKeyboard(takeShortcut)
            .onPreviewKeyEvent { menu?.onKey(it) == true || takeShortcut(it) || it.isPasteKey() && onPasteFiles() }
            // The whole editor takes files, also under the last line of a short note, where they
            // go at the end. The pointer is read in the text's own place, wherever it is scrolled
            .onGloballyPositioned { fileDrop.area = it }
            .filesDropTarget(
                canDrop = acceptsFiles,
                onMove = { pointer ->
                    val layout = textLayoutResultState.value?.takeIf { it.layoutInput.text.text == textFieldValue.text }
                    val y = fileDrop.inField(pointer)?.y
                    fileDrop.at = if (layout == null || y == null) null else editorDropLineAt(layout, textFieldValue.text, y)
                },
                onExit = { fileDrop.at = null },
                onDrop = { files, pointer ->
                    val layout = textLayoutResultState.value?.takeIf { it.layoutInput.text.text == textFieldValue.text }
                    val y = fileDrop.inField(pointer)?.y
                    val at = if (layout == null || y == null) null else editorDropLineAt(layout, textFieldValue.text, y)
                    onDropFiles(files, textFieldValue.text, at?.offset ?: textFieldValue.selection.max)
                },
            )
    ) {
        Box(
            modifier = Modifier
                .padding(end = DefaultPadding)
                .fillMaxSize()
                .verticalScroll(scrollState)
                // In typewriter mode the last lines can come up to the middle too
                .padding(bottom = if (typewriterMode) with(LocalDensity.current) { (scrollState.viewportSize / 2).toDp() } else 0.dp)
        ) {
            // Line numbers
            if (showLineNumbers) LineNumbers(noteLineStarts, noteLineStartOf(noteLineStarts, currentLine), lineNumberMetrics.height, totalLineSpacing, editorStyle)

            val customTextSelectionColors = TextSelectionColors(
                handleColor = MaterialTheme.colorScheme.primary,
                backgroundColor = MaterialTheme.colorScheme.primary.copy(0.5f)
            )

            CompositionLocalProvider(LocalTextSelectionColors provides customTextSelectionColors) {
                val accentColor = MaterialTheme.colorScheme.primary
                val onBackgroundColor = MaterialTheme.colorScheme.onPrimaryContainer
                val surfaceColor = MaterialTheme.colorScheme.surface
                val bandColor = Notee.colors.insetBg
                val fileDropColor = Notee.colors.accent

                // A new field for each note: nothing the field keeps of one note reaches the next
                key(bufferId) {
                    // The new field takes the focus if the one it replaces had it, so the keyboard
                    // stays open. A keyboard that is closed stays closed. Read now: once the old
                    // field is gone, its focus is gone with it
                    val fieldFocusRequester = remember { FocusRequester() }
                    val takesTheFocus = remember { isFieldFocused && isSoftKeyboardOpen != false }
                    LaunchedEffect(Unit) {
                        if (takesTheFocus) fieldFocusRequester.requestFocus()
                    }
                    val linePadding = if (showLineNumbers) lineNumberMetrics.width + MaxPadding else MediumPadding
                    NoSuggestions {
                    BasicTextField(
                        modifier = Modifier
                            .focusRequester(fieldFocusRequester)
                            .focusRequester(focusRequester)
                            .onFocusChanged { isFieldFocused = it.isFocused }
                            .drawBehind {
                                // A fenced block's band, the whole width of the text and not only behind its letters
                                val layout = textLayoutResultState.value
                                if (layout != null && layout.layoutInput.text.text == textFieldValue.text) {
                                    for (band in textFieldValue.annotatedString.getStringAnnotations(EditorBandTag, 0, textFieldValue.text.length)) {
                                        val top = layout.getLineTop(layout.getLineForOffset(band.start))
                                        val bottom = layout.getLineBottom(layout.getLineForOffset(band.end))
                                        drawRoundRect(
                                            color = bandColor,
                                            topLeft = Offset(linePadding.toPx(), top),
                                            size = Size(size.width - linePadding.toPx(), bottom - top),
                                            cornerRadius = CornerRadius(4f, 4f),
                                        )
                                    }
                                }
                                val yOffset = currentLine * lineHeight
                                drawRect(
                                    color = onBackgroundColor.copy(alpha = 0.02f),
                                    topLeft = Offset(0f, yOffset),
                                    size = Size(size.width, lineHeight)
                                )
                                drawRoundRect(
                                    color = accentColor,
                                    topLeft = Offset(0f, yOffset),
                                    size = Size(6f, lineHeight),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )
                                drawRoundRect(
                                    color = surfaceColor,
                                    topLeft = Offset(linePadding.toPx(), yOffset),
                                    size = Size(size.width - linePadding.toPx(), lineHeight),
                                    style = Stroke(width = 1f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                            .onGloballyPositioned { fileDrop.field = it }
                            // Above the text, where files dragged over the field would land. Read
                            // while drawing only: the field is not composed again as they move
                            .drawWithContent {
                                drawContent()
                                fileDrop.at?.let { at -> landingLine(fileDropColor, at.y, startX = linePadding.toPx()) }
                            }
                            .fillMaxSize()
                            .padding(start = linePadding),
                        value = textFieldValue,
                        onValueChange = onValueChange,
                        textStyle = editorStyle,
                        onTextLayout = { result ->
                            onTextLayout(result)
                            if (result.lineCount > 0) {
                                setLineCount(result.lineCount)
                                setNoteLineStarts(noteLineStartsOf(result))
                                setLineHeight(result.multiParagraph.height / result.lineCount)
                                textLayoutResultState.value = result
                                val cursorPosition = textFieldValue.selection.start
                                setCurrentLine(result.getLineForOffset(cursorPosition))
                                val isNearBottom = currentLine >= result.lineCount - 3
                                if (isNearBottom) {
                                    scope.launch {
                                        scrollState.animateScrollTo(scrollState.maxValue)
                                    }
                                }
                            }
                        },
                        cursorBrush = SolidColor(accentColor),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                // Handle done action
                            }
                        ),
                        visualTransformation = VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            // The note is markup: no capital forced after a line break, nothing corrected
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text
                        ),
                    )
                    }

                    // The menu of choices opens under the word being typed, or above its line near the
                    // bottom: its anchor is the word's line. It is in the text that scrolls, so that
                    // it follows that line
                    if (menu != null && menuWord != null) Box(
                        Modifier
                            .offset { IntOffset((linePadding.toPx() + menuWord.left).roundToInt(), menuWord.top.roundToInt()) }
                            .size(width = 0.dp, height = with(LocalDensity.current) { menuWord.height.toDp() })
                    ) {
                        EditorSuggestionMenu(menu)
                    }

                    // The link field opens under the start of the selection, and the note takes the
                    // focus back once it closes, the cursor where the field left it
                    if (linkField != null) {
                        val layout = textLayoutResultState.value?.takeIf { it.layoutInput.text.text == textFieldValue.text }
                        val at = layout?.getCursorRect(linkField.edit.start.coerceIn(0, textFieldValue.text.length))
                        Box(
                            Modifier
                                .offset { IntOffset((linePadding.toPx() + (at?.left ?: 0f)).roundToInt(), (at?.top ?: 0f).roundToInt()) }
                                .size(width = 0.dp, height = with(LocalDensity.current) { (at?.height ?: 0f).toDp() })
                        ) {
                            key(linkField) {
                                NoteeLinkField(
                                    label = linkField.edit.label,
                                    address = linkField.edit.address,
                                    asksText = linkField.edit.asksText,
                                    onConfirm = onLinkFieldConfirm,
                                    onDismiss = onLinkFieldDismiss,
                                )
                            }
                        }
                        DisposableEffect(linkField) { onDispose { runCatching { fieldFocusRequester.requestFocus() } } }
                    }
                }
            }
        }


        VerticalScrollbar(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .graphicsLayer {
                    alpha = scrollbarAlpha.value
                },
            adapter = rememberScrollbarAdapter(
                scrollState = scrollState
            ),
            interactionSource = interactionSource,
            style = DefaultMaterialScrollbarStyle(),
            enablePressToScroll = true,
           /* indicator = { position, isVisible ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = IndicatorConstants.Default.PADDING)
                        .graphicsLayer {
                            val y = -((IndicatorConstants.Default.MIN_HEIGHT / 2).toPx())
                            translationY = (y + position).coerceAtLeast(0f)
                            alpha = indicatorAlpha
                        },
                ) {
                    val indicatorColor = if (isVisible) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.Transparent
                    val textColor = if (isVisible) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else Color.Transparent
                    Box(
                        modifier = Modifier
                            .defaultMinSize(
                                minHeight = IndicatorConstants.Default.MIN_HEIGHT,
                                minWidth = IndicatorConstants.Default.MIN_WIDTH,
                            )
                            .graphicsLayer {
                                clip = true
                                shape = IndicatorConstants.Default.SHAPE
                            }
                            .drawBehind { drawRect(indicatorColor) },
                    )
                    androidx.compose.material3.Text(
                        text = "${scrollState.value}",
                        color = textColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .wrapContentHeight()
                            .padding(end = IndicatorConstants.Default.PADDING)
                            .width(IndicatorConstants.Default.MIN_HEIGHT),
                    )
                }
            }*/
        )
    }
}
// The number of each line beside the text, the caret's line in its own colour. A function of its
// own, so that a key that changes neither the count of lines nor the caret's line composes none of
// them again: they were composed again for every line of the note at each key
// A line of the note wrapped over several screen lines has one number, at its first screen line:
// starts holds that screen line for each line of the note, current the caret's line's
@Composable
private fun LineNumbers(starts: List<Int>, current: Int, height: Dp, spacing: Dp, style: TextStyle) {
    starts.forEachIndexed { line, screenLine ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = spacing * screenLine),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = " ${line + 1}",
                color = if (screenLine == current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.surfaceTint,
                style = style
            )
        }
    }
}

// The screen line each line of the note starts on, in order: the first, and each one after a line
// end. The text laid out is the note's own, the editor showing it as it is
internal fun noteLineStartsOf(layout: TextLayoutResult): List<Int> {
    val text = layout.layoutInput.text.text
    val starts = ArrayList<Int>()
    for (line in 0 until layout.lineCount) {
        val start = layout.getLineStart(line)
        if (line == 0 || start > 0 && (text[start - 1] == '\n' || text[start - 1] == '\r')) starts += line
    }
    return starts
}

// The first screen line of the note's line that holds this screen line
internal fun noteLineStartOf(starts: List<Int>, screenLine: Int): Int {
    val at = starts.binarySearch(screenLine)
    return if (at >= 0) starts[at] else starts.getOrElse(-at - 2) { 0 }
}

// The line files dragged over the editor would land at, while they are over it
class EditorFileDrop {
    var at by mutableStateOf<EditorDropLine?>(null)

    // The editor that takes the drop and its text field, to read the pointer in the text's place
    internal var area: LayoutCoordinates? = null
    internal var field: LayoutCoordinates? = null

    internal fun inField(pointer: Offset): Offset? {
        val from = area?.takeIf { it.isAttached } ?: return null
        return field?.takeIf { it.isAttached }?.localPositionOf(from, pointer)
    }
}

// A boundary between two lines of the note, at offset, drawn y from the top of the text
data class EditorDropLine(val offset: Int, val y: Float)

// The boundary of whole lines nearest y: above the line under the pointer in its upper half, under
// it in its lower half. A line the editor wraps is one line here, so files never split it
internal fun editorDropLineAt(layout: TextLayoutResult, text: String, y: Float): EditorDropLine {
    if (text.isEmpty()) return EditorDropLine(0, 0f)
    val offset = layout.getLineStart(layout.getLineForVerticalPosition(y))
    val start = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1
    val end = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
    val top = layout.getLineTop(layout.getLineForOffset(start))
    val bottom = layout.getLineBottom(layout.getLineForOffset(end))
    return if (y < (top + bottom) / 2) EditorDropLine(start, top)
    else EditorDropLine(if (end < text.length) end + 1 else text.length, bottom)
}
