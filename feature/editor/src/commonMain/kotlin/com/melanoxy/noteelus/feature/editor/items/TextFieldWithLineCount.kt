package com.melanoxy.noteelus.feature.editor.items

import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.feature.pane.DrawnRemoteCursor
import com.melanoxy.noteelus.feature.pane.EditorFolds
import com.melanoxy.noteelus.feature.pane.EditorLayout
import com.melanoxy.noteelus.feature.pane.EditorResultsWay
import com.melanoxy.noteelus.feature.pane.EditorShownResults
import com.melanoxy.noteelus.feature.pane.EditorTableKeys
import com.melanoxy.noteelus.feature.pane.EditorTableScrolls
import com.melanoxy.noteelus.feature.pane.EditorTablesRef
import com.melanoxy.noteelus.feature.pane.EditorTablesTransformation
import com.melanoxy.noteelus.feature.pane.EditorUnfolded
import com.melanoxy.noteelus.feature.pane.EditorView
import com.melanoxy.noteelus.feature.pane.LocalPaneAhead
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch

import com.melanoxy.noteelus.core.designsystem.utils.NoSuggestions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.derivedStateOf
import com.melanoxy.noteelus.core.designsystem.linkField.NoteeLinkField
import com.melanoxy.noteelus.feature.pane.drawRemoteCursorCarets
import com.melanoxy.noteelus.feature.pane.drawRemoteCursorSelections
import com.melanoxy.noteelus.feature.pane.editorValueAfterShownEdit
import com.melanoxy.noteelus.feature.pane.laidOutForWhereThePaneGoes
import com.melanoxy.noteelus.feature.pane.lanPeerColor
import com.melanoxy.noteelus.feature.pane.shownAnnotated
import com.melanoxy.noteelus.feature.editor.EditorLinkField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.melanoxy.noteelus.core.database.model.isPasteKey
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.core.filekit.drop.filesDropTarget
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.pane.landingLine
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import com.melanoxy.noteelus.core.notee.NoteeClipboardPayload
import com.melanoxy.noteelus.core.notee.noteeLineEndOf
import com.melanoxy.noteelus.core.platform.ProvideNoteeRichTextClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.detectGboardChipPaste
import com.melanoxy.noteelus.core.platform.rememberNoteeRichClipboardController
import com.melanoxy.noteelus.core.common.platformIsDesktop
import org.koin.compose.currentKoinScope
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.melanoxy.noteelus.core.notee.code.utils.EditorBandTag
import com.melanoxy.noteelus.feature.editor.items.editorSuggestions.EditorSuggestionMenu
import com.melanoxy.noteelus.feature.editor.items.editorSuggestions.EditorSuggestions
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.core.database.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.TextMetrics
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.VerticalScrollbar
import com.melanoxy.noteelus.core.designsystem.scroller.rememberAutoHideScrollbarAlpha
import com.melanoxy.noteelus.core.designsystem.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalSoftKeyboardInUse
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.notee.NoteeDefinedName
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.NoteeEditorResults
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.NoteeUnfold
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.editor_fold_file
import com.melanoxy.noteelus.core.resources.editor_fold_image
import com.melanoxy.noteelus.core.resources.editor_fold_importing
import com.melanoxy.noteelus.core.resources.editor_fold_sound
import com.melanoxy.noteelus.core.resources.editor_fold_video
import com.melanoxy.noteelus.core.common.getString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.semantics.textSelectionRange
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.noteeEditorTableVisualsOf
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.MaxPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.core.common.platformIsDesktop


// Under a finger on the bar between a tablet's two panes, the editor flows again every so many
// columns: its whole text is laid out again each time, which a long note pays for
private const val HeldStepColumns = 8

@Composable
fun TextFieldWithLineCount(
    modifier: Modifier = Modifier,
    bufferId: Long,
    textFieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onBaseValueChange: ((baseText: String, newValue: TextFieldValue) -> Unit)? = null,
    onKeyShortcutPressed: (KeyShortcut) -> Unit,
    // The field of whichever note is open, for the screen to give it the focus. The field it
    // focuses is still that of the note before when a note is on its way: the new one then
    // takes the focus over, as below
    focusRequester: FocusRequester = remember { FocusRequester() },
    // Réglages, read once for the settings below
    preferences: UserPreferencesEntity? = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value,
    showLineNumbers: Boolean = preferences?.isEditorShowLineNumber ?: true,
    editorFont: EditorFont = preferences?.editorFont ?: EditorFont.Mono,
    editorLineSpacing: Float = preferences?.editorLineSpacing ?: EDITOR_LINE_SPACING_DEFAULT,
    // Réglages: the tables' columns lined up on the screen (all editor fonts are monospaced)
    alignTables: Boolean = preferences?.alignEditorTables ?: true,
    // Held by the screen, for the pane beside it to scroll with the note
    scrollState: ScrollState = rememberScrollState(),
    // The layout of the text shown, and the way to it from the note's offsets
    onTextLayout: (EditorLayout) -> Unit = {},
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
    // The value the session holds now, which a key can meet before the field is composed with it
    newestValue: () -> TextFieldValue = { textFieldValue },
    // What the formulas of the note give, as the pane computed them, and how the editor shows it
    results: NoteeEditorResults? = null,
    resultsWay: EditorResultsWay = EditorResultsWay.After,
    // The names the files were added with, by their stored names, for the identifiers folded
    fileNames: Map<String, String> = emptyMap(),
    // Réglages' « Afficher les identifiants »: the uuids shown as the note holds them
    showIdentifiers: Boolean = currentKoinScope().getOrNull<UserPreferencesRepository>()?.showIdentifiersFlow?.collectAsState()?.value ?: false,
    // The names defined in the note, read off the main thread when the caret is in a name
    namesOf: (suspend (String) -> List<NoteeDefinedName>)? = null,
    // Writes a full Undo step when a menu or key edits the note as a unit
    onStep: (((TextFieldValue) -> TextFieldValue) -> Unit)? = null,
    // Optional modifier appended to the editor's vertical scrollbar (e.g. ScrollSync)
    scrollbarModifier: Modifier = Modifier,
    // Called when the user presses directly inside the scrollable editor text area
    onEditorTextPress: (() -> Unit)? = null,
    readOnly: Boolean = false,
    remoteCursors: List<LanRemoteCursor> = emptyList(),
) {

    val editorStyle = EditorStyle(font = editorFont, lineSpacing = editorLineSpacing)

    val interactionSource = remember { MutableInteractionSource() }
    val scrollbarAlpha = rememberAutoHideScrollbarAlpha(
        scrollPosition = { scrollState.value },
        isScrollInProgress = { scrollState.isScrollInProgress },
        interactionSource = interactionSource,
        resetKey = bufferId,
    )

    val (lineCount, setLineCount) = remember { mutableStateOf(0) }
    // The screen line each line of the note starts on: a line wrapped over several screen lines has
    // one number. An equal list keeps the one held, so that the numbers are not composed again
    val (noteLineStarts, setNoteLineStarts) = remember { mutableStateOf(listOf(0)) }
    val (lineHeight, setLineHeight) = remember { mutableStateOf(0f) }
    val (currentLine, setCurrentLine) = remember { mutableStateOf(0) }
    val latestLayoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    val layoutPairState = remember(bufferId) { mutableStateOf<Pair<TextLayoutResult, NoteeShownText?>?>(null) }
    val lastAutoScrollText = remember(bufferId) { arrayOfNulls<String>(1) }
    val lastNoteLineStartsKey = remember(bufferId) { arrayOfNulls<Triple<String, Int, Int>>(1) }
    val lastCaretScrollTarget = remember(bufferId) { arrayOfNulls<Pair<String, TextRange>>(1) }
    var hasLayout by remember { mutableStateOf(false) }
    var popupLayoutVersion by remember { mutableIntStateOf(0) }
    val hasLayoutPopup = rememberUpdatedState((suggestions != null && !suggestions.asChips) || linkField != null)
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

    val density = LocalDensity.current
    val lineNumberMetrics = remember(noteLineStarts.size, editorStyle, density) {
        with(density) {
            val textLayoutResult = textMeasurer.measure(
                text = AnnotatedString((noteLineStarts.size).toString()),
                style = editorStyle
            )

            TextMetrics(
                width = textLayoutResult.size.width.toDp(),
                height = textLayoutResult.size.height.toDp()
            )
        }
    }

    val totalLineSpacing = with(density) {
        lineHeight.toDp()
    }

    // The note's tables lined up on the screen: the width of the text in columns of its font, which
    // is known once the field is laid out, and each table lined up once for its own lines
    var textWidth by remember { mutableIntStateOf(0) }
    val paneAhead = LocalPaneAhead.current
    val columnWidth = remember(editorStyle) {
        textMeasurer.measure(AnnotatedString("0".repeat(10)), style = editorStyle).getHorizontalPosition(10, usePrimaryDirection = true) / 10f
    }
    // Each character beyond ASCII measured once in the editor's font: the columns it is drawn over,
    // none for one drawn over a part of a column, as the wide ones and the emoji another font draws
    val tableAligner = remember(editorStyle, columnWidth) {
        val asciiExt = IntArray(0x300) { Int.MIN_VALUE }
        val columns = HashMap<Int, Int?>()
        fun measureCode(code: Int): Int? {
            val character = if (code < 0x10000) code.toChar().toString()
            else charArrayOf(Char(0xD800 + ((code - 0x10000) shr 10)), Char(0xDC00 + ((code - 0x10000) and 0x3FF))).concatToString()
            val drawn = textMeasurer.measure(AnnotatedString(character), style = editorStyle).getHorizontalPosition(character.length, usePrimaryDirection = true) / columnWidth
            val whole = drawn.roundToInt()
            return whole.takeIf { columnWidth > 0f && whole >= 1 && abs(drawn - whole) < 0.02f }
        }
        NoteeTableAligner { code ->
            if (code in 0 until 0x300) {
                val cached = asciiExt[code]
                if (cached != Int.MIN_VALUE) return@NoteeTableAligner cached.takeIf { it >= 0 }
                val measured = measureCode(code)
                asciiExt[code] = measured ?: -1
                measured
            } else {
                columns.getOrPut(code) { measureCode(code) }
            }
        }
    }
    val maxColumns = if (columnWidth > 0f && textWidth > 0) ((textWidth - 1) / columnWidth).toInt() else 0
    // All editor fonts are monospaced; none while the width is not known
    val columns = if (alignTables) maxColumns else 0
    // The column each table wider than the editor is scrolled to: the note's own
    val tableScrolls = remember(bufferId) { EditorTableScrolls() }
    tableScrolls.version // a table scrolled by a wheel or a finger shows anew
    // The theme's colours, read once
    val noteeColors = Notee.colors
    val scheme = MaterialTheme.colorScheme
    // The results faint, as hints are, an error in the error's colour, its code as the pane's chip
    val resultColor = noteeColors.textHint
    val errorColor = noteeColors.error
    val resultStyle = remember(resultColor) { SpanStyle(color = resultColor, fontWeight = FontWeight.Normal) }
    val errorStyle = remember(errorColor) { SpanStyle(color = errorColor.copy(alpha = 0.85f), fontWeight = FontWeight.Normal) }
    val noteResults = results?.takeIf { it.bufferId == bufferId }
    // The identifiers folded, unless Réglages show them: a file unknown here named by its kind
    var foldWords by remember { mutableStateOf(NoteeFoldWords("image", "vidéo", "son", "fichier")) }
    LaunchedEffect(Unit) {
        foldWords = NoteeFoldWords(
            getString(Res.string.editor_fold_image), getString(Res.string.editor_fold_video),
            getString(Res.string.editor_fold_sound), getString(Res.string.editor_fold_file),
            getString(Res.string.editor_fold_importing),
        )
    }
    // The identifier a click showed again, for this note only: Esc, another note, the editor losing the
    // focus or the selection leaving it fold it again
    var unfolded by remember(bufferId) { mutableStateOf<EditorUnfolded?>(null) }
    val foldIdentifiers = !showIdentifiers
    val foldTableDecor = alignTables
    val folds = remember(fileNames, foldWords, foldIdentifiers, foldTableDecor, unfolded) {
        if (!foldIdentifiers && !foldTableDecor) null
        else EditorFolds(
            nameOf = { stored -> fileNames[stored] },
            words = foldWords,
            unfolded = unfolded,
            foldIdentifiers = foldIdentifiers,
            foldTableDecor = foldTableDecor,
        )
    }
    val tableVisuals = remember(textFieldValue.text, alignTables) {
        if (alignTables) noteeEditorTableVisualsOf(textFieldValue.text) else emptyList()
    }
    val tablePipeColor = scheme.onPrimaryContainer.copy(alpha = if (noteeColors.isDark) 0.24f else 0.22f)
    val tablePipeStyle = remember(tablePipeColor) { SpanStyle(color = tablePipeColor) }
    // Every change the field, its keys or a screen reader make, no identifier cut by it but the one
    // shown again, which stays shown while the selection is in it.
    // Track the latest field value across rapid synchronous onValueChange calls within a frame
    // so back-to-back keystrokes don't pass a stale composed baseText to editFromEditorField.
    val lastComposedFieldValue = remember(bufferId) { arrayOf(textFieldValue) }
    val fieldBaseValue = remember(bufferId) { arrayOf(textFieldValue) }
    SideEffect {
        if (lastComposedFieldValue[0] !== textFieldValue) {
            lastComposedFieldValue[0] = textFieldValue
            fieldBaseValue[0] = textFieldValue
        }
    }
    fun guard(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        val (value, kept) = folds?.guardedWithUnfold(old, new) ?: return new
        if (kept !== unfolded) unfolded = kept
        return value
    }
    val emitChange: (String, TextFieldValue) -> Unit = { base, new ->
        onBaseValueChange?.invoke(base, new) ?: onValueChange(new)
    }
    val guardedChange: (TextFieldValue) -> Unit = { new ->
        val base = fieldBaseValue[0]
        val guarded = guard(base, new)
        fieldBaseValue[0] = guarded
        emitChange(base.text, guarded)
    }
    val guardedKeyChange: (TextFieldValue) -> Unit = { new ->
        val before = newestValue()
        val guarded = guard(before, new)
        fieldBaseValue[0] = guarded
        emitChange(before.text, guarded)
    }
    // A selection put elsewhere by what is not the field (Rechercher, the pane, Annuler, Drive) folds
    // it again too. Read on the session's value, which the screen can be a frame behind
    if (unfolded != null) SideEffect {
        val state = unfolded
        if (state != null && !state.holds(newestValue())) unfolded = null
    }
    // A text or a selection that came from elsewhere (Drive, the pane, Annuler) can leave the caret
    // inside an identifier: out of it before a key or a button meets it there, unless the note has
    // changed again since
    val caretOut = folds?.guarded(textFieldValue, textFieldValue)?.takeIf { it.selection != textFieldValue.selection }
    if (caretOut != null) SideEffect {
        val newest = newestValue()
        if (newest.text == textFieldValue.text && newest.selection == textFieldValue.selection) {
            fieldBaseValue[0] = caretOut
            emitChange(newest.text, caretOut)
        }
    }
    val shownResults = remember(noteResults, resultsWay, folds) {
        EditorShownResults(noteResults, resultsWay, folds)
    }
    fun viewNow() = EditorView(
        columns = columns,
        results = shownResults,
        scrolls = tableScrolls.snapshot(),
        resultStyle = resultStyle,
        errorStyle = errorStyle,
        tablePipeStyle = if (alignTables) tablePipeStyle else null,
        tableHeaderStyle = null,
        tableVisuals = tableVisuals,
    )
    val tables = remember(tableAligner) { EditorTablesRef(EditorTablesTransformation(tableAligner, viewNow())) }
    // The caret moved or the text changed: the caret's table, cut to the width, scrolls to show it
    // An identifier shown again in a cut table comes into view with its caret
    tableScrolls.follow(textFieldValue.text, textFieldValue.selection, Triple(columns, noteResults, unfolded), { tables.current.viewOf(textFieldValue.text, viewNow()).wideTables }) { offset ->
        tableAligner.columnOf(textFieldValue.text, columns, shownResults.resultsFor(textFieldValue.text), offset)
    }
    tables.current = tables.current.forView(viewNow(), textFieldValue.text)
    val tablesShown = tables.current
    val editorShown = tablesShown.viewOf(textFieldValue.text)
    val shown = editorShown.shown
    val wideTables = editorShown.wideTables
    val shownText = shown?.text ?: textFieldValue.text
    // What the wheel and the finger over a table cut to the width read, as now
    val tableScrollInput = remember { EditorTableScrollInput() }
    tableScrollInput.columnWidth = columnWidth
    tableScrollInput.tableAt = { y -> layoutPairState.value?.let { (l, s) -> wideTableAt(l, s, wideTables, y) } }
    tableScrollInput.onScroll = { table, by -> tableScrolls.scrollBy(table, by) }
    // Where an offset of the note is in the text shown, and back
    fun toShown(offset: Int, layout: TextLayoutResult) = (shown?.toShown(offset) ?: offset).coerceIn(0, layout.layoutInput.text.length)
    // The field's layout, once it is that of the text shown
    fun currentLayout() = latestLayoutRef[0]?.takeIf { it.layoutInput.text.text == shownText }
    // The layout of a text shown, the field's when it has laid it out, else laid out the same way:
    // a key can come before the field lays out the newest text
    fun layoutOfShown(newShown: NoteeShownText, annotated: AnnotatedString): TextLayoutResult =
        latestLayoutRef[0]?.takeIf { it.layoutInput.text.text == newShown.text }
            ?: textMeasurer.measure(
                if (newShown.isTheNote) annotated else shownAnnotated(annotated, newShown, resultStyle, errorStyle),
                style = editorStyle,
                constraints = Constraints(maxWidth = textWidth.coerceAtLeast(1)),
            )

    // The note's own text laid out, for its words, kept while the text stays the same
    val noteWords = remember(editorStyle) { arrayOfNulls<TextLayoutResult>(1) }
    fun layoutOfNote(text: String): TextLayoutResult =
        noteWords[0]?.takeIf { it.layoutInput.text.text == text }
            ?: textMeasurer.measure(AnnotatedString(text), style = editorStyle).also { noteWords[0] = it }

    // A click on a folded identifier shows it again, the caret in it; a double click selects it whole.
    // The pointer over one is a hand, with a tooltip at rest on a desktop
    var hoveredFold by remember(bufferId) { mutableStateOf<EditorFoldHit?>(null) }
    fun showAgain(hit: EditorFoldHit, selection: TextRange) {
        val newest = newestValue()
        if (folds == null || newest.text != hit.text) return
        unfolded = EditorUnfolded(hit.text, NoteeUnfold(hit.fold.areaStart, hit.fold.end))
        hoveredFold = null
        emitChange(newest.text, newest.copy(selection = selection, composition = null))
    }
    val foldInput = remember { EditorFoldInput() }
    foldInput.hitAt = { at ->
        val layout = currentLayout()
        if (folds == null || shown == null || layout == null) null else editorFoldHitAt(layout, shown, textFieldValue.text, folds.of(textFieldValue.text), at)
    }
    foldInput.onTap = { hit -> showAgain(hit, TextRange(hit.caret)) }
    foldInput.onDoubleTap = { hit -> showAgain(hit, TextRange(hit.fold.idStart, hit.fold.idEnd)) }
    foldInput.onHover = { hit -> if (hit?.fold != hoveredFold?.fold || hit?.text != hoveredFold?.text) hoveredFold = hit }    // Esc folds it again, and its key up goes with it, so that nothing else sees half of the key
    val escTaken = remember { BooleanArray(1) }
    val takeEsc: (KeyEvent) -> Boolean = { event ->
        when {
            event.key != Key.Escape -> false
            event.type == KeyEventType.KeyDown && unfolded != null -> {
                unfolded = null
                escTaken[0] = true
                true
            }
            event.type == KeyEventType.KeyUp && escTaken[0] -> {
                escTaken[0] = false
                true
            }
            else -> false
        }
    }
    // The layout an identifier shown again or folded again gives moves nothing: the editor does not
    // scroll for it
    val unfoldOfLastLayout = remember { arrayOfNulls<EditorUnfolded>(1) }

    currentLayout()?.let { textLayoutResult ->
        val cursorPosition = textFieldValue.selection.end
        setCurrentLine(textLayoutResult.getLineForOffset(toShown(cursorPosition, textLayoutResult)))
    }

    // On the desktop, a field that starts scrolled was put back where the user left it, after the
    // lock or the pane shown alone: it stays there, though the caret is out of sight, until the
    // caret moves or the text changes. Its layouts while the split slides in move nothing. A phone
    // keeps bringing the caret back in sight, as it always did
    val startsScrolled = remember { platformIsDesktop() && scrollState.value > 0 }
    val startedWith = remember { textFieldValue.text to textFieldValue.selection }
    LaunchedEffect(textFieldValue.selection, hasLayout, currentLine, lineCount) {
        currentLayout()?.let { textLayoutResult ->
            if (startsScrolled && startedWith == (textFieldValue.text to textFieldValue.selection)) return@let
            val caretKey = textFieldValue.text to textFieldValue.selection
            if (lastCaretScrollTarget[0] == caretKey) return@let
            lastCaretScrollTarget[0] = caretKey
            val isAllSelected = !textFieldValue.selection.collapsed &&
                textFieldValue.selection.min == 0 &&
                textFieldValue.selection.max == textFieldValue.text.length
            if (isAllSelected) return@let
            val cursorPosition = textFieldValue.selection.end
            val cursorLine = textLayoutResult.getLineForOffset(toShown(cursorPosition, textLayoutResult))

            // Get the pixel position of the current line
            val lineTop = textLayoutResult.getLineTop(cursorLine)
            val lineBottom = textLayoutResult.getLineBottom(cursorLine)

            // Get viewport dimensions
            if (scrollState.viewportSize <= 0) return@let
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

                if (targetScroll != scrollState.value) {
                    scope.launch {
                        scrollState.animateScrollTo(targetScroll)
                    }
                }
            }
        }
    }

    // A phone's keyboard rising over the caret's line leaves it in sight
    KeepsTheCaretOverTheKeyboard(
        scrollState = scrollState,
        isOn = rememberUpdatedState(isFieldFocused && (LocalPaneIsTouch.current ?: !platformIsDesktop())),
        caretLine = rememberUpdatedState {
            currentLayout()?.let { layout ->
                val line = layout.getLineForOffset(toShown(textFieldValue.selection.end, layout))
                layout.getLineTop(line) to layout.getLineBottom(line)
            }
        },
    )

    // The choices as a menu, at the word being typed, while its line is in sight: scrolled away, the
    // menu goes with it until it comes back, and its keys go to the note meanwhile
    val menuWord = suggestions?.takeIf { !it.asChips }?.let { choices ->
        popupLayoutVersion
        currentLayout()?.let { layout -> layout.getCursorRect(toShown(choices.suggestions.trigger.from.coerceIn(0, textFieldValue.text.length), layout)) }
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

    val takeSelectAll: (KeyEvent) -> Boolean = { keyEvent ->
        if (linkField == null && keyEvent.isSelectAllShortcut()) {
            val newest = newestValue()
            guardedKeyChange(newest.copy(selection = TextRange(0, newest.text.length), composition = null))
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
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()
    val isDesktopPlatform = platformIsDesktop()
    val pasteRawPayload: (NoteeClipboardPayload, TextRange?) -> Boolean = { payload, overrideRange ->
        val raw = if (readOnly) null else payload.rawForBlock
        if (!payload.hasFormatting || raw == null || raw == payload.plain) false else {
            val current = newestValue()
            val normalized = raw.replace("\r\n", "\n").replace("\r", "\n").replace("\n", noteeLineEndOf(current.text))
            val sel = overrideRange ?: current.selection
            val start = sel.min.coerceIn(0, current.text.length)
            val end = sel.max.coerceIn(start, current.text.length)
            val next = TextFieldValue(
                text = current.text.replaceRange(start, end, normalized),
                selection = TextRange(start + normalized.length),
                composition = null,
            )
            if (onStep != null) onStep { next } else guardedKeyChange(next)
            true
        }
    }
    val clipboardController = rememberNoteeRichClipboardController(
        onPastePayload = { payload -> pasteRawPayload(payload, null) },
    )

    Box(
        modifier = modifier
            .onInterceptKeyBeforeSoftKeyboard { takeShortcut(it) || takeSelectAll(it) }
            .onPreviewKeyEvent { menu?.onKey(it) == true || takeEsc(it) || takeShortcut(it) || takeSelectAll(it) || it.isPasteKey() && (onPasteFiles() || clipboardController.pasteSync()) }
            // The whole editor takes files, also under the last line of a short note, where they
            // go at the end. The pointer is read in the text's own place, wherever it is scrolled
            .onGloballyPositioned { fileDrop.area = it }
            .filesDropTarget(
                canDrop = acceptsFiles,
                onMove = { pointer ->
                    val layout = currentLayout()
                    val y = fileDrop.inField(pointer)?.y
                    fileDrop.at = if (layout == null || y == null) null else editorDropLineAt(layout, textFieldValue.text, y, shown)
                },
                onExit = { fileDrop.at = null },
                onDrop = { files, pointer ->
                    val layout = currentLayout()
                    val y = fileDrop.inField(pointer)?.y
                    val at = if (layout == null || y == null) null else editorDropLineAt(layout, textFieldValue.text, y, shown)
                    onDropFiles(files, textFieldValue.text, at?.offset ?: textFieldValue.selection.max)
                },
            )
    ) {
        Box(
            modifier = Modifier
                .padding(end = MediumPadding + DefaultPadding)
                .fillMaxSize()
                // One of a tablet's two panes: the text, its gutter and what is drawn over them are
                // laid out once for where the pane is going, and every few columns under a finger
                .laidOutForWhereThePaneGoes(paneAhead, step = (columnWidth * HeldStepColumns).roundToInt())
                .then(
                    if (onEditorTextPress == null) Modifier
                    else Modifier.pointerInput(onEditorTextPress) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press && !event.buttons.isSecondaryPressed) {
                                    onEditorTextPress()
                                }
                            }
                        }
                    }
                )
                .verticalScroll(scrollState)
        ) {
            // Line numbers
            if (showLineNumbers) LineNumbers(noteLineStarts, noteLineStartOf(noteLineStarts, currentLine), lineNumberMetrics.height, totalLineSpacing, lineHeight, scrollState, editorStyle)

            val customTextSelectionColors = TextSelectionColors(
                handleColor = scheme.primary,
                backgroundColor = scheme.primary.copy(0.5f)
            )

            CompositionLocalProvider(LocalTextSelectionColors provides customTextSelectionColors) {
                val accentColor = scheme.primary
                val onBackgroundColor = scheme.onPrimaryContainer
                val surfaceColor = scheme.surface
                val bandColor = noteeColors.insetBg
                val fileDropColor = noteeColors.accent
                val editorBackground = scheme.primaryContainer
                val tableBarColor = noteeColors.textHint.copy(alpha = 0.55f)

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
                    // The keys the editor takes while tables are padded, and what it changed that the
                    // field does not hold yet
                    val tableKeys = remember { EditorTableKeys() }
                    val tableHelp = remember(bufferId) { EditorTableHelp() }
                    EditorTableMenuLabelsHost(tableHelp)
                    val mapHelp = remember(bufferId) { EditorMapHelp() }
                    EditorMapMenuLabelsHost(mapHelp)
                    val hasMapFence = remember(textFieldValue.text) { "```map" in textFieldValue.text }
                    LaunchedEffect(hasMapFence) {
                        if (hasMapFence && com.melanoxy.noteelus.core.notee.NoteeMapPlaces.cachedOrNull() == null) {
                            runCatching { com.melanoxy.noteelus.core.notee.NoteeMapPlaces.load() }
                        }
                    }
                    val isTouch = LocalPaneIsTouch.current ?: !platformIsDesktop()
                    val runStep: ((TextFieldValue) -> TextFieldValue) -> Unit = { change ->
                        onStep?.invoke(change) ?: onValueChange(change(newestValue()))
                    }
                    tableHelp.update(
                        value = textFieldValue,
                        shown = shown,
                        wideTables = wideTables,
                        textWidth = textWidth,
                        isTouch = isTouch,
                        isFocused = isFieldFocused,
                        layoutProvider = ::currentLayout,
                        newestValue = newestValue,
                        onMove = guardedKeyChange,
                        onStep = runStep,
                    )
                    mapHelp.update(
                        value = textFieldValue,
                        shown = shown,
                        isTouch = isTouch,
                        isFocused = isFieldFocused,
                        layoutProvider = ::currentLayout,
                        newestValue = newestValue,
                        onStep = runStep,
                    )
                    // The caret the session holds now, ahead of the field by the tap that focuses it
                    val caretInView: () -> Rect? = {
                        val newest = newestValue()
                        val isAllSelected = !newest.selection.collapsed &&
                            newest.selection.min == 0 &&
                            newest.selection.max == newest.text.length
                        if (isAllSelected) null
                        else currentLayout()?.takeIf { newest.text == textFieldValue.text }?.let { layout ->
                            layout.getCursorRect(toShown(newest.selection.end, layout))
                        }
                    }
                    val nameHighlight = remember { EditorNameHighlight() }
                    nameHighlight.update(textFieldValue, isFieldFocused, namesOf, scope)
                    val latestRemoteCursors by rememberUpdatedState(remoteCursors)
                    fun drawnRemoteCursors(layout: TextLayoutResult): List<DrawnRemoteCursor> {
                        val list = latestRemoteCursors
                        if (list.isEmpty()) return emptyList()
                        val maxLen = layout.layoutInput.text.length
                        return list.map { cursor ->
                            val shownStart = toShown(cursor.selectionStart, layout).coerceIn(0, maxLen)
                            val shownEnd = toShown(cursor.selectionEnd, layout).coerceIn(0, maxLen)
                            val selRange = if (shownStart != shownEnd) {
                                TextRange(minOf(shownStart, shownEnd), maxOf(shownStart, shownEnd))
                            } else {
                                null
                            }
                            DrawnRemoteCursor(
                                deviceId = cursor.deviceId,
                                deviceName = cursor.deviceName,
                                color = lanPeerColor(cursor.colorIndex),
                                caretOffset = shownEnd,
                                selectionRange = selRange,
                            )
                        }
                    }
                    SideEffect { tableKeys.composed() }
                    if (tableVisuals.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .drawBehind {
                                    val pair = layoutPairState.value ?: return@drawBehind
                                    drawEditorTableVisuals(
                                        layout = pair.first,
                                        shown = pair.second,
                                        tables = tableVisuals,
                                        xStart = linePadding.toPx(),
                                        scrollTopPx = scrollState.value.toFloat(),
                                        viewportHeightPx = scrollState.viewportSize.toFloat(),
                                        caretOffset = textFieldValue.selection.takeIf { isFieldFocused && it.collapsed }?.end,
                                        isDark = noteeColors.isDark,
                                        onBackgroundColor = onBackgroundColor,
                                        accentColor = accentColor,
                                        checkboxCheckedColor = ForestGreenColor,
                                    )
                                }
                        )
                    }
                    NoSuggestions {
                    CompositionLocalProvider(LocalEditorTextMenus provides remember(tableHelp, mapHelp) { { tableHelp.contextMenuEntries() + mapHelp.contextMenuEntries() } }) {
                    EditorTableMenuKeepsTheSystemAway(tableHelp) {
                    ProvideNoteeRichTextClipboard(
                        controller = clipboardController,
                        systemClipboard = systemClipboard,
                    ) {
                    BasicTextField(
                        readOnly = readOnly,
                        modifier = Modifier
                            .focusRequester(fieldFocusRequester)
                            .focusRequester(focusRequester)
                            .onFocusChanged {
                                isFieldFocused = it.isFocused
                                if (!it.isFocused) unfolded = null
                            }
                            .drawBehind {
                                // A fenced block's band, the whole width of the text and not only behind its letters
                                val layout = currentLayout()
                                if (layout != null) {
                                    for (band in textFieldValue.annotatedString.getStringAnnotations(EditorBandTag, 0, textFieldValue.text.length)) {
                                        val top = layout.getLineTop(layout.getLineForOffset(toShown(band.start, layout)))
                                        val bottom = layout.getLineBottom(layout.getLineForOffset(toShown(band.end, layout)))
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
                                if (layout != null) {
                                    nameHighlight.draw(this, layout, shown, textFieldValue, isFieldFocused, linePadding.toPx(), noteeColors.text, noteeColors.isDark)
                                    drawRemoteCursorSelections(layout, drawnRemoteCursors(layout), xOffset = linePadding.toPx())
                                }
                            }
                            .onGloballyPositioned { fileDrop.field = it }
                            // Above the text, where files dragged over the field would land. Read
                            // while drawing only: the field is not composed again as they move
                            .drawWithContent {
                                drawContent()
                                val layout = currentLayout()
                                if (layout != null) {
                                    drawRemoteCursorCarets(layout, drawnRemoteCursors(layout), xOffset = linePadding.toPx())
                                }
                                fileDrop.at?.let { at -> landingLine(fileDropColor, at.y, startX = linePadding.toPx()) }
                            }
                            // The words and the lines, while tables are padded: the field's own
                            // way gets them wrong on the text shown
                            .onPreviewKeyEvent { event ->
                                val before = newestValue()
                                val suggestionOpen = menu != null && !menu.asChips && menu.shown.isNotEmpty()
                                val helped = tableHelp.onKey(
                                    event = event,
                                    value = before,
                                    isSuggestionOpen = suggestionOpen,
                                    onMove = guardedKeyChange,
                                    onStep = runStep,
                                ) || mapHelp.onKey(
                                    event = event,
                                    value = before,
                                    isSuggestionOpen = suggestionOpen,
                                    onStep = runStep,
                                )
                                // What the help of tables/maps wrote is the editor's own change: the letters
                                // typed before the field holds it go after it
                                if (helped) newestValue().let { after ->
                                    if (after.text != before.text || after.selection != before.selection) tableKeys.changedByTheEditor(after)
                                }
                                helped || tableKeys.onLetterBeforeTheField(event, newestValue(), guardedKeyChange) || (shown != null && tableKeys.onKey(event, newestValue(), { tablesShown.shownOf(it) }, ::layoutOfShown, ::layoutOfNote, guardedKeyChange) { text, offset ->
                                    tablesShown.viewOf(text).wideTables.any { offset >= it.start && offset <= it.end }
                                })
                            }
                            // A screen reader reads the text shown: the caret and the selection it is
                            // told are the places in it, and a text it writes back goes into the note
                            // without the pads. The field tells the note's places, which in the text
                            // shown are other characters
                            .then(
                                if (shown == null) Modifier else Modifier.semantics {
                                    textSelectionRange = TextRange(shown.toShown(textFieldValue.selection.start), shown.toShown(textFieldValue.selection.end))
                                    setText { text ->
                                        val written = editorValueAfterShownEdit(textFieldValue, shown, text.text)
                                        if (written != null) guardedChange(written)
                                        written != null
                                    }
                                }
                            )
                            .fillMaxSize()
                            .heightIn(min = with(LocalDensity.current) { scrollState.viewportSize.toDp() })
                            .padding(start = linePadding)
                            .onSizeChanged { textWidth = it.width }
                            // A table cut to the width scrolls sideways under the wheel or a finger
                            .editorTableScroll(tableScrollInput)
                            // A click on a folded identifier shows it again; over one, a hand
                            .pointerHoverIcon(if (hoveredFold != null) PointerIcon.Hand else PointerIcon.Text, overrideDescendants = hoveredFold != null)
                            .editorFoldClicks(foldInput)
                            .editorTableHelpPointer(tableHelp)
                            .editorMapHelpPointer(mapHelp)
                            .editorTableMenuKeepsTheTextBarAway(tableHelp)
                            // Last: the field asks to show the caret the session holds now, in the text's place
                            .editorCaretInView(caretInView),
                        value = textFieldValue,
                        onValueChange = { new ->
                            // Fallback for Gboard clipboard suggestion chips that bypass PasteKey and arrive via IME.
                            val base = fieldBaseValue[0]
                            val pasted = detectGboardChipPaste(newestValue().text, textFieldValue.text, new, isDesktopPlatform)?.let { (from, to, payload) ->
                                pasteRawPayload(payload, TextRange(from, to))
                            } == true
                            if (pasted) return@BasicTextField
                            // A soft keyboard's Enter is a line end typed at the caret: in a table or map it is the key's
                            val suggestionOpen = menu != null && !menu.asChips && menu.shown.isNotEmpty()
                            val isTypedEnter = tableHelp.onTypedLineEnd(base, new, suggestionOpen, runStep) ||
                                mapHelp.onTypedLineEnd(base, new, suggestionOpen, runStep)
                            if (!isTypedEnter && !tableHelp.suppressesSelection(base, new)) guardedChange(new)
                        },
                        textStyle = editorStyle,
                        onTextLayout = { result ->
                            val matchedShown = shown?.takeIf { it.text == result.layoutInput.text.text }
                            onTextLayout(EditorLayout(result, matchedShown))
                            if (result.lineCount > 0) {
                                setLineCount(result.lineCount)
                                val startsKey = Triple(textFieldValue.text, columns, result.lineCount)
                                if (lastNoteLineStartsKey[0] != startsKey) {
                                    lastNoteLineStartsKey[0] = startsKey
                                    setNoteLineStarts(noteLineStartsOf(result))
                                }
                                setLineHeight(result.multiParagraph.height / result.lineCount)
                                latestLayoutRef[0] = result
                                layoutPairState.value = result to matchedShown
                                if (!hasLayout) hasLayout = true
                                if (hasLayoutPopup.value) popupLayoutVersion++
                                val cursorPosition = textFieldValue.selection.end
                                setCurrentLine(result.getLineForOffset(toShown(cursorPosition, result)))
                                val textChanged = lastAutoScrollText[0] != textFieldValue.text
                                lastAutoScrollText[0] = textFieldValue.text
                                val isNearBottom = currentLine >= result.lineCount - 3
                                val isAnUnfold = unfoldOfLastLayout[0] !== unfolded
                                unfoldOfLastLayout[0] = unfolded
                                if (textChanged && isFieldFocused && isNearBottom && !isAnUnfold && textFieldValue.selection.collapsed) {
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
                        visualTransformation = tablesShown,
                        keyboardOptions = KeyboardOptions(
                            // The note is markup: no capital forced after a line break, nothing corrected
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text
                        ),
                    )
                    }
                    }
                    }
                    }

                    if (wideTables.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .drawBehind {
                                    val pair = layoutPairState.value ?: return@drawBehind
                                    val curBg = onBackgroundColor.copy(alpha = 0.02f).compositeOver(editorBackground)
                                    val vpBottom = scrollState.viewportSize.takeIf { it > 0 }?.let { (scrollState.value + it).toFloat() }
                                    for (table in wideTables) {
                                        drawWideTableEdges(
                                            layout = pair.first,
                                            shown = pair.second,
                                            table = table,
                                            left = linePadding.toPx(),
                                            columnWidth = columnWidth,
                                            background = editorBackground,
                                            bar = tableBarColor,
                                            currentLine = currentLine,
                                            currentBackground = curBg,
                                            viewportBottom = vpBottom,
                                        )
                                    }
                                }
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

                    // « Cliquer pour voir l'identifiant », under the fold the mouse rests on
                    hoveredFold?.takeIf { platformIsDesktop() && it.text == textFieldValue.text }?.let { hit ->
                        EditorFoldTooltip(hit, with(LocalDensity.current) { linePadding.toPx() })
                    }

                    if (tableHelp.isPlusMounted) {
                        EditorTablePlusOverlay(tableHelp, linePadding)
                    }
                    if (mapHelp.isPlusMounted) {
                        EditorMapPlusOverlay(mapHelp, linePadding)
                    }
                    if (tableHelp.isTouchMenuMounted) {
                        EditorTableTouchMenuOverlay(tableHelp, linePadding)
                    }

                    if (alignTables && tableVisuals.isNotEmpty()) {
                        EditorTableStickyHeader(
                            layoutPairState = layoutPairState,
                            tables = tableVisuals,
                            scrollState = scrollState,
                            noteLineStarts = noteLineStarts,
                            showLineNumbers = showLineNumbers,
                            linePadding = linePadding,
                            editorStyle = editorStyle,
                            editorBackground = editorBackground,
                            onBackgroundColor = onBackgroundColor,
                            lineNumberColor = scheme.surfaceTint,
                            isDark = noteeColors.isDark,
                        )
                    }

                    // The link field opens under the start of the selection, and the note takes the
                    // focus back once it closes, the cursor where the field left it
                    if (linkField != null) {
                        popupLayoutVersion
                        val layout = currentLayout()
                        val at = layout?.getCursorRect(toShown(linkField.edit.start.coerceIn(0, textFieldValue.text.length), layout))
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
                .graphicsLayer { alpha = scrollbarAlpha.value }
                .then(scrollbarModifier),
            adapter = rememberScrollbarAdapter(
                scrollState = scrollState
            ),
            interactionSource = interactionSource,
            style = DefaultMaterialScrollbarStyle(),
            enablePressToScroll = true,
        )
    }
}
// The number of each line beside the text, the caret's line in its own colour. A function of its
// own, so that a key that changes neither the count of lines nor the caret's line composes none of
// them again: they were composed again for every line of the note at each key
// A line of the note wrapped over several screen lines has one number, at its first screen line:
// starts holds that screen line for each line of the note, current the caret's line's
internal fun visibleLineNumberRange(
    starts: List<Int>,
    scrollValuePx: Int,
    viewportSizePx: Int,
    lineHeightPx: Float,
    overscanLines: Int = 4,
): IntRange {
    if (starts.isEmpty()) return IntRange.EMPTY
    if (lineHeightPx <= 0f || viewportSizePx <= 0) return starts.indices

    val firstScreenLine = ((scrollValuePx / lineHeightPx).toInt() - overscanLines).coerceAtLeast(0)
    val lastScreenLine = ((scrollValuePx + viewportSizePx) / lineHeightPx).toInt() + overscanLines

    val startSearch = starts.binarySearch(firstScreenLine)
    val firstIdx = (if (startSearch >= 0) startSearch else -startSearch - 2).coerceIn(0, starts.lastIndex)

    val endSearch = starts.binarySearch(lastScreenLine)
    val lastIdx = (if (endSearch >= 0) endSearch else -endSearch - 2).coerceIn(firstIdx, starts.lastIndex)

    return firstIdx..lastIdx
}

@Composable
private fun LineNumbers(
    starts: List<Int>,
    current: Int,
    height: Dp,
    spacing: Dp,
    lineHeightPx: Float,
    scrollState: ScrollState,
    style: TextStyle,
) {
    val visibleRange by remember(starts, lineHeightPx, scrollState) {
        derivedStateOf {
            visibleLineNumberRange(
                starts = starts,
                scrollValuePx = scrollState.value,
                viewportSizePx = scrollState.viewportSize,
                lineHeightPx = lineHeightPx,
            )
        }
    }
    val activeColor = MaterialTheme.colorScheme.onSecondaryContainer
    val inactiveColor = MaterialTheme.colorScheme.surfaceTint
    for (line in visibleRange) {
        val screenLine = starts[line]
        key(line) {
            LineNumberRow(
                lineNumber = line + 1,
                screenLine = screenLine,
                isCurrent = screenLine == current,
                height = height,
                spacing = spacing,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                style = style,
            )
        }
    }
}

@Composable
private fun LineNumberRow(
    lineNumber: Int,
    screenLine: Int,
    isCurrent: Boolean,
    height: Dp,
    spacing: Dp,
    activeColor: Color,
    inactiveColor: Color,
    style: TextStyle,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .offset(y = spacing * screenLine),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = " $lineNumber",
            color = if (isCurrent) activeColor else inactiveColor,
            style = style,
            // Measured on a width of its own, never the editor's: a number is one short line at
            // any width, and a change of the editor's width (the explorer's panel opening) laid
            // out every number of the note again at each frame (docs/perf)
            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
        )
    }
}

// The screen line each line of the note starts on, in order: the first, and each one after a line
// end. The text laid out is the note's, its tables' pads in: a pad is never a line end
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
// it in its lower half. A line the editor wraps is one line here, so files never split it. The
// layout is that of the text shown, its tables lined up by shown, and the offset the note's
fun editorDropLineAt(layout: TextLayoutResult, text: String, y: Float, shown: NoteeShownText? = null): EditorDropLine {
    if (text.isEmpty()) return EditorDropLine(0, 0f)
    val editor = EditorLayout(layout, shown)
    val offset = editor.lineStart(layout.getLineForVerticalPosition(y))
    val start = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1
    val end = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
    val top = layout.getLineTop(editor.lineForOffset(start))
    val bottom = layout.getLineBottom(editor.lineForOffset(end))
    return if (y < (top + bottom) / 2) EditorDropLine(start, top)
    else EditorDropLine(if (end < text.length) end + 1 else text.length, bottom)
}
