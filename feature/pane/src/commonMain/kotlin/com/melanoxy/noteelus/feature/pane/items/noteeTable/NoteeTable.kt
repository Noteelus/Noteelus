package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import com.melanoxy.noteelus.core.designsystem.components.RoundedCornerCheckbox
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.core.designsystem.theme.LocalDrawsPdf
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.drawableInPdf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.LocalPaneTopItemIndex
import com.melanoxy.noteelus.feature.pane.LocalPaneTopItemKey
import com.melanoxy.noteelus.feature.pane.LocalPaneViewport
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.feature.pane.LocalPaneBlocks
import com.melanoxy.noteelus.feature.pane.LocalPaneCarets
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeCellRect
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.feature.pane.tint
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.feature.pane.NoteeCopiedPaneSelection
import com.melanoxy.noteelus.feature.pane.noteeTableSelectionHtml
import com.melanoxy.noteelus.feature.pane.writeRichToClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.core.notee.noteeCopiedCells
import com.melanoxy.noteelus.core.notee.noteePastedCells
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.feature.pane.LocalPageBreaks
import com.melanoxy.noteelus.feature.pane.LocalPaneMenuScope
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.LocalPaneTextMenus
import com.melanoxy.noteelus.feature.pane.PaneTextMenus
import com.melanoxy.noteelus.feature.pane.NoteeInlineText
import com.melanoxy.noteelus.feature.pane.PaneMenuArea
import com.melanoxy.noteelus.feature.pane.LocalPaneItemInsert
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBorderSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_warning_formulas_read
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

// How wide a column grows at most: past it, the text of its cells goes on over several lines
private val MaxCellWidth = 240.dp

// Tables with more than this many body rows use viewport-bounded virtualization when inside the
// scrollable pane (bypassed during PDF export / snapshot / standalone rendering).
private const val VIRTUALIZE_ROW_THRESHOLD = 12
private const val VIRTUALIZE_OVERSCAN_ROWS = 3

// The cells last copied from a table of the app: the text put on the clipboard, and the colours of
// its cells. A paste of that very text gives the cells their colours back; any other text, as one
// copied from a spreadsheet, keeps the colours of the cells it lands on
internal object NoteeCopiedCellColours {
    var text: String? = null
    var colours: List<List<NoteeColor?>> = emptyList()
}

// The soft wash of a cell's background colour, under the cell's own text colour: light enough on
// white for dark text, and deep enough on a dark background to show under light text
@Composable
private fun cellTintOf(colour: NoteeColor?): Color? =
    colour?.tint()?.copy(alpha = if (Notee.colors.isDark) 0.26f else 0.16f)

// The formula reader info kept when a header or the caption takes the focus
private data class ReaderWarning(
    val cell: Pair<Int, Int>,
    val count: Int,
    val name: String,
)

// A table of the note: its caption above it, then its cells, each column as wide as its widest cell
// and each row as high as its highest cell. A table wider than the pane scrolls sideways, as on a phone
@Composable
fun NoteeTable(
    modifier: Modifier = Modifier,
    uiState: NoteeTableUiState,
) {
    val columnCount = uiState.columns.size
    val rowCount = uiState.rows.size
    val hasCaption = uiState.caption != null && uiState.captionSource != null

    // The functions below are kept from one drawing to the next (the menus hold on to them): they read
    // the table as it is now through this, never the table of the drawing that made them. Without it
    // a row could not be deleted after a key typed in a cell: the action was written against the
    // table as it was before the key, and the writer refused it
    val latest by rememberUpdatedState(uiState)

    // The cell that has the focus, by its row and its column (-2 is caption, -1 is header, >=0 is body)
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // The rectangle of body cells selected, null when there is none
    var selection by remember { mutableStateOf<CellSelection?>(null) }
    val onFocusChange by rememberUpdatedState(uiState.onFocusChange)

    // The focus target waiting for the new table state after an action, with the state it waits to
    // change from
    var pendingFocus by remember { mutableStateOf<Pair<Pair<Int, Int>, List<Any>>?>(null) }

    // When the note's cells change after an action, the targeted cell takes the focus. Their colours
    // count: a colour changes no text, and the cell must still get the focus back
    if (pendingFocus != null) {
        val currentSources = sourcesOf(uiState)
        LaunchedEffect(pendingFocus, currentSources) {
            val pending = pendingFocus
            if (pending != null && pending.second != currentSources) {
                editing = pending.first
                pendingFocus = null
            }
        }
    }

    // How many formulas read the name of the header or of the caption that takes the focus, for the
    // rename warning
    var readerWarning by remember { mutableStateOf<ReaderWarning?>(null) }
    LaunchedEffect(editing) {
        val cell = editing
        val isRenamable = cell != null && (cell.first == NOTEE_HEADER_ROW || cell.first == NOTEE_CAPTION_ROW)
        val name = if (!isRenamable) null else if (cell!!.first == NOTEE_HEADER_ROW) uiState.columnNames.getOrNull(cell.second) else uiState.name
        readerWarning = if (name == null) null else ReaderWarning(cell!!, uiState.readers(cell.first, cell.second), name)
    }

    val renameWarning = readerWarning?.takeIf { warning ->
        editing == warning.cell && warning.count > 0 && run {
            val currentName = if (warning.cell.first == NOTEE_HEADER_ROW) {
                uiState.columnNames.getOrNull(warning.cell.second)
            } else {
                uiState.name
            }
            !warning.name.equals(currentName, ignoreCase = true)
        }
    }

    // Where a key sends the focus from a cell, traversing caption, headers, then body rows
    fun moved(from: Pair<Int, Int>, move: NoteeCellMove): Pair<Int, Int> {
        val (row, column) = from
        val columnCount = latest.columns.size
        val rowCount = latest.rows.size
        val hasCaption = latest.caption != null && latest.captionSource != null
        return when (row) {
            NOTEE_CAPTION_ROW -> when (move) {
                NoteeCellMove.Next -> if (columnCount > 0) NOTEE_HEADER_ROW to 0 else if (rowCount > 0) 0 to 0 else from
                NoteeCellMove.Previous -> from
                NoteeCellMove.Down, NoteeCellMove.ArrowDown -> if (columnCount > 0) NOTEE_HEADER_ROW to 0 else from
                NoteeCellMove.Up -> from
            }
            NOTEE_HEADER_ROW -> when (move) {
                NoteeCellMove.Next -> if (column + 1 < columnCount) NOTEE_HEADER_ROW to column + 1 else if (rowCount > 0) 0 to 0 else from
                NoteeCellMove.Previous -> if (column > 0) NOTEE_HEADER_ROW to column - 1 else if (hasCaption) NOTEE_CAPTION_ROW to 0 else from
                NoteeCellMove.Down, NoteeCellMove.ArrowDown -> if (rowCount > 0) 0 to column else from
                NoteeCellMove.Up -> if (hasCaption) NOTEE_CAPTION_ROW to 0 else from
            }
            else -> when (move) {
                NoteeCellMove.Next -> if (column + 1 < columnCount) row to column + 1 else if (row + 1 < rowCount) row + 1 to 0 else from
                NoteeCellMove.Previous -> if (column > 0) row to column - 1 else if (row > 0) row - 1 to columnCount - 1 else if (columnCount > 0) NOTEE_HEADER_ROW to columnCount - 1 else if (hasCaption) NOTEE_CAPTION_ROW to 0 else from
                NoteeCellMove.Down, NoteeCellMove.ArrowDown -> if (row + 1 < rowCount) row + 1 to column else from
                NoteeCellMove.Up -> if (row > 0) row - 1 to column else if (columnCount > 0) NOTEE_HEADER_ROW to column else from
            }
        }
    }

    fun onAction(action: NoteeTableAction) {
        // The cells are laid out by place: a field left where it was would show the text of a row
        // or a column that moved away, so it goes, and the cell the action names takes the focus
        editing = null
        val targetCell = latest.onAction?.invoke(action)
        if (targetCell != null) {
            pendingFocus = targetCell to sourcesOf(latest)
        }
    }

    // Resizing keeps any focused cell open (no structural row/column index shift)
    fun onResizeAction(action: NoteeTableAction) {
        latest.onAction?.invoke(action)
    }

    val paneSelection = LocalPaneSelection.current

    fun onSelectCell(cell: Pair<Int, Int>) {
        paneSelection?.clear()
        pendingFocus = null
        editing = cell
        selection = null
    }

    val isInPane = LocalPaneMenuScope.current != null && uiState.onAction != null
    // Where the table is in the pane, and the pane's texts: an arrow at its edge leaves it for one
    val paneCarets = LocalPaneCarets.current
    val tablePlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestUiState = rememberUpdatedState(uiState)
    val menus = LocalPaneMenuScope.current?.menus
    val clipboard = LocalClipboardManager.current
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()
    // The system may refuse to open its clipboard: nothing is pasted then
    fun clipboardText(): String? = runCatching { clipboard.getText()?.text }.getOrNull()?.takeIf { it.isNotEmpty() }

    // A finger's selection has no field, so the grid takes the focus: a tap that gives it to
    // anything else ends the selection, as a click elsewhere does with a mouse. The menu a long
    // press opens takes it for a while, and gives it back
    var isTouchSelection by remember { mutableStateOf(false) }
    var gridHadFocus by remember { mutableStateOf(false) }
    val gridFocus = remember { FocusRequester() }
    // Only this table's own menus: one opened on another block is somewhere else
    fun isOwnMenuOpen() = menus?.openMenu?.key?.let { it == latest.menuKey || it.startsWith("${latest.menuKey} ") } == true
    val isMenuOpen = isOwnMenuOpen()
    LaunchedEffect(selection == null) { if (selection == null) isTouchSelection = false }
    LaunchedEffect(isTouchSelection, isMenuOpen) {
        if (isTouchSelection && !isMenuOpen) runCatching { gridFocus.requestFocus() }
    }

    // An Annuler can take rows or columns away under the selection
    LaunchedEffect(rowCount, columnCount) { selection = selection?.within(rowCount, columnCount) }

    // A write of the selection's cells. The field of its anchor had the text it typed: it goes, and
    // comes back once the note holds the cells, with their text, on the same anchor, as a spreadsheet
    // keeps its active cell. Nothing written keeps it as it is. Like the functions above, these read
    // the table through latest: the menus and the key handler hold on to them
    fun writeCells(action: NoteeTableAction, after: CellSelection?) {
        val written = latest.onAction?.invoke(action) ?: return
        val hadField = editing != null
        editing = null
        pendingFocus = if (hadField) (after?.anchor ?: written) to sourcesOf(latest) else null
        selection = after
    }

    // What the selected cells show, as tab-separated lines: their values, never their formulas. The
    // app keeps their colours for a paste of the same text
    fun copy(rect: NoteeCellRect) {
        val shown = (rect.top..rect.bottom).map { row ->
            (rect.left..rect.right).map { column -> latest.rows.getOrNull(row)?.getOrNull(column)?.text.orEmpty() }
        }
        val text = noteeCopiedCells(shown)
        val html = noteeTableSelectionHtml(rect, latest)
        NoteeCopiedPaneSelection.clear()
        NoteeCopiedCellColours.text = text
        NoteeCopiedCellColours.colours = (rect.top..rect.bottom).map { row ->
            (rect.left..rect.right).map { column -> latest.backgrounds.getOrNull(row)?.getOrNull(column) }
        }
        writeRichToClipboard(text, html, systemClipboard, clipboard)
    }

    fun paste(at: Pair<Int, Int>, text: String) {
        val cells = noteePastedCells(text)
        if (cells.isEmpty()) return
        val width = cells.maxOf { it.size }.coerceAtLeast(1)
        val end = at.first + cells.size - 1 to (at.second + width - 1).coerceAtMost(latest.columns.size - 1)
        val colours = NoteeCopiedCellColours.colours.takeIf { NoteeCopiedCellColours.text == text }
        writeCells(NoteeTableAction.Paste(at.first, at.second, cells, colours), CellSelection(at, end))
    }

    fun colour(rect: NoteeCellRect, colour: NoteeColor?) = writeCells(NoteeTableAction.ColourCells(rect, colour), selection)

    fun clear(rect: NoteeCellRect) = writeCells(NoteeTableAction.Clear(rect), selection)

    fun fillDown(rect: NoteeCellRect) {
        if (rect.bottom > rect.top) writeCells(NoteeTableAction.FillDown(rect), selection)
    }

    val resizeState = remember { TableResizeState() }
    val resizeScope = rememberCoroutineScope()

    // The keys of a selection, read before the field of its anchor reads them. Without one, a paste
    // of a spreadsheet's cells into a cell writes them all
    fun onSelectionKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.key in MODIFIER_KEYS) return false
        if (event.key == Key.Escape && resizeState.isDragging) {
            resizeState.isCancelled = true
            resizeState.activeDrag = null
            return true
        }
        val rowCount = latest.rows.size
        val columnCount = latest.columns.size
        val current = selection?.within(rowCount, columnCount)
        val focused = editing?.takeIf { it.first >= 0 }
        if (current == null) {
            if (focused == null || !event.isCommandKey(Key.V)) return false
            val text = clipboardText()?.takeIf { it.isCells() } ?: return false
            paste(focused, text)
            return true
        }
        val rect = current.rect
        val isPlain = !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed
        val arrow = ARROWS[event.key]
        return when {
            event.key == Key.Escape -> { selection = null; true }
            event.isSelectAllShortcut() && paneSelection != null -> {
                selection = null
                editing = null
                paneSelection.selectAll()
            }
            // One cell is the anchor's text: its field copies, cuts and deletes what it selects
            event.isCommandKey(Key.C) && !current.isOneCell -> { copy(rect); true }
            event.isCommandKey(Key.X) && !current.isOneCell -> { copy(rect); clear(rect); true }
            event.isCommandKey(Key.V) -> {
                val text = clipboardText()?.takeIf { !current.isOneCell || it.isCells() } ?: return false
                paste(rect.top to rect.left, text)
                true
            }
            event.isCommandKey(Key.D) -> { fillDown(rect); true }
            (event.key == Key.Delete || event.key == Key.Backspace) && isPlain && !current.isOneCell -> { clear(rect); true }
            arrow != null && event.isShiftPressed && isPlain -> {
                selection = current.copy(
                    end = (current.end.first + arrow.first).coerceIn(0, rowCount - 1) to
                        (current.end.second + arrow.second).coerceIn(0, columnCount - 1)
                )
                true
            }
            // Any other key ends the selection, and goes on to the field
            else -> { selection = null; false }
        }
    }

    // Shift and an arrow at the edge of the anchor's text starts a selection from it
    fun onExtend(from: Pair<Int, Int>, rows: Int, columns: Int): Boolean {
        val rowCount = latest.rows.size
        val columnCount = latest.columns.size
        if (from.first < 0 || rowCount == 0) return false
        selection = CellSelection(from, (from.first + rows).coerceIn(0, rowCount - 1) to (from.second + columns).coerceIn(0, columnCount - 1))
        return true
    }

    // The grips of rows and columns: the cell the mouse is on, the one grip hovered or with its menu
    // open (false for a column), and the grid's lines, which place them
    val lines = remember { GridLines() }
    val scroll = rememberScrollState()
    // Read as a flag, so that a table that fits never pays for the cue
    val isWiderThanThePane by remember { derivedStateOf { scroll.maxValue > 0 } }
    val pointerState = remember { TablePointerState() }
    val isTouch = LocalPaneBlocks.current?.isTouch == true
    val focusedRow = editing?.first?.takeIf { it >= 0 }
    val focusedColumn = editing?.takeIf { it.first >= NOTEE_HEADER_ROW }?.second

    LaunchedEffect(uiState.columnWidthsDp, uiState.headerHeightDp, uiState.rowHeightsDp) {
        val pending = resizeState.pendingCommit ?: return@LaunchedEffect
        if (uiState.columnWidthsDp != pending.prevColumnWidthsDp ||
            uiState.headerHeightDp != pending.prevHeaderHeightDp ||
            uiState.rowHeightsDp != pending.prevRowHeightsDp
        ) {
            resizeState.clearPending()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { onFocusChange(it.hasFocus) }
            .onPreviewKeyEvent(::onSelectionKey)
    ) {

        uiState.caption?.let { caption ->
            val isCaptionEditing = editing == (NOTEE_CAPTION_ROW to 0)
            val canEditCaption = uiState.captionSource != null && uiState.onCellChange != null
            if (isCaptionEditing && canEditCaption) {
                var isRefused by remember { mutableStateOf(false) }
                val ring = if (isRefused) Notee.colors.error else Notee.colors.accent
                val ringOutset = with(LocalDensity.current) { DefaultPadding.toPx() }
                val ringWidth = with(LocalDensity.current) { DefaultBorderSize.toPx() }
                // The ring is drawn around the text, outside its box, so that the caption does not move
                Box(
                    modifier = Modifier
                        .padding(bottom = MediumPadding)
                        .drawBehind {
                            val topLeft = Offset(-ringOutset, -ringOutset)
                            val ringSize = Size(size.width + 2 * ringOutset, size.height + 2 * ringOutset)
                            if (isRefused) drawRect(ring.copy(alpha = 0.12f), topLeft, ringSize)
                            drawRect(ring, topLeft, ringSize, style = Stroke(ringWidth))
                        },
                ) {
                    NoteeTableCellField(
                        source = uiState.captionSource!!,
                        style = NoteeStyle().copy(color = Notee.colors.text, fontStyle = FontStyle.Italic),
                        onWrite = { expected, typed -> uiState.onCellChange!!(NOTEE_CAPTION_ROW, 0, expected, typed) },
                        toolbar = uiState.toolbar,
                        onFormat = uiState.toolbar?.let { toolbar -> { expected, text -> toolbar.onFormat(NOTEE_CAPTION_ROW, 0, expected, text) } },
                        onUndo = uiState.onUndo,
                        onRedo = uiState.onRedo,
                        onMove = { move ->
                            pendingFocus = null
                            editing = moved(NOTEE_CAPTION_ROW to 0, move)
                        },
                        onLeave = {
                            if (editing == NOTEE_CAPTION_ROW to 0) editing = null
                        },
                        onRefusedChange = { isRefused = it },
                        cellRow = NOTEE_CAPTION_ROW,
                        cellColumn = 0,
                    )
                }
            } else {
                NoteeInlineText(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = MediumPadding)
                        .then(
                            if (canEditCaption) Modifier.pointerInput(Unit) {
                                detectTapGestures { onSelectCell(NOTEE_CAPTION_ROW to 0) }
                            } else Modifier
                        ),
                    text = caption,
                    style = NoteeStyle().copy(color = Notee.colors.text, fontStyle = FontStyle.Italic)
                )
            }
        }

        uiState.warnings.forEach { warning ->
            Text(
                modifier = Modifier.padding(bottom = MediumPadding),
                text = (if (warning.isDot) "● " else "") + stringResource(warning.text, *warning.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = Notee.colors.textFaded,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        // The pointer is followed over the grid and its grips alike, so that the pointer reaching a grip
        // still is on its row or column and the grip stays shown. TableResizeCursorWrapper isolates
        // cursorIcon updates from the cells and pointerInput handlers.
        TableResizeCursorWrapper(
            resizeState = resizeState,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .tableBorderResize(
                        lines = lines,
                        scroll = scroll,
                        pointerState = pointerState,
                        resizeState = resizeState,
                        scope = resizeScope,
                        isEnabled = isInPane && uiState.onAction != null,
                        latestUiState = { latest },
                        onCommitResize = ::onResizeAction,
                        onDragAway = { menus?.close() },
                    )
                    .pointerInput(lines, resizeState) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                // A finger has no hover: a phone shows the grips of the focused cell
                                if (event.changes.firstOrNull()?.type != PointerType.Mouse) continue
                                if (resizeState.isDragging) continue
                                when (event.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> {
                                        val at = event.changes.first().position
                                        pointerState.pointerCell = lines.cellAt(Offset(at.x + scroll.value, at.y))
                                    }
                                    PointerEventType.Exit -> pointerState.pointerCell = null
                                }
                            }
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            tablePlace[0] = coordinates
                            val state = latestUiState.value
                            if (paneCarets != null && state.onCellChange != null && state.columns.isNotEmpty()) {
                                val enter: (Boolean, Float?) -> Unit = { fromTop, x ->
                                    val current = latestUiState.value
                                    if (current.onCellChange != null && current.columns.isNotEmpty()) {
                                        val row = if (fromTop) NOTEE_HEADER_ROW else current.rows.lastIndex.coerceAtLeast(NOTEE_HEADER_ROW)
                                        val column = columnForTableX(x, coordinates, lines, scroll.value, current.columns.size)
                                        onSelectCell(row to column)
                                    }
                                }
                                paneCarets.place(
                                    id = tablePlace,
                                    coordinates = coordinates,
                                    take = { caret -> enter(caret == 0, null) },
                                    takeFrom = enter,
                                    arrowsOnly = true,
                                )
                            }
                        }
                        .focusProperties { canFocus = isTouchSelection }
                        .focusRequester(gridFocus)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                gridHadFocus = true
                            } else if (gridHadFocus) {
                                gridHadFocus = false
                                if (isTouchSelection && !isOwnMenuOpen()) selection = null
                            }
                        }
                        .focusTarget()
                        .then(if (isWiderThanThePane) Modifier.fadedAtTheCutEdges(scroll) else Modifier)
                        .horizontalScroll(scroll)
                ) {
                    NoteeTableCells(
                        lines = lines,
                        uiState = uiState,
                        editing = editing,
                        resizeState = resizeState,
                        onSelectCell = ::onSelectCell,
                        onMoveCell = { from, move ->
                            pendingFocus = null
                            val to = moved(from, move)
                            // An arrow at the table's first or last row leaves it for the text above or under
                            // it in the pane, as between two texts
                            val isUnder = move == NoteeCellMove.ArrowDown
                            val out = if (to == from && (isUnder || move == NoteeCellMove.Up)) {
                                tablePlace[0]?.takeIf { it.isAttached }?.let { paneCarets?.nextFrom(it, isUnder) }
                            } else null
                            if (out != null) {
                                editing = null
                                selection = null
                                out(if (isUnder) 0 else Int.MAX_VALUE)
                            } else editing = to
                        },
                        onLeaveCell = { cell ->
                            // The menu of a right click takes the focus from the field: the selection stays
                            if (editing == cell) {
                                editing = null
                                if (!isOwnMenuOpen()) selection = null
                            }
                        },
                        onAction = ::onAction,
                        isInPane = isInPane,
                        selection = selection,
                        onSelect = { selected, isTouch ->
                            pendingFocus = null
                            // With a mouse, the anchor keeps a field for the keys; a finger opens no keyboard
                            editing = if (isTouch) null else selected.anchor
                            selection = selected
                            isTouchSelection = isTouch
                        },
                        onEndSelection = { selection = null },
                        onDragAway = { menus?.close() },
                        onExtend = ::onExtend,
                        selectionEntries = { current ->
                            cellSelectionMenuEntries(
                                selection = current,
                                onCopy = ::copy,
                                onCut = { rect -> copy(rect); clear(rect) },
                                onPaste = { at -> clipboardText()?.let { paste(at, it) } },
                                onFillDown = ::fillDown,
                                onClear = ::clear,
                                colours = (current.rect.top..current.rect.bottom).flatMap { row ->
                                    (current.rect.left..current.rect.right).map { column -> latest.backgrounds.getOrNull(row)?.getOrNull(column) }
                                },
                                onColour = ::colour,
                            )
                        },
                    )
                }
                if (isInPane) {
                    TableGripsOverlay(
                        modifier = Modifier.matchParentSize(),
                        lines = lines,
                        scroll = scroll,
                        rowCount = rowCount,
                        columnCount = columnCount,
                        focusedRow = focusedRow,
                        focusedColumn = focusedColumn,
                        pointerState = pointerState,
                        isTouch = isTouch,
                        rowEntries = { row ->
                            val rowH = latest.rowHeightsDp.getOrNull(row)
                            val customRowCount = latest.rowHeightsDp.count { it != null }
                            val allSameRowH = rowH != null && rowCount > 1 && latest.rowHeightsDp.size == rowCount && latest.rowHeightsDp.all { it == rowH }
                            tableRowEntries(
                                row = row,
                                rowCount = rowCount,
                                rowColours = List(columnCount) { latest.backgrounds.getOrNull(row)?.getOrNull(it) },
                                onAction = ::onAction,
                                rowHeightDp = rowH,
                                customRowHeightCount = customRowCount,
                                allRowsSameHeight = allSameRowH,
                            )
                        },
                        columnEntries = { column ->
                            val colW = latest.columnWidthsDp.getOrNull(column)
                            val customColCount = latest.columnWidthsDp.count { it != null }
                            val allSameColW = colW != null && columnCount > 1 && latest.columnWidthsDp.size == columnCount && latest.columnWidthsDp.all { it == colW }
                            tableHeaderMenuEntries(
                                column = column,
                                columnCount = columnCount,
                                columnColours = listOf(latest.headerBackgrounds.getOrNull(column)) + latest.backgrounds.map { it.getOrNull(column) },
                                onAction = ::onAction,
                                columnWidthDp = colW,
                                customColumnWidthCount = customColCount,
                                allColumnsSameWidth = allSameColW,
                            )
                        },
                    )
                    TableResizeOverlay(
                        modifier = Modifier.matchParentSize(),
                        lines = lines,
                        scroll = scroll,
                        resizeState = resizeState,
                        scope = resizeScope,
                        isTouch = isTouch,
                        isEnabled = uiState.onAction != null,
                        editing = editing,
                        latestUiState = { latest },
                        onCommitResize = ::onResizeAction,
                    )
                }
            }
        }

        // Under the cells, so that the cell being typed in does not move when the warning comes
        if (renameWarning != null) {
            Text(
                modifier = Modifier.padding(top = MediumPadding),
                text = pluralStringResource(
                    Res.plurals.composition_warning_formulas_read,
                    renameWarning.count,
                    renameWarning.count,
                    renameWarning.name
                ),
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

@Immutable
private class TableColumnAlignments(val alignments: List<NoteeTableAlignment>) {
    override fun equals(other: Any?): Boolean = other is TableColumnAlignments && alignments == other.alignments
    override fun hashCode(): Int = alignments.hashCode()
}

@Immutable
private class TableHeaderRowUiState(
    val columns: List<NoteeTableColumnUiState>,
    val headerSources: List<String>,
    val headerBackgrounds: List<NoteeColor?>,
    val isOnlyRow: Boolean,
) {
    fun sameAs(
        columns: List<NoteeTableColumnUiState>,
        headerSources: List<String>,
        headerBackgrounds: List<NoteeColor?>,
        isOnlyRow: Boolean,
    ): Boolean =
        this.isOnlyRow == isOnlyRow &&
            this.columns == columns &&
            this.headerSources == headerSources &&
            this.headerBackgrounds == headerBackgrounds
}

@Immutable
private class TableRowUiState(
    val row: Int,
    val cells: List<AnnotatedString>,
    val sources: List<String>?,
    val backgrounds: List<NoteeColor?>?,
    val cellImages: List<NoteeTableCellImage?>?,
    val cellCheckboxes: List<Boolean?>?,
    val rowHasMedia: Boolean,
    val isBottomRow: Boolean,
) {
    fun sameAs(
        row: Int,
        cells: List<AnnotatedString>,
        sources: List<String>?,
        backgrounds: List<NoteeColor?>?,
        cellImages: List<NoteeTableCellImage?>?,
        cellCheckboxes: List<Boolean?>?,
        rowHasMedia: Boolean,
        isBottomRow: Boolean,
    ): Boolean =
        this.row == row &&
            this.isBottomRow == isBottomRow &&
            this.rowHasMedia == rowHasMedia &&
            this.cells == cells &&
            this.sources == sources &&
            this.backgrounds == backgrounds &&
            this.cellImages == cellImages &&
            this.cellCheckboxes == cellCheckboxes
}

@Stable
internal class TablePointerState {
    var pointerCell by mutableStateOf<Pair<Int, Int>?>(null)
    var activeGrip by mutableStateOf<Pair<Boolean, Int>?>(null)
}

@Composable
private fun TableGripsOverlay(
    modifier: Modifier,
    lines: GridLines,
    scroll: ScrollState,
    rowCount: Int,
    columnCount: Int,
    focusedRow: Int?,
    focusedColumn: Int?,
    pointerState: TablePointerState,
    isTouch: Boolean,
    rowEntries: @Composable (Int) -> List<NoteeMenuEntry>,
    columnEntries: @Composable (Int) -> List<NoteeMenuEntry>,
) {
    val pointerCell = pointerState.pointerCell
    TableGrips(
        modifier = modifier,
        lines = lines,
        scroll = scroll,
        rowCount = rowCount,
        columnCount = columnCount,
        focusedRow = focusedRow,
        pointedRow = pointerCell?.first,
        focusedColumn = focusedColumn,
        pointedColumn = pointerCell?.second,
        isTouch = isTouch,
        active = pointerState.activeGrip,
        onActiveChange = { grip, isActive ->
            pointerState.activeGrip = if (isActive) grip else pointerState.activeGrip?.takeIf { it != grip }
        },
        rowEntries = rowEntries,
        columnEntries = columnEntries,
    )
}

@Stable
private class TableGridController(
    val latestUiState: State<NoteeTableUiState>,
    val latestSelection: State<CellSelection?>,
) {
    var onSelectCell: (Pair<Int, Int>) -> Unit = {}
    var onMoveCell: (Pair<Int, Int>, NoteeCellMove) -> Unit = { _, _ -> }
    var onLeaveCell: (Pair<Int, Int>) -> Unit = {}
    var onAction: (NoteeTableAction) -> Unit = {}
    var onExtend: (from: Pair<Int, Int>, rows: Int, columns: Int) -> Boolean = { _, _, _ -> false }
    var selectionEntries: @Composable (CellSelection) -> List<NoteeMenuEntry> = { emptyList() }
    var viewer: NoteeLargeViewer? = null
    var insertEntry: NoteeMenuEntry.SubMenu? = null

    fun toggleCheckbox(row: Int, column: Int, next: Boolean) {
        latestUiState.value.onCheckboxToggle?.invoke(row, column, next)
    }

    fun openImage(viewerIndex: Int) {
        viewer?.open(latestUiState.value.menuKey, viewerIndex)
    }

    @Composable
    fun headerMenuEntries(column: Int): List<NoteeMenuEntry> {
        val uiState = latestUiState.value
        val columnCount = uiState.columns.size
        val columnColours = List(1 + uiState.rows.size) { r ->
            if (r == 0) uiState.headerBackgrounds.getOrNull(column)
            else uiState.backgrounds.getOrNull(r - 1)?.getOrNull(column)
        }
        val colW = uiState.columnWidthsDp.getOrNull(column)
        val customColCount = uiState.columnWidthsDp.count { it != null }
        val allSameColW = colW != null && columnCount > 1 && uiState.columnWidthsDp.size == columnCount && uiState.columnWidthsDp.all { it == colW }
        return withTheTablesInsert(
            tableHeaderMenuEntries(
                column = column,
                columnCount = columnCount,
                columnColours = columnColours,
                onAction = onAction,
                columnWidthDp = colW,
                customColumnWidthCount = customColCount,
                allColumnsSameWidth = allSameColW,
            ),
            insertEntry,
        )
    }

    @Composable
    fun bodyMenuEntries(row: Int, column: Int, isSelected: Boolean): List<NoteeMenuEntry> {
        val uiState = latestUiState.value
        val columnCount = uiState.columns.size
        val rowCount = uiState.rows.size
        val rowColours = List(columnCount) { uiState.backgrounds.getOrNull(row)?.getOrNull(it) }
        val columnColours = List(1 + rowCount) { r ->
            if (r == 0) uiState.headerBackgrounds.getOrNull(column)
            else uiState.backgrounds.getOrNull(r - 1)?.getOrNull(column)
        }
        val rowH = uiState.rowHeightsDp.getOrNull(row)
        val customRowCount = uiState.rowHeightsDp.count { it != null }
        val allSameRowH = rowH != null && rowCount > 1 && uiState.rowHeightsDp.size == rowCount && uiState.rowHeightsDp.all { it == rowH }
        val colW = uiState.columnWidthsDp.getOrNull(column)
        val customColCount = uiState.columnWidthsDp.count { it != null }
        val allSameColW = colW != null && columnCount > 1 && uiState.columnWidthsDp.size == columnCount && uiState.columnWidthsDp.all { it == colW }
        val rowEntries = tableRowMenuEntries(
            row = row,
            rowCount = rowCount,
            column = column,
            columnCount = columnCount,
            rowColours = rowColours,
            columnColours = columnColours,
            onAction = onAction,
            rowHeightDp = rowH,
            customRowHeightCount = customRowCount,
            allRowsSameHeight = allSameRowH,
            columnWidthDp = colW,
            customColumnWidthCount = customColCount,
            allColumnsSameWidth = allSameColW,
        )
        val selected = latestSelection.value?.within(rowCount, columnCount)
        val ownEntries = if (isSelected && selected != null) {
            selectionEntries(selected)
        } else {
            listOf(
                tableColourEntry(listOf(rowColours[column])) { colour ->
                    onAction(NoteeTableAction.ColourCells(NoteeCellRect(row, column, row, column), colour))
                }
            )
        }
        return withTheTablesInsert(ownEntries + NoteeMenuEntry.Divider + rowEntries, insertEntry)
    }
}

private const val UNMEASURED_CELL_WIDTH = -1

private class CachedRowMetrics(
    val cells: List<AnnotatedString>,
    val images: List<NoteeTableCellImage?>?,
    val checkboxes: List<Boolean?>?,
    val unwrappedWidths: IntArray,
    var premeasuredCappedHeights: IntArray? = null,
    var usedContentWidths: IntArray? = null,
    var cellHeights: IntArray? = null,
    var contentHeight: Int = 0,
)

private class TableLayoutMetrics(
    val widths: IntArray,
    val heights: IntArray,
    val contentHeights: IntArray,
    val columnEdges: IntArray,
    val rowEdges: IntArray,
) {
    val totalWidth: Int get() = columnEdges.lastOrNull() ?: 0
    val totalHeight: Int get() = rowEdges.lastOrNull() ?: 0
}

private class TableMetricsCache(
    private val textMeasurer: TextMeasurer,
    private val headerStyle: TextStyle,
    private val bodyStyle: TextStyle,
    private val padH: Int,
    private val padV: Int,
    private val maxCellWidth: Int,
    private val thumbW: Int,
    private val thumbH: Int,
    private val checkboxSize: Int,
) {
    private val singleLineHeaderHeight: Int = textMeasurer.measure(AnnotatedString(""), headerStyle).size.height
    private val singleLineBodyHeight: Int = textMeasurer.measure(AnnotatedString(""), bodyStyle).size.height

    private var cachedHeaderCells: List<AnnotatedString>? = null
    private var cachedHeaderWidths: IntArray? = null
    private var cachedHeaderUsedContentWidths: IntArray? = null
    private var cachedHeaderCellHeights: IntArray? = null
    private var cachedHeaderContentHeight: Int = 0

    private val unwrappedWidthCache = HashMap<AnnotatedString, Int>()
    private val cachedRows = ArrayList<CachedRowMetrics>()

    private fun measureUnwrappedBodyWidth(text: AnnotatedString): Int {
        if (text.isEmpty()) return padH
        unwrappedWidthCache[text]?.let { return it }
        val w = textMeasurer.measure(text, bodyStyle).size.width + padH
        if (unwrappedWidthCache.size < 2048) unwrappedWidthCache[text] = w
        return w
    }

    fun compute(
        uiState: NoteeTableUiState,
        customColWidthsPx: IntArray,
        customRowMinHeightsPx: IntArray,
    ): TableLayoutMetrics {
        val columnCount = uiState.columns.size
        val rowCount = uiState.rows.size
        if (columnCount == 0) {
            return TableLayoutMetrics(IntArray(0), IntArray(0), IntArray(0), IntArray(1), IntArray(1))
        }

        val widths = IntArray(columnCount) { c ->
            customColWidthsPx.getOrNull(c)?.takeIf { it > 0 } ?: 0
        }
        val isCustomCol = BooleanArray(columnCount) { widths[it] > 0 }
        val headerCells = List(columnCount) { uiState.columns[it].header }
        val headerWidths = if (cachedHeaderCells == headerCells && cachedHeaderWidths?.size == columnCount) {
            cachedHeaderWidths!!
        } else {
            IntArray(columnCount) { c ->
                val text = headerCells[c]
                if (text.isEmpty()) padH else textMeasurer.measure(text, headerStyle).size.width + padH
            }.also {
                cachedHeaderCells = headerCells
                cachedHeaderWidths = it
                cachedHeaderUsedContentWidths = null
                cachedHeaderCellHeights = null
            }
        }
        for (c in 0 until columnCount) {
            if (!isCustomCol[c]) {
                widths[c] = maxOf(widths[c], headerWidths[c].coerceAtMost(maxCellWidth))
            }
        }

        val maxContentWidth = (maxCellWidth - padH).coerceAtLeast(1)
        val rowEntries = ArrayList<CachedRowMetrics>(rowCount)
        for (r in 0 until rowCount) {
            val rowCells = uiState.rows[r]
            val rowImages = uiState.cellImages.getOrNull(r)
            val rowCheckboxes = uiState.cellCheckboxes.getOrNull(r)
            val prev = cachedRows.getOrNull(r)
            val entry = if (
                prev != null &&
                prev.unwrappedWidths.size == columnCount &&
                prev.cells == rowCells &&
                prev.images == rowImages &&
                prev.checkboxes == rowCheckboxes
            ) {
                prev
            } else {
                var preCappedHeights: IntArray? = null
                val cellWidths = IntArray(columnCount) { c ->
                    when {
                        rowImages?.getOrNull(c) != null -> thumbW + padH
                        rowCheckboxes?.getOrNull(c) != null -> checkboxSize + padH
                        isCustomCol[c] -> UNMEASURED_CELL_WIDTH
                        else -> {
                            val text = rowCells.getOrNull(c)
                            if (text == null || text.isEmpty()) {
                                padH
                            } else if (widths[c] >= maxCellWidth) {
                                // Column already reached MaxCellWidth: measure once at maxContentWidth
                                val measured = textMeasurer.measure(
                                    text,
                                    bodyStyle,
                                    constraints = Constraints(maxWidth = maxContentWidth),
                                )
                                if (preCappedHeights == null) preCappedHeights = IntArray(columnCount) { -1 }
                                preCappedHeights!![c] = measured.size.height + padV
                                UNMEASURED_CELL_WIDTH
                            } else {
                                measureUnwrappedBodyWidth(text)
                            }
                        }
                    }
                }
                CachedRowMetrics(rowCells, rowImages, rowCheckboxes, cellWidths, premeasuredCappedHeights = preCappedHeights).also {
                    if (r < cachedRows.size) cachedRows[r] = it else cachedRows.add(it)
                }
            }
            rowEntries.add(entry)
            for (c in 0 until columnCount) {
                if (isCustomCol[c]) continue
                var w = entry.unwrappedWidths[c]
                if (w == UNMEASURED_CELL_WIDTH && widths[c] < maxCellWidth) {
                    val text = entry.cells.getOrNull(c)
                    w = if (text == null || text.isEmpty()) padH else measureUnwrappedBodyWidth(text)
                    entry.unwrappedWidths[c] = w
                }
                if (w >= 0) {
                    widths[c] = maxOf(widths[c], w.coerceAtMost(maxCellWidth))
                }
            }
        }
        while (cachedRows.size > rowCount) {
            cachedRows.removeAt(cachedRows.lastIndex)
        }

        val contentMaxWidths = IntArray(columnCount) { (widths[it] - padH).coerceAtLeast(1) }
        val contentHeights = IntArray(1 + rowCount)
        val heights = IntArray(1 + rowCount)

        val prevHeaderUsed = cachedHeaderUsedContentWidths
        val prevHeaderCellH = cachedHeaderCellHeights
        val headerContentH = if (prevHeaderUsed != null && prevHeaderUsed.contentEquals(contentMaxWidths)) {
            cachedHeaderContentHeight
        } else {
            val cellH = if (prevHeaderCellH != null && prevHeaderCellH.size == columnCount) prevHeaderCellH else IntArray(columnCount)
            var maxH = 0
            for (c in 0 until columnCount) {
                val h = if (prevHeaderUsed != null && prevHeaderCellH != null && prevHeaderUsed.size == columnCount && prevHeaderUsed[c] == contentMaxWidths[c]) {
                    cellH[c]
                } else {
                    val text = headerCells[c]
                    val measuredH = when {
                        text.isEmpty() -> singleLineHeaderHeight + padV
                        headerWidths[c] <= widths[c] && text.spanStyles.isEmpty() && '\n' !in text.text ->
                            singleLineHeaderHeight + padV
                        else -> textMeasurer.measure(text, headerStyle, constraints = Constraints(maxWidth = contentMaxWidths[c])).size.height + padV
                    }
                    cellH[c] = measuredH
                    measuredH
                }
                if (h > maxH) maxH = h
            }
            cachedHeaderUsedContentWidths = contentMaxWidths.copyOf()
            cachedHeaderCellHeights = cellH
            cachedHeaderContentHeight = maxH
            maxH
        }
        contentHeights[0] = headerContentH
        heights[0] = maxOf(headerContentH, customRowMinHeightsPx.getOrElse(0) { 0 })

        for (r in 0 until rowCount) {
            val entry = rowEntries[r]
            val used = entry.usedContentWidths
            val prevCellH = entry.cellHeights
            val rowContentH = if (used != null && used.contentEquals(contentMaxWidths)) {
                entry.contentHeight
            } else {
                val cellH = if (prevCellH != null && prevCellH.size == columnCount) prevCellH else IntArray(columnCount)
                var maxH = 0
                val rowCells = entry.cells
                val rowImages = entry.images
                val rowCheckboxes = entry.checkboxes
                for (c in 0 until columnCount) {
                    val h = if (used != null && prevCellH != null && used.size == columnCount && used[c] == contentMaxWidths[c]) {
                        cellH[c]
                    } else {
                        val preCappedH = entry.premeasuredCappedHeights?.getOrNull(c) ?: -1
                        val measuredH = when {
                            rowImages?.getOrNull(c) != null -> naturalTableThumbHeightPx(contentMaxWidths[c], thumbW, thumbH) + padV
                            rowCheckboxes?.getOrNull(c) != null -> checkboxSize + padV
                            preCappedH >= 0 && contentMaxWidths[c] == maxContentWidth -> preCappedH
                            else -> {
                                val text = rowCells.getOrNull(c)
                                when {
                                    text == null || text.isEmpty() -> singleLineBodyHeight + padV
                                    entry.unwrappedWidths[c] in 0..widths[c] && text.spanStyles.isEmpty() && '\n' !in text.text ->
                                        singleLineBodyHeight + padV
                                    else -> textMeasurer.measure(
                                        text,
                                        bodyStyle,
                                        constraints = Constraints(maxWidth = contentMaxWidths[c]),
                                    ).size.height + padV
                                }
                            }
                        }
                        cellH[c] = measuredH
                        measuredH
                    }
                    if (h > maxH) maxH = h
                }
                entry.usedContentWidths = contentMaxWidths
                entry.cellHeights = cellH
                entry.contentHeight = maxH
                maxH
            }
            contentHeights[1 + r] = rowContentH
            heights[1 + r] = maxOf(rowContentH, customRowMinHeightsPx.getOrElse(1 + r) { 0 })
        }

        val columnEdges = IntArray(columnCount + 1)
        for (c in 0 until columnCount) columnEdges[c + 1] = columnEdges[c] + widths[c]
        val rowEdges = IntArray(1 + rowCount + 1)
        for (r in 0 until 1 + rowCount) rowEdges[r + 1] = rowEdges[r] + heights[r]
        return TableLayoutMetrics(widths, heights, contentHeights, columnEdges, rowEdges)
    }
}

private fun findBodyRowAtY(rowEdges: IntArray, rowCount: Int, y: Int): Int {
    if (rowCount <= 1) return 0
    var lo = 0
    var hi = rowCount - 1
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        // Body row `mid` starts at `rowEdges[1 + mid]`.
        if (rowEdges[1 + mid] <= y) lo = mid else hi = mid - 1
    }
    return lo
}

// The header cells, then the cells of each row, laid out on a grid. A tap on a cell gives it
// the focus, unless the table is read-only
@Composable
private fun NoteeTableCells(
    lines: GridLines,
    uiState: NoteeTableUiState,
    editing: Pair<Int, Int>?,
    resizeState: TableResizeState,
    onSelectCell: (Pair<Int, Int>) -> Unit,
    onMoveCell: (Pair<Int, Int>, NoteeCellMove) -> Unit,
    onLeaveCell: (Pair<Int, Int>) -> Unit,
    onAction: (NoteeTableAction) -> Unit,
    isInPane: Boolean,
    selection: CellSelection?,
    onSelect: (CellSelection, isTouch: Boolean) -> Unit,
    onEndSelection: () -> Unit,
    onDragAway: () -> Unit,
    onExtend: (from: Pair<Int, Int>, rows: Int, columns: Int) -> Boolean,
    selectionEntries: @Composable (CellSelection) -> List<NoteeMenuEntry>,
) {
    val columnCount = uiState.columns.size
    val rowCount = uiState.rows.size
    val shape = RoundedCornerShape(CornerShapeInSize)
    val latestUiState = rememberUpdatedState(uiState)
    val latestSelection = rememberUpdatedState(selection)
    val latestEditing by rememberUpdatedState(editing)
    val selected = selection?.within(rowCount, columnCount)
    val selRect = selected?.rect
    val isSingleCellSelection = selected?.isOneCell != false

    val controller = remember {
        TableGridController(
            latestUiState = latestUiState,
            latestSelection = latestSelection,
        )
    }
    controller.onSelectCell = onSelectCell
    controller.onMoveCell = onMoveCell
    controller.onLeaveCell = onLeaveCell
    controller.onAction = onAction
    controller.onExtend = onExtend
    controller.selectionEntries = selectionEntries
    val viewer = LocalNoteeLargeViewer.current?.takeIf { LocalPictureLoads.current == null }
    controller.viewer = viewer
    controller.insertEntry = LocalPaneItemInsert.current?.entry

    val canEdit = uiState.onCellChange != null
    val canToggleCheckbox = uiState.onCheckboxToggle != null
    val hasToolbar = uiState.toolbar != null
    val hasViewer = viewer != null
    val menuKey = uiState.menuKey

    val rawAlignments = remember(uiState.columns) {
        TableColumnAlignments(uiState.columns.map { it.alignment })
    }
    val headerHolder = remember { arrayOfNulls<TableHeaderRowUiState>(1) }
    val headerRowState = remember(uiState.columns, uiState.headerSources, uiState.headerBackgrounds, rowCount) {
        val isOnlyRow = rowCount == 0
        val prev = headerHolder[0]
        if (prev != null && prev.sameAs(uiState.columns, uiState.headerSources, uiState.headerBackgrounds, isOnlyRow)) {
            prev
        } else {
            TableHeaderRowUiState(uiState.columns, uiState.headerSources, uiState.headerBackgrounds, isOnlyRow).also {
                headerHolder[0] = it
            }
        }
    }
    val cachedRowStates = remember { ArrayList<TableRowUiState>() }
    val rowStates = remember(uiState, cachedRowStates) {
        List(rowCount) { r ->
            val cells = uiState.rows[r]
            val sources = uiState.sources.getOrNull(r)
            val backgrounds = uiState.backgrounds.getOrNull(r)
            val cellImages = uiState.cellImages.getOrNull(r)
            val cellCheckboxes = uiState.cellCheckboxes.getOrNull(r)
            val rowHasMedia = cellImages?.any { it != null } == true
            val isBottomRow = r == rowCount - 1
            val prev = cachedRowStates.getOrNull(r)
            if (prev != null && prev.sameAs(r, cells, sources, backgrounds, cellImages, cellCheckboxes, rowHasMedia, isBottomRow)) {
                prev
            } else {
                TableRowUiState(r, cells, sources, backgrounds, cellImages, cellCheckboxes, rowHasMedia, isBottomRow).also {
                    if (r < cachedRowStates.size) cachedRowStates[r] = it else cachedRowStates.add(it)
                }
            }
        }.also {
            while (cachedRowStates.size > rowCount) cachedRowStates.removeAt(cachedRowStates.lastIndex)
        }
    }

    val reportRowEnd = LocalPageBreaks.current
    val rowEnd = if (reportRowEnd == null) Modifier else Modifier.onGloballyPositioned(reportRowEnd)

    val gridModifier = Modifier
        .cellSelection(
            lines = lines,
            isEnabled = isInPane && canEdit,
            selection = { latestSelection.value },
            focused = { latestEditing },
            onSelect = onSelect,
            onEnd = onEndSelection,
            onDragAway = onDragAway,
            isResizing = { resizeState.isDragging },
        )
        .clip(shape)
        .border(1.dp, Notee.colors.borderSoft, shape)
        .cellSelectionDrawn(lines, { latestSelection.value }, Notee.colors.accent, DefaultBorderSize, CornerShapeInSize)

    val density = LocalDensity.current
    val viewport = LocalPaneViewport.current
    val shouldVirtualize = !LocalDrawsPdf.current &&
        reportRowEnd == null &&
        viewport != null &&
        columnCount > 0 &&
        rowCount > VIRTUALIZE_ROW_THRESHOLD

    if (shouldVirtualize) {
        val textMeasurer = rememberTextMeasurer(cacheSize = 64)
        val baseBodyStyle = NoteeStyle().copy(fontWeight = FontWeight.Normal)
        val baseHeaderStyle = baseBodyStyle.copy(fontWeight = FontWeight.Bold)
        val padH = with(density) { MediumPadding.roundToPx() * 2 }
        val padV = with(density) { (MediumPadding / 2).roundToPx() * 2 }
        val maxCellWidth = with(density) { MaxCellWidth.roundToPx() }
        val thumbW = with(density) { TableThumbWidth.roundToPx() }
        val thumbH = with(density) { TableThumbHeight.roundToPx() }
        val checkboxSize = with(density) { 18.dp.roundToPx() }

        val customColWidthsPx = remember(uiState.columnWidthsDp, columnCount, density) {
            IntArray(columnCount) { c ->
                uiState.columnWidthsDp.getOrNull(c)?.let { with(density) { it.dp.roundToPx() } } ?: 0
            }
        }
        val customRowMinHeightsPx = remember(uiState.headerHeightDp, uiState.rowHeightsDp, rowCount, density) {
            IntArray(1 + rowCount) { gr ->
                val dp = if (gr == 0) uiState.headerHeightDp else uiState.rowHeightsDp.getOrNull(gr - 1)
                dp?.let { with(density) { it.dp.roundToPx() } } ?: 0
            }
        }

        val metricsCache = remember(
            textMeasurer, baseHeaderStyle, baseBodyStyle, padH, padV, maxCellWidth, thumbW, thumbH, checkboxSize,
        ) {
            TableMetricsCache(
                textMeasurer = textMeasurer,
                headerStyle = baseHeaderStyle,
                bodyStyle = baseBodyStyle,
                padH = padH,
                padV = padV,
                maxCellWidth = maxCellWidth,
                thumbW = thumbW,
                thumbH = thumbH,
                checkboxSize = checkboxSize,
            )
        }
        val metrics = remember(uiState, customColWidthsPx, customRowMinHeightsPx, metricsCache) {
            metricsCache.compute(uiState, customColWidthsPx, customRowMinHeightsPx).also { computed ->
                lines.columns = computed.columnEdges
                lines.rows = computed.rowEdges
                lines.naturalRowHeights = computed.contentHeights
            }
        }

        val topItemKey = LocalPaneTopItemKey.current
        val topItemIndex = LocalPaneTopItemIndex.current
        val windowHeightPx = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
        var gridOffsetInTopItem by remember(topItemKey) { mutableIntStateOf(0) }

        val visibleRangeState = remember(viewport, topItemKey, topItemIndex, metrics, windowHeightPx) {
            derivedStateOf {
                val layoutInfo = viewport.scrollState.layoutInfo
                val viewportHeight = layoutInfo.viewportSize.height.takeIf { it > 0 } ?: windowHeightPx
                val totalGridHeight = metrics.totalHeight
                val topInfo = if (topItemKey != null) {
                    layoutInfo.visibleItemsInfo.firstOrNull { it.key == topItemKey }
                } else {
                    null
                }
                val (visibleTop, visibleBottom) = if (topInfo != null) {
                    val gridTopInContent = topInfo.offset + gridOffsetInTopItem
                    val vTop = (layoutInfo.viewportStartOffset - gridTopInContent).coerceIn(0, totalGridHeight)
                    val vBottom = (layoutInfo.viewportEndOffset - gridTopInContent).coerceIn(vTop, totalGridHeight)
                    vTop to vBottom
                } else {
                    val firstIdx = viewport.scrollState.firstVisibleItemIndex
                    val firstOffset = viewport.scrollState.firstVisibleItemScrollOffset
                    val vTop = if (topItemIndex >= 0 && firstIdx == topItemIndex) {
                        (firstOffset - gridOffsetInTopItem).coerceIn(0, totalGridHeight)
                    } else {
                        0
                    }
                    val vBottom = (vTop + viewportHeight).coerceIn(vTop, totalGridHeight)
                    vTop to vBottom
                }
                val firstRow = findBodyRowAtY(metrics.rowEdges, rowCount, visibleTop)
                val lastRow = findBodyRowAtY(metrics.rowEdges, rowCount, (visibleBottom - 1).coerceAtLeast(visibleTop))
                val start = (firstRow - VIRTUALIZE_OVERSCAN_ROWS).coerceAtLeast(0)
                val end = (lastRow + VIRTUALIZE_OVERSCAN_ROWS).coerceAtMost(rowCount - 1)
                start..end
            }
        }

        SubcomposeLayout(
            modifier = gridModifier.onGloballyPositioned { coords ->
                val list = viewport.listCoordinates
                val topInfo = topItemKey?.let { key ->
                    viewport.scrollState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
                }
                if (list != null && list.isAttached && coords.isAttached && topInfo != null) {
                    val gridYInList = list.localPositionOf(coords, Offset.Zero).y
                    val itemYInList = (topInfo.offset - viewport.scrollState.layoutInfo.viewportStartOffset).toFloat()
                    val offset = (gridYInList - itemYInList).roundToInt().coerceAtLeast(0)
                    if (gridOffsetInTopItem != offset) {
                        gridOffsetInTopItem = offset
                    }
                }
            }
        ) { constraints ->
            // Read live/pending resize strictly inside MeasureScope so drag frames never recompose cells
            val active = resizeState.activeDrag
            val pending = if (active == null) resizeState.pendingCommit else null
            val liveApplyAll = active?.applyToAll ?: pending?.applyToAll ?: false
            val liveColIdx = when {
                active?.edge?.axis == TableResizeAxis.Column -> active.edge.index
                pending?.edge?.axis == TableResizeAxis.Column && pending.targetSizePx != null -> pending.edge.index
                else -> -1
            }
            val liveColW = when {
                active?.edge?.axis == TableResizeAxis.Column -> active.currentSizePx
                pending?.edge?.axis == TableResizeAxis.Column && pending.targetSizePx != null -> pending.targetSizePx
                else -> 0
            }
            val liveRowGridIdx = when {
                active?.edge?.axis == TableResizeAxis.Row -> active.edge.index + 1
                pending?.edge?.axis == TableResizeAxis.Row -> pending.edge.index + 1
                else -> -1
            }
            val liveRowMinH = when {
                active?.edge?.axis == TableResizeAxis.Row -> active.currentSizePx
                pending?.edge?.axis == TableResizeAxis.Row -> pending.targetSizePx ?: 0
                else -> -1
            }

            val range = visibleRangeState.value
            val editingRow = editing?.first?.takeIf { it in 0 until rowCount }
            val mountedRowCount = (range.last - range.first + 1) + if (editingRow != null && editingRow !in range) 1 else 0
            val mountedRows = IntArray(mountedRowCount)
            var idx = 0
            if (editingRow != null && editingRow < range.first) {
                mountedRows[idx++] = editingRow
            }
            for (r in range) mountedRows[idx++] = r
            if (editingRow != null && editingRow > range.last) {
                mountedRows[idx++] = editingRow
            }

            val widths = metrics.widths.copyOf()
            if (liveColIdx in 0 until columnCount && liveColW > 0) {
                if (liveApplyAll) {
                    for (c in 0 until columnCount) widths[c] = liveColW
                } else {
                    widths[liveColIdx] = liveColW
                }
            }
            val heights = metrics.heights.copyOf()
            val naturalHeights = metrics.contentHeights.copyOf()

            val headerEditingCol = if (editing?.first == NOTEE_HEADER_ROW) editing.second else -1
            val headerMeasurables = subcompose(-1) {
                TableHeaderRowCells(
                    headerState = headerRowState,
                    editingColumn = headerEditingCol,
                    canEdit = canEdit,
                    isInPane = isInPane,
                    menuKey = menuKey,
                    hasToolbar = hasToolbar,
                    controller = controller,
                    rowEndModifier = rowEnd,
                )
            }
            if (headerEditingCol in 0 until columnCount && customColWidthsPx[headerEditingCol] <= 0 && !(liveColIdx >= 0 && (liveApplyAll || headerEditingCol == liveColIdx))) {
                val editW = headerMeasurables[headerEditingCol].maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maxCellWidth)
                if (editW > widths[headerEditingCol]) widths[headerEditingCol] = editW
            }

            val rowMeasurableList = Array(mountedRowCount) { i ->
                val r = mountedRows[i]
                val rowState = rowStates[r]
                val isRowInSelection = selRect != null && r in selRect.top..selRect.bottom
                val selLeft = if (isRowInSelection) selRect!!.left else -1
                val selRight = if (isRowInSelection) selRect!!.right else -1
                val editingCol = if (editing?.first == r) editing.second else -1
                val measurables = subcompose(r) {
                    TableBodyRowCells(
                        rowState = rowState,
                        alignments = rawAlignments,
                        editingColumn = editingCol,
                        selectedLeft = selLeft,
                        selectedRight = selRight,
                        isSingleCellSelected = isSingleCellSelection,
                        canEdit = canEdit,
                        canToggleCheckbox = canToggleCheckbox,
                        isInPane = isInPane,
                        menuKey = menuKey,
                        hasToolbar = hasToolbar,
                        hasViewer = hasViewer,
                        controller = controller,
                        rowEndModifier = rowEnd,
                    )
                }
                if (editingCol in 0 until columnCount && customColWidthsPx[editingCol] <= 0 && !(liveColIdx >= 0 && (liveApplyAll || editingCol == liveColIdx))) {
                    val editW = measurables[editingCol].maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maxCellWidth)
                    if (editW > widths[editingCol]) widths[editingCol] = editW
                }
                measurables
            }

            // Recompute natural heights only for header + currently mounted rows during a live drag;
            // off-screen rows stay at their cached heights for smooth 120 FPS resizing.
            var headerNaturalH = 0
            for (c in 0 until columnCount) {
                val h = headerMeasurables[c].minIntrinsicHeight(widths[c])
                if (h > headerNaturalH) headerNaturalH = h
            }
            naturalHeights[0] = headerNaturalH
            val headerMinH = if (!liveApplyAll && liveRowGridIdx == 0 && liveRowMinH >= 0) liveRowMinH else customRowMinHeightsPx[0]
            heights[0] = maxOf(headerNaturalH, headerMinH)
            val headerPlaceables = Array(columnCount) { c ->
                headerMeasurables[c].measure(Constraints.fixed(widths[c], heights[0]))
            }
            if (liveRowGridIdx >= 0 && liveApplyAll && liveRowMinH >= 0) {
                for (gr in 1..rowCount) {
                    heights[gr] = maxOf(naturalHeights[gr], liveRowMinH)
                }
            }

            val rowPlaceables = Array(mountedRowCount) { i ->
                val r = mountedRows[i]
                val gr = 1 + r
                val measurables = rowMeasurableList[i]
                var rowNaturalH = 0
                for (c in 0 until columnCount) {
                    val h = measurables[c].minIntrinsicHeight(widths[c])
                    if (h > rowNaturalH) rowNaturalH = h
                }
                naturalHeights[gr] = rowNaturalH
                val rowMinH = if (liveRowGridIdx >= 0 && (liveApplyAll || liveRowGridIdx == gr) && liveRowMinH >= 0) liveRowMinH else customRowMinHeightsPx[gr]
                val rowH = maxOf(rowNaturalH, rowMinH)
                heights[gr] = rowH
                Array(columnCount) { c ->
                    measurables[c].measure(Constraints.fixed(widths[c], rowH))
                }
            }

            val colEdges = IntArray(columnCount + 1)
            for (c in 0 until columnCount) colEdges[c + 1] = colEdges[c] + widths[c]
            val rowEdges = IntArray(1 + rowCount + 1)
            for (r in 0 until 1 + rowCount) rowEdges[r + 1] = rowEdges[r] + heights[r]
            lines.columns = colEdges
            lines.rows = rowEdges
            lines.naturalRowHeights = naturalHeights

            val totalWidth = colEdges.last().coerceAtMost(constraints.maxWidth)
            val totalHeight = rowEdges.last().coerceAtMost(constraints.maxHeight)
            layout(totalWidth, totalHeight) {
                for (c in 0 until columnCount) {
                    headerPlaceables[c].placeRelative(colEdges[c], 0)
                }
                for (i in 0 until mountedRowCount) {
                    val y = rowEdges[1 + mountedRows[i]]
                    val rowPlaced = rowPlaceables[i]
                    for (c in 0 until columnCount) {
                        rowPlaced[c].placeRelative(colEdges[c], y)
                    }
                }
            }
        }
        return
    }

    val nonVirtColWidthsPx = remember(uiState.columnWidthsDp, columnCount, density) {
        IntArray(columnCount) { c ->
            uiState.columnWidthsDp.getOrNull(c)?.let { with(density) { it.dp.roundToPx() } } ?: 0
        }
    }
    val nonVirtRowMinHeightsPx = remember(uiState.headerHeightDp, uiState.rowHeightsDp, rowCount, density) {
        IntArray(1 + rowCount) { gr ->
            val dp = if (gr == 0) uiState.headerHeightDp else uiState.rowHeightsDp.getOrNull(gr - 1)
            dp?.let { with(density) { it.dp.roundToPx() } } ?: 0
        }
    }

    Layout(
        modifier = gridModifier,
        content = {
            key(-1) {
                TableHeaderRowCells(
                    headerState = headerRowState,
                    editingColumn = if (editing?.first == NOTEE_HEADER_ROW) editing.second else -1,
                    canEdit = canEdit,
                    isInPane = isInPane,
                    menuKey = menuKey,
                    hasToolbar = hasToolbar,
                    controller = controller,
                    rowEndModifier = rowEnd,
                )
            }
            for (r in 0 until rowCount) {
                val isRowInSelection = selRect != null && r in selRect.top..selRect.bottom
                val selLeft = if (isRowInSelection) selRect!!.left else -1
                val selRight = if (isRowInSelection) selRect!!.right else -1
                val editingCol = if (editing?.first == r) editing.second else -1
                key(r) {
                    TableBodyRowCells(
                        rowState = rowStates[r],
                        alignments = rawAlignments,
                        editingColumn = editingCol,
                        selectedLeft = selLeft,
                        selectedRight = selRight,
                        isSingleCellSelected = isSingleCellSelection,
                        canEdit = canEdit,
                        canToggleCheckbox = canToggleCheckbox,
                        isInPane = isInPane,
                        menuKey = menuKey,
                        hasToolbar = hasToolbar,
                        hasViewer = hasViewer,
                        controller = controller,
                        rowEndModifier = rowEnd,
                    )
                }
            }
        }
    ) { cells, constraints ->
        // The parser gives a table one column at least: a table built otherwise draws nothing
        if (columnCount == 0) return@Layout layout(0, 0) {}
        val totalRowCount = cells.size / columnCount
        val maxCellWidth = MaxCellWidth.roundToPx()

        // Read live/pending resize strictly inside MeasureScope so drag frames never recompose cells
        val active = resizeState.activeDrag
        val pending = if (active == null) resizeState.pendingCommit else null
        val liveApplyAll = active?.applyToAll ?: pending?.applyToAll ?: false
        val liveColIdx = when {
            active?.edge?.axis == TableResizeAxis.Column -> active.edge.index
            pending?.edge?.axis == TableResizeAxis.Column -> pending.edge.index
            else -> -1
        }
        val liveColW = when {
            active?.edge?.axis == TableResizeAxis.Column -> active.currentSizePx
            pending?.edge?.axis == TableResizeAxis.Column -> pending.targetSizePx ?: 0
            else -> -1
        }
        val liveRowGridIdx = when {
            active?.edge?.axis == TableResizeAxis.Row -> active.edge.index + 1
            pending?.edge?.axis == TableResizeAxis.Row -> pending.edge.index + 1
            else -> -1
        }
        val liveRowMinH = when {
            active?.edge?.axis == TableResizeAxis.Row -> active.currentSizePx
            pending?.edge?.axis == TableResizeAxis.Row -> pending.targetSizePx ?: 0
            else -> -1
        }

        // A column takes its explicit/live width if set, otherwise the width of its widest cell up to MaxCellWidth
        val widths = IntArray(columnCount) { column ->
            val overrideW = when {
                liveColIdx >= 0 && (liveApplyAll || column == liveColIdx) && liveColW >= 0 -> liveColW
                else -> nonVirtColWidthsPx.getOrElse(column) { 0 }
            }
            if (overrideW > 0) overrideW
            else (0 until totalRowCount).maxOf { row -> cells[row * columnCount + column].maxIntrinsicWidth(Constraints.Infinity) }
                .coerceAtMost(maxCellWidth)
        }
        // Natural content heights (before custom row minHeight), stored for drag-end auto-reset detection
        val naturalHeights = IntArray(totalRowCount) { row ->
            (0 until columnCount).maxOf { column -> cells[row * columnCount + column].minIntrinsicHeight(widths[column]) }
        }
        val heights = IntArray(totalRowCount) { row ->
            val minH = if (liveRowGridIdx >= 0 && (if (liveApplyAll) row >= 1 else row == liveRowGridIdx) && liveRowMinH >= 0) {
                liveRowMinH
            } else {
                nonVirtRowMinHeightsPx.getOrElse(row) { 0 }
            }
            maxOf(naturalHeights[row], minH)
        }
        val placed = cells.mapIndexed { index, cell ->
            cell.measure(Constraints.fixed(widths[index % columnCount], heights[index / columnCount]))
        }
        lines.columns = IntArray(columnCount + 1).also { edges -> for (column in 0 until columnCount) edges[column + 1] = edges[column] + widths[column] }
        lines.rows = IntArray(totalRowCount + 1).also { edges -> for (row in 0 until totalRowCount) edges[row + 1] = edges[row] + heights[row] }
        lines.naturalRowHeights = naturalHeights
        layout(widths.sum().coerceAtMost(constraints.maxWidth), heights.sum().coerceAtMost(constraints.maxHeight)) {
            var y = 0
            for (row in 0 until totalRowCount) {
                var x = 0
                for (column in 0 until columnCount) {
                    placed[row * columnCount + column].placeRelative(x, y)
                    x += widths[column]
                }
                y += heights[row]
            }
        }
    }
}

@Composable
private fun TableHeaderRowCells(
    headerState: TableHeaderRowUiState,
    editingColumn: Int,
    canEdit: Boolean,
    isInPane: Boolean,
    menuKey: String,
    hasToolbar: Boolean,
    controller: TableGridController,
    rowEndModifier: Modifier,
) {
    val columnCount = headerState.columns.size
    for (index in 0 until columnCount) {
        val column = headerState.columns[index]
        TableGridCell(
            row = NOTEE_HEADER_ROW,
            column = index,
            text = column.header,
            alignment = column.alignment,
            isHeader = true,
            isTop = true,
            isBottom = headerState.isOnlyRow,
            isStart = index == 0,
            isEnd = index == columnCount - 1,
            source = headerState.headerSources.getOrNull(index),
            isEditing = editingColumn == index,
            canEdit = canEdit,
            canToggleCheckbox = false,
            isInPane = isInPane,
            cellMenuKey = "$menuKey column $index",
            isSelectedForMenu = false,
            hasTextMenu = true,
            hasToolbar = hasToolbar,
            hasViewer = false,
            background = headerState.headerBackgrounds.getOrNull(index),
            cellImage = null,
            cellCheckbox = null,
            centerVertically = false,
            outer = if (index == 0) rowEndModifier else Modifier,
            controller = controller,
        )
    }
}

@Composable
private fun TableBodyRowCells(
    rowState: TableRowUiState,
    alignments: TableColumnAlignments,
    editingColumn: Int,
    selectedLeft: Int,
    selectedRight: Int,
    isSingleCellSelected: Boolean,
    canEdit: Boolean,
    canToggleCheckbox: Boolean,
    isInPane: Boolean,
    menuKey: String,
    hasToolbar: Boolean,
    hasViewer: Boolean,
    controller: TableGridController,
    rowEndModifier: Modifier,
) {
    val row = rowState.row
    val cells = rowState.cells
    val columnCount = cells.size
    val rowHasMedia = rowState.rowHasMedia
    val isBottom = rowState.isBottomRow
    for (index in 0 until columnCount) {
        val isSelected = selectedLeft >= 0 && index in selectedLeft..selectedRight
        val cellCheckbox = rowState.cellCheckboxes?.getOrNull(index)
        TableGridCell(
            row = row,
            column = index,
            text = cells[index],
            alignment = alignments.alignments[index],
            isHeader = false,
            isTop = false,
            isBottom = isBottom,
            isStart = index == 0,
            isEnd = index == columnCount - 1,
            source = rowState.sources?.getOrNull(index),
            isEditing = editingColumn == index,
            canEdit = canEdit,
            canToggleCheckbox = canToggleCheckbox,
            isInPane = isInPane,
            cellMenuKey = "$menuKey row $row cell $index",
            isSelectedForMenu = isSelected,
            hasTextMenu = !isSelected || isSingleCellSelected,
            hasToolbar = hasToolbar,
            hasViewer = hasViewer,
            background = rowState.backgrounds?.getOrNull(index),
            cellImage = rowState.cellImages?.getOrNull(index),
            cellCheckbox = cellCheckbox,
            centerVertically = rowHasMedia || cellCheckbox != null,
            outer = if (index == 0) rowEndModifier else Modifier,
            controller = controller,
        )
    }
}

private class CellMenuEntriesHolder(var value: List<NoteeMenuEntry> = emptyList())

// Builds cell context menu entries lazily only when this cell's menu is open (retaining the
// built list during the closing fade-out animation).
@Composable
private fun TableCellMenuArea(
    menuKey: String,
    modifier: Modifier,
    isHeader: Boolean,
    row: Int,
    column: Int,
    isSelected: Boolean,
    controller: TableGridController,
    content: @Composable () -> Unit,
) {
    val menus = LocalPaneMenuScope.current?.menus
    if (menus == null) {
        Box(modifier) { content() }
        return
    }
    val isOpen by remember(menus, menuKey) {
        androidx.compose.runtime.derivedStateOf { menus.openMenu?.key == menuKey }
    }
    val holder = remember(menuKey) { CellMenuEntriesHolder() }
    val entries = if (isOpen) {
        (if (isHeader) controller.headerMenuEntries(column) else controller.bodyMenuEntries(row, column, isSelected))
            .also { holder.value = it }
    } else {
        holder.value
    }
    PaneMenuArea(key = menuKey, entries = entries, modifier = modifier, content = content)
}

// A cell's menu with the table's « Insérer » in a group of its own, before what destroys, which stays
// last: the cell keeps the table's own menu, and a block is written under the table
private fun withTheTablesInsert(entries: List<NoteeMenuEntry>, insert: NoteeMenuEntry.SubMenu?): List<NoteeMenuEntry> {
    if (insert == null) return entries
    val destroys = entries.takeLastWhile { it is NoteeMenuEntry.Action && it.isDestructive }
    val keeps = entries.dropLast(destroys.size).dropLastWhile { it == NoteeMenuEntry.Divider }
    return keeps + NoteeMenuEntry.Divider + insert + (if (destroys.isEmpty()) emptyList() else listOf(NoteeMenuEntry.Divider) + destroys)
}

// One cell of the grid, a header (row -1) or a body cell. A tap gives it the focus when it can be
// written. In the pane it opens the menu of its row or of its column, in a wrapper that keeps the
// cell filling its slot; outside the pane's menus it is drawn with no wrapper
@Composable
private fun TableGridCell(
    row: Int,
    column: Int,
    text: AnnotatedString,
    alignment: NoteeTableAlignment,
    isHeader: Boolean,
    isTop: Boolean,
    isBottom: Boolean,
    isStart: Boolean,
    isEnd: Boolean,
    source: String?,
    isEditing: Boolean,
    canEdit: Boolean,
    canToggleCheckbox: Boolean,
    isInPane: Boolean,
    cellMenuKey: String,
    isSelectedForMenu: Boolean,
    hasTextMenu: Boolean,
    hasToolbar: Boolean,
    hasViewer: Boolean,
    background: NoteeColor?,
    cellImage: NoteeTableCellImage?,
    cellCheckbox: Boolean?,
    centerVertically: Boolean,
    outer: Modifier,
    controller: TableGridController,
) {
    val editable = canEdit && source != null
    val isInteractiveCheckbox = cellCheckbox != null && canToggleCheckbox
    val latestCheckbox by rememberUpdatedState(cellCheckbox)
    val tapModifier = when {
        isInteractiveCheckbox -> Modifier.pointerInput(row, column, controller) {
            detectTapGestures {
                val current = latestCheckbox ?: return@detectTapGestures
                controller.toggleCheckbox(row, column, !current)
            }
        }
        cellImage != null && hasViewer && cellImage.viewerIndex >= 0 -> Modifier
        editable -> Modifier.pointerInput(row, column, controller) {
            detectTapGestures { controller.onSelectCell(row to column) }
        }
        else -> Modifier
    }
    val ringShape = if (!editable || !isEditing) RectangleShape else RoundedCornerShape(
        topStart = if (isTop && isStart) CornerShapeInSize else 0.dp,
        topEnd = if (isTop && isEnd) CornerShapeInSize else 0.dp,
        bottomStart = if (isBottom && isStart) CornerShapeInSize else 0.dp,
        bottomEnd = if (isBottom && isEnd) CornerShapeInSize else 0.dp,
    )
    val tint = cellTintOf(background)
    val viewerIndex = if (cellImage != null && hasViewer && cellImage.viewerIndex >= 0) cellImage.viewerIndex else -1

    val cell: @Composable (Modifier) -> Unit = { cellModifier ->
        NoteeTableCell(
            modifier = cellModifier,
            row = row,
            column = column,
            text = text,
            alignment = alignment,
            isHeader = isHeader,
            ringShape = ringShape,
            tint = tint,
            cellImage = cellImage,
            viewerIndex = viewerIndex,
            cellCheckbox = cellCheckbox,
            isInteractiveCheckbox = isInteractiveCheckbox,
            centerVertically = centerVertically,
            isEditing = editable && isEditing,
            source = source,
            hasTextMenu = hasTextMenu,
            hasToolbar = hasToolbar,
            controller = controller,
        )
    }

    if (isInPane) {
        TableCellMenuArea(
            menuKey = cellMenuKey,
            modifier = outer,
            isHeader = isHeader,
            row = row,
            column = column,
            isSelected = isSelectedForMenu,
            controller = controller,
        ) {
            cell(Modifier.fillMaxSize().then(tapModifier))
        }
    } else {
        cell(outer.then(tapModifier))
    }
}

// One cell: its text as the note writes it, where its column lines it up, or the field that edits it
// while it has the focus. The cells of the header are bold on a grey background, and a cell's own
// colour washes over it
@Composable
private fun NoteeTableCell(
    modifier: Modifier,
    row: Int,
    column: Int,
    text: AnnotatedString,
    alignment: NoteeTableAlignment,
    isHeader: Boolean,
    ringShape: Shape = RectangleShape,
    tint: Color? = null,
    cellImage: NoteeTableCellImage? = null,
    viewerIndex: Int = -1,
    cellCheckbox: Boolean? = null,
    isInteractiveCheckbox: Boolean = false,
    centerVertically: Boolean = false,
    isEditing: Boolean = false,
    source: String? = null,
    hasTextMenu: Boolean = true,
    hasToolbar: Boolean = false,
    controller: TableGridController? = null,
) {
    val (boxAlignment, textAlign) = when (alignment) {
        NoteeTableAlignment.Center -> (if (centerVertically) Alignment.Center else Alignment.TopCenter) to TextAlign.Center
        NoteeTableAlignment.Right -> (if (centerVertically) Alignment.CenterEnd else Alignment.TopEnd) to TextAlign.End
        NoteeTableAlignment.Left, NoteeTableAlignment.None -> (if (centerVertically) Alignment.CenterStart else Alignment.TopStart) to TextAlign.Start
    }

    // The cell with the focus has a ring in the accent, as a spreadsheet's cell. A text it refuses
    // turns the ring red and tints the cell, so that it never reads as the focus alone
    val refusedState = if (isEditing) remember { mutableStateOf(false) } else null
    val isRefused = refusedState?.value == true
    val ring = when {
        !isEditing -> null
        isRefused -> Notee.colors.error
        else -> Notee.colors.accent
    }

    Box(
        modifier = modifier
            .then(if (isHeader) Modifier.background(Notee.colors.insetBg) else Modifier)
            .then(if (tint != null) Modifier.background(tint) else Modifier)
            .then(if (isEditing && isRefused) Modifier.background(Notee.colors.error.copy(alpha = 0.12f)) else Modifier)
            .border(0.5.dp, Notee.colors.borderSoft)
            .then(if (ring != null) Modifier.border(DefaultBorderSize, ring, ringShape) else Modifier)
            .padding(horizontal = MediumPadding, vertical = MediumPadding / 2),
        contentAlignment = boxAlignment
    ) {
        val style = NoteeStyle().copy(
            color = Notee.colors.text,
            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
            textAlign = textAlign
        )
        when {
            isEditing && source != null && controller != null -> {
                val uiState = controller.latestUiState.value
                val onCellChange = uiState.onCellChange
                if (onCellChange != null) {
                    val here = row to column
                    val ownTextMenus = remember { PaneTextMenus() }
                    val toolbar = if (hasToolbar) uiState.toolbar else null
                    CompositionLocalProvider(LocalPaneTextMenus provides if (hasTextMenu) LocalPaneTextMenus.current else ownTextMenus) {
                        NoteeTableCellField(
                            source = source,
                            style = style,
                            onWrite = { expected, typed -> onCellChange(row, column, expected, typed) },
                            toolbar = toolbar,
                            onFormat = toolbar?.let { tb -> { expected, formatted -> tb.onFormat(row, column, expected, formatted) } },
                            onUndo = uiState.onUndo,
                            onRedo = uiState.onRedo,
                            onMove = { move -> controller.onMoveCell(here, move) },
                            onLeave = { controller.onLeaveCell(here) },
                            onRefusedChange = { refusedState?.value = it },
                            onExtend = { rows, columns -> controller.onExtend(here, rows, columns) },
                            cellRow = row,
                            cellColumn = column,
                        )
                    }
                }
            }
            cellImage != null -> TableCellThumbnail(
                cellImage = cellImage,
                onOpen = if (viewerIndex >= 0 && controller != null) {
                    remember(controller, viewerIndex) { { controller.openImage(viewerIndex) } }
                } else null,
            )
            cellCheckbox != null -> RoundedCornerCheckbox(
                isChecked = cellCheckbox,
                size = 18f,
                onValueChange = if (isInteractiveCheckbox && controller != null) {
                    remember(controller, row, column) { { next -> controller.toggleCheckbox(row, column, next) } }
                } else {
                    {}
                },
            )
            else -> NoteeInlineText(text = text, style = style)
        }
    }
}

// Adaptive image thumbnail for table cells: uses a lightweight MeasurePolicy without
// BoxWithConstraints/SubcomposeLayout so intrinsic width/height measurement stays deterministic
// and O(1) across large tables, while scaling smoothly to fill available cell space.
private val TableThumbWidth = 68.dp
private val TableThumbHeight = 96.dp
private val TableThumbShape = RoundedCornerShape(6.dp)

private const val TABLE_THUMB_BASE_DECODE_PX = 256
private const val TABLE_THUMB_PDF_DECODE_PX = 1024
private const val TABLE_THUMB_MAX_DECODE_PX = 2048

private fun tableThumbDecodeBucket(maxSidePx: Int): Int = when {
    maxSidePx <= 256 -> 256
    maxSidePx <= 512 -> 512
    maxSidePx <= 1024 -> 1024
    else -> TABLE_THUMB_MAX_DECODE_PX
}

private fun naturalTableThumbHeightPx(availableContentWidthPx: Int, thumbW: Int, thumbH: Int): Int {
    if (availableContentWidthPx <= 0 || availableContentWidthPx >= thumbW) return thumbH
    return ((availableContentWidthPx.toFloat() / thumbW) * thumbH).roundToInt().coerceAtLeast(1)
}

@Composable
private fun TableCellThumbnail(
    cellImage: NoteeTableCellImage,
    onOpen: (() -> Unit)?,
) {
    val path = cellImage.file.path
    val density = LocalDensity.current
    val defaultW = with(density) { TableThumbWidth.roundToPx() }
    val defaultH = with(density) { TableThumbHeight.roundToPx() }
    val forPdf = LocalDrawsPdf.current
    var decodeBucketPx by remember(path, forPdf) {
        mutableIntStateOf(if (forPdf) TABLE_THUMB_PDF_DECODE_PX else TABLE_THUMB_BASE_DECODE_PX)
    }

    var shownPainter: androidx.compose.ui.graphics.painter.Painter? = null
    var imageSize: Size? = null
    if (path.isNotEmpty()) {
        val context = LocalPlatformContext.current
        val request = remember(context, path, decodeBucketPx, forPdf) {
            ImageRequest.Builder(context)
                .data(path)
                .size(coil3.size.Size(Dimension(decodeBucketPx), Dimension(decodeBucketPx)))
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .diskCachePolicy(CachePolicy.DISABLED)
                .apply { if (forPdf) drawableInPdf() }
                .build()
        }
        val currentPainter = rememberAsyncImagePainter(model = request)
        val state by currentPainter.state.collectAsState()
        PictureLoad(isLoading = state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading)

        var lastSuccess by remember(path) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
        val activeSuccess = (state as? AsyncImagePainter.State.Success) ?: lastSuccess
        SideEffect {
            (state as? AsyncImagePainter.State.Success)?.let { lastSuccess = it }
        }
        shownPainter = activeSuccess?.painter ?: currentPainter
        imageSize = activeSuccess?.result?.image?.let { img ->
            if (img.width > 0 && img.height > 0) Size(img.width.toFloat(), img.height.toFloat()) else null
        }
    }

    val clickModifier = if (onOpen != null) {
        Modifier
            .clickable(role = Role.Button, onClick = onOpen)
            .pointerHoverIcon(PointerIcon.Hand)
    } else {
        Modifier
    }

    val measurePolicy = remember(defaultW, defaultH, imageSize) {
        object : MeasurePolicy {
            override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = defaultW
            override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = defaultW
            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                naturalTableThumbHeightPx(width, defaultW, defaultH)
            override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                naturalTableThumbHeightPx(width, defaultW, defaultH)

            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val availW = if (constraints.hasBoundedWidth) constraints.maxWidth else defaultW
                val availH = if (constraints.hasBoundedHeight) constraints.maxHeight else defaultH
                if (availW <= 0 || availH <= 0 || measurables.isEmpty()) {
                    return layout(constraints.minWidth, constraints.minHeight) {}
                }
                val refW = imageSize?.width ?: defaultW.toFloat()
                val refH = imageSize?.height ?: defaultH.toFloat()
                val scale = minOf(availW / refW, availH / refH)
                val minW = constraints.minWidth.coerceIn(1.coerceAtMost(availW), availW)
                val minH = constraints.minHeight.coerceIn(1.coerceAtMost(availH), availH)
                val targetW = (refW * scale).roundToInt().coerceIn(minW, availW)
                val targetH = (refH * scale).roundToInt().coerceIn(minH, availH)
                val placeable = measurables[0].measure(Constraints.fixed(targetW, targetH))
                return layout(targetW, targetH) {
                    placeable.placeRelative(0, 0)
                }
            }
        }
    }

    Layout(
        modifier = Modifier.onSizeChanged { size ->
            if (!forPdf) {
                val nextBucket = tableThumbDecodeBucket(maxOf(size.width, size.height))
                if (nextBucket > decodeBucketPx) {
                    decodeBucketPx = nextBucket
                }
            }
        },
        measurePolicy = measurePolicy,
        content = {
            Box(
                modifier = Modifier
                    .testTag("table_cell_image")
                    .clip(TableThumbShape)
                    .background(Notee.colors.insetBg)
                    .border(0.5.dp, Notee.colors.borderSoft, TableThumbShape)
                    .then(clickModifier),
                contentAlignment = Alignment.Center,
            ) {
                if (shownPainter != null) {
                    Image(
                        painter = shownPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        },
    )
}

// What the cells hold, as typed, and their colours: an action that changed the table changed it
private fun sourcesOf(table: NoteeTableUiState): List<Any> =
    listOf(table.sources, table.headerSources, table.backgrounds, table.headerBackgrounds, table.cellImages, table.cellCheckboxes)

// The cell under a point of the grid: its row (-1 is the header) and its column
private fun GridLines.cellAt(point: Offset): Pair<Int, Int>? {
    val row = rows.indexOfLast { it <= point.y }
    val column = columns.indexOfLast { it <= point.x }
    if (row < 0 || row >= rows.size - 1 || column < 0 || column >= columns.size - 1) return null
    return row - 1 to column
}


// A soft fade where the table is cut while more of it is hidden, on each side, to say that it
// scrolls sideways. The content itself fades, so it is right on any background. Read in the draw
// phase only: a scroll redraws it and recomposes nothing
fun Modifier.fadedAtTheCutEdges(scroll: ScrollState, length: Dp = 28.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = length.toPx().coerceAtMost(size.width / 3f)
            if (scroll.value > 0) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = fade),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scroll.value < scroll.maxValue) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width),
                    topLeft = Offset(size.width - fade, 0f),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

// Picks the column covering the root x coordinate (or the first/last column when outside).
private fun columnForTableX(
    x: Float?,
    place: LayoutCoordinates,
    lines: GridLines,
    scrollValue: Int,
    columnCount: Int,
): Int {
    if (columnCount <= 1 || x == null || !place.isAttached) return 0
    val edges = lines.columns
    if (edges.size < columnCount + 1) return 0
    val localX = x - place.positionInRoot().x + scrollValue
    for (column in 0 until columnCount) {
        if (localX < edges[column + 1]) return column
    }
    return columnCount - 1
}
