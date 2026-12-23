package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.screens.composition.drawableInPdf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBlocks
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneCarets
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
import com.melanoxy.noteelus.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.notee.NoteeCellRect
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.ui.screens.composition.tint
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.notee.noteeCopiedCells
import com.melanoxy.noteelus.notee.noteePastedCells
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.data.local.domain.model.isSelectAllShortcut
import com.melanoxy.noteelus.ui.screens.composition.LocalPageBreaks
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneMenuScope
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneSelection
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneTextMenus
import com.melanoxy.noteelus.ui.screens.composition.PaneTextMenus
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.PaneMenuArea
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneItemInsert
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultBorderSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_warning_formulas_read
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

// How wide a column grows at most: past it, the text of its cells goes on over several lines
private val MaxCellWidth = 240.dp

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
    val currentSources = sourcesOf(uiState)
    LaunchedEffect(pendingFocus, currentSources) {
        val pending = pendingFocus
        if (pending != null && pending.second != currentSources) {
            editing = pending.first
            pendingFocus = null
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

    fun onSelectCell(cell: Pair<Int, Int>) {
        pendingFocus = null
        editing = cell
        selection = null
    }

    val isInPane = LocalPaneMenuScope.current != null && uiState.onAction != null
    // Where the table is in the pane, and the pane's texts: an arrow at its edge leaves it for one
    val paneCarets = LocalPaneCarets.current
    val paneSelection = LocalPaneSelection.current
    val tablePlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestUiState = rememberUpdatedState(uiState)
    val menus = LocalPaneMenuScope.current?.menus
    val clipboard = LocalClipboardManager.current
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
        NoteeCopiedCellColours.text = text
        NoteeCopiedCellColours.colours = (rect.top..rect.bottom).map { row ->
            (rect.left..rect.right).map { column -> latest.backgrounds.getOrNull(row)?.getOrNull(column) }
        }
        runCatching { clipboard.setText(AnnotatedString(text)) }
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

    // The keys of a selection, read before the field of its anchor reads them. Without one, a paste
    // of a spreadsheet's cells into a cell writes them all
    fun onSelectionKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.key in MODIFIER_KEYS) return false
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
    var pointerCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var activeGrip by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    val isTouch = LocalPaneBlocks.current?.isTouch == true
    val focusedRow = editing?.first?.takeIf { it >= 0 }
    val focusedColumn = editing?.takeIf { it.first >= NOTEE_HEADER_ROW }?.second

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
        // still is on its row or column and the grip stays shown
        Box(
            Modifier
                .fillMaxWidth()
                .pointerInput(lines) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            // A finger has no hover: a phone shows the grips of the focused cell
                            if (event.changes.firstOrNull()?.type != PointerType.Mouse) continue
                            when (event.type) {
                                PointerEventType.Enter, PointerEventType.Move -> {
                                    val at = event.changes.first().position
                                    pointerCell = lines.cellAt(Offset(at.x + scroll.value, at.y))
                                }
                                PointerEventType.Exit -> pointerCell = null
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
            TableGrips(
                modifier = Modifier.matchParentSize(),
                lines = lines,
                scroll = scroll,
                rowCount = rowCount,
                columnCount = columnCount,
                rowShown = { row -> tableGripIsShown(row, focusedRow, pointerCell?.first, isTouch) },
                columnShown = { column -> tableGripIsShown(column, focusedColumn, pointerCell?.second, isTouch) },
                isTouch = isTouch,
                active = activeGrip,
                onActiveChange = { grip, isActive -> activeGrip = if (isActive) grip else activeGrip?.takeIf { it != grip } },
                rowEntries = { row ->
                    tableRowEntries(row, rowCount, List(columnCount) { latest.backgrounds.getOrNull(row)?.getOrNull(it) }, ::onAction)
                },
                columnEntries = { column ->
                    tableHeaderMenuEntries(
                        column, columnCount,
                        listOf(latest.headerBackgrounds.getOrNull(column)) + latest.backgrounds.map { it.getOrNull(column) },
                        ::onAction,
                    )
                },
            )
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

// The header cells, then the cells of each row, laid out on a grid. A tap on a cell gives it
// the focus, unless the table is read-only
@Composable
private fun NoteeTableCells(
    lines: GridLines,
    uiState: NoteeTableUiState,
    editing: Pair<Int, Int>?,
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
    val latestSelection by rememberUpdatedState(selection)
    val latestEditing by rememberUpdatedState(editing)
    // The selection's menu comes above the menu of each row it covers
    val selected = selection?.within(rowCount, columnCount)
    val selectedEntries = selected?.let { selectionEntries(it) }
    fun columnColours(column: Int) = listOf(uiState.headerBackgrounds.getOrNull(column)) + uiState.backgrounds.map { it.getOrNull(column) }
    // The table's « Insérer », written under the table, in the menu of each of its cells
    val insert = LocalPaneItemInsert.current?.entry

    Layout(
        modifier = Modifier
            .cellSelection(
                lines = lines,
                isEnabled = isInPane && uiState.onCellChange != null,
                selection = { latestSelection },
                focused = { latestEditing },
                onSelect = onSelect,
                onEnd = onEndSelection,
                onDragAway = onDragAway,
            )
            .clip(shape)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .cellSelectionDrawn(lines, { latestSelection }, Notee.colors.accent, DefaultBorderSize, CornerShapeInSize),
        content = {
            // The first cell of a row ends where the row ends: a page of an export may end there
            val reportRowEnd = LocalPageBreaks.current
            val rowEnd = if (reportRowEnd == null) Modifier else Modifier.onGloballyPositioned(reportRowEnd)

            uiState.columns.forEachIndexed { index, column ->
                TableGridCell(
                    uiState = uiState, row = NOTEE_HEADER_ROW, column = index, text = column.header, isHeader = true,
                    source = uiState.headerSources.getOrNull(index), editing = editing, isInPane = isInPane,
                    menuKey = "${uiState.menuKey} column $index",
                    entries = { withTheTablesInsert(tableHeaderMenuEntries(index, columnCount, columnColours(index), onAction), insert) },
                    background = uiState.headerBackgrounds.getOrNull(index),
                    outer = if (index == 0) rowEnd else Modifier,
                    onSelectCell = onSelectCell, onMoveCell = onMoveCell, onLeaveCell = onLeaveCell,
                )
            }

            uiState.rows.forEachIndexed { row, cells ->
                val rowHasMedia = uiState.cellImages.getOrNull(row)?.any { it != null } == true
                cells.forEachIndexed { index, cell ->
                    val isSelected = selected?.rect?.contains(row to index) == true
                    val cellImage = uiState.cellImages.getOrNull(row)?.getOrNull(index)
                    val cellCheckbox = uiState.cellCheckboxes.getOrNull(row)?.getOrNull(index)
                    TableGridCell(
                        uiState = uiState, row = row, column = index, text = cell, isHeader = false,
                        source = uiState.sources.getOrNull(row)?.getOrNull(index), editing = editing, isInPane = isInPane,
                        menuKey = "${uiState.menuKey} row $row cell $index",
                        entries = {
                            val rowColours = List(columnCount) { uiState.backgrounds.getOrNull(row)?.getOrNull(it) }
                            val rowEntries = tableRowMenuEntries(row, rowCount, index, columnCount, rowColours, columnColours(index), onAction)
                            // A cell outside the selection has its own « Couleur », as the selection has
                            val ownEntries = if (isSelected && selectedEntries != null) selectedEntries else listOf(
                                tableColourEntry(listOf(rowColours[index])) { colour ->
                                    onAction(NoteeTableAction.ColourCells(NoteeCellRect(row, index, row, index), colour))
                                }
                            )
                            withTheTablesInsert(ownEntries + NoteeMenuEntry.Divider + rowEntries, insert)
                        },
                        outer = if (index == 0) rowEnd else Modifier,
                        onSelectCell = onSelectCell, onMoveCell = onMoveCell, onLeaveCell = onLeaveCell,
                        onExtend = { rows, columns -> onExtend(row to index, rows, columns) },
                        // The selection's menu has its own Copier and Coller: the anchor's text gives none
                        hasTextMenu = !isSelected || selected?.isOneCell != false,
                        background = uiState.backgrounds.getOrNull(row)?.getOrNull(index),
                        cellImage = cellImage,
                        cellCheckbox = cellCheckbox,
                        centerVertically = rowHasMedia || cellCheckbox != null,
                    )
                }
            }
        }
    ) { cells, constraints ->
        // The parser gives a table one column at least: a table built otherwise draws nothing
        if (columnCount == 0) return@Layout layout(0, 0) {}
        val totalRowCount = cells.size / columnCount
        val maxCellWidth = MaxCellWidth.roundToPx()
        // A column takes the width of its widest cell on one line, up to the largest width
        val widths = IntArray(columnCount) { column ->
            (0 until totalRowCount).maxOf { row -> cells[row * columnCount + column].maxIntrinsicWidth(Constraints.Infinity) }
                .coerceAtMost(maxCellWidth)
        }
        // A row takes the height of its highest cell at the width of its column
        val heights = IntArray(totalRowCount) { row ->
            (0 until columnCount).maxOf { column -> cells[row * columnCount + column].minIntrinsicHeight(widths[column]) }
        }
        val placed = cells.mapIndexed { index, cell ->
            cell.measure(Constraints.fixed(widths[index % columnCount], heights[index / columnCount]))
        }
        lines.columns = IntArray(columnCount + 1).also { edges -> for (column in 0 until columnCount) edges[column + 1] = edges[column] + widths[column] }
        lines.rows = IntArray(totalRowCount + 1).also { edges -> for (row in 0 until totalRowCount) edges[row + 1] = edges[row] + heights[row] }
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
    uiState: NoteeTableUiState, row: Int, column: Int, text: AnnotatedString, isHeader: Boolean, source: String?,
    editing: Pair<Int, Int>?, isInPane: Boolean, menuKey: String, entries: @Composable () -> List<NoteeMenuEntry>, outer: Modifier,
    onSelectCell: (Pair<Int, Int>) -> Unit, onMoveCell: (Pair<Int, Int>, NoteeCellMove) -> Unit, onLeaveCell: (Pair<Int, Int>) -> Unit,
    onExtend: (rows: Int, columns: Int) -> Boolean = { _, _ -> false }, hasTextMenu: Boolean = true,
    background: NoteeColor? = null,
    cellImage: NoteeTableCellImage? = null,
    cellCheckbox: Boolean? = null,
    centerVertically: Boolean = false,
) {
    val here = row to column
    val onCellChange = uiState.onCellChange
    val onCheckboxToggle = uiState.onCheckboxToggle
    val viewer = LocalNoteeLargeViewer.current?.takeIf { LocalPictureLoads.current == null }
    // The grid is cut to rounded corners: the ring of a cell in a corner follows that corner, or the
    // cut would take a piece of it
    val isTop = row == NOTEE_HEADER_ROW
    val isBottom = row == uiState.rows.lastIndex
    val isStart = column == 0
    val isEnd = column == uiState.columns.lastIndex
    val ringShape = RoundedCornerShape(
        topStart = if (isTop && isStart) CornerShapeInSize else 0.dp,
        topEnd = if (isTop && isEnd) CornerShapeInSize else 0.dp,
        bottomStart = if (isBottom && isStart) CornerShapeInSize else 0.dp,
        bottomEnd = if (isBottom && isEnd) CornerShapeInSize else 0.dp,
    )
    val canEdit = source != null && onCellChange != null
    val isInteractiveCheckbox = cellCheckbox != null && onCheckboxToggle != null
    val tapModifier = when {
        isInteractiveCheckbox -> Modifier.pointerInput(here, cellCheckbox) {
            detectTapGestures { onCheckboxToggle!!(row, column, !cellCheckbox) }
        }
        cellImage != null && viewer != null && cellImage.viewerIndex >= 0 -> Modifier
        canEdit -> Modifier.pointerInput(here) { detectTapGestures { onSelectCell(here) } }
        else -> Modifier
    }

    @Composable
    fun cell(modifier: Modifier) = NoteeTableCell(
        modifier = modifier.then(tapModifier),
        text = text, alignment = uiState.columns[column].alignment, isHeader = isHeader, ringShape = ringShape,
        tint = cellTintOf(background),
        cellImage = cellImage,
        onOpenImage = if (cellImage != null && viewer != null && cellImage.viewerIndex >= 0) {
            { viewer.open(uiState.menuKey, cellImage.viewerIndex) }
        } else null,
        cellCheckbox = cellCheckbox,
        onCheckboxToggle = if (isInteractiveCheckbox) { next -> onCheckboxToggle!!(row, column, next) } else null,
        centerVertically = centerVertically,
        field = if (!canEdit || editing != here) null else { style, onRefusedChange ->
            val ownTextMenus = remember { PaneTextMenus() }
            CompositionLocalProvider(LocalPaneTextMenus provides if (hasTextMenu) LocalPaneTextMenus.current else ownTextMenus) {
                NoteeTableCellField(
                    source = source!!,
                    style = style,
                    onWrite = { expected, typed -> onCellChange!!(row, column, expected, typed) },
                    toolbar = uiState.toolbar,
                    onFormat = uiState.toolbar?.let { toolbar -> { expected, text -> toolbar.onFormat(row, column, expected, text) } },
                    onUndo = uiState.onUndo,
                    onRedo = uiState.onRedo,
                    onMove = { move -> onMoveCell(here, move) },
                    onLeave = { onLeaveCell(here) },
                    onRefusedChange = onRefusedChange,
                    onExtend = onExtend,
                    cellRow = row,
                    cellColumn = column,
                )
            }
        }
    )

    if (isInPane) PaneMenuArea(key = menuKey, entries = entries(), modifier = outer) { cell(Modifier.fillMaxSize()) } else cell(outer)
}

// One cell: its text as the note writes it, where its column lines it up, or the field that edits it
// while it has the focus. The cells of the header are bold on a grey background, and a cell's own
// colour washes over it
@Composable
private fun NoteeTableCell(
    modifier: Modifier,
    text: AnnotatedString,
    alignment: NoteeTableAlignment,
    isHeader: Boolean,
    ringShape: Shape = RectangleShape,
    tint: Color? = null,
    cellImage: NoteeTableCellImage? = null,
    onOpenImage: (() -> Unit)? = null,
    cellCheckbox: Boolean? = null,
    onCheckboxToggle: ((Boolean) -> Unit)? = null,
    centerVertically: Boolean = false,
    field: (@Composable (style: TextStyle, onRefusedChange: (Boolean) -> Unit) -> Unit)? = null,
) {
    val (boxAlignment, textAlign) = when (alignment) {
        NoteeTableAlignment.Center -> (if (centerVertically) Alignment.Center else Alignment.TopCenter) to TextAlign.Center
        NoteeTableAlignment.Right -> (if (centerVertically) Alignment.CenterEnd else Alignment.TopEnd) to TextAlign.End
        NoteeTableAlignment.Left, NoteeTableAlignment.None -> (if (centerVertically) Alignment.CenterStart else Alignment.TopStart) to TextAlign.Start
    }

    // The cell with the focus has a ring in the accent, as a spreadsheet's cell. A text it refuses
    // turns the ring red and tints the cell, so that it never reads as the focus alone
    var isRefused by remember(field != null) { mutableStateOf(false) }
    val ring = when {
        field == null -> null
        isRefused -> Notee.colors.error
        else -> Notee.colors.accent
    }

    Box(
        modifier = modifier
            .then(if (isHeader) Modifier.background(Notee.colors.insetBg) else Modifier)
            .then(if (tint != null) Modifier.background(tint) else Modifier)
            .then(if (field != null && isRefused) Modifier.background(Notee.colors.error.copy(alpha = 0.12f)) else Modifier)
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
            field != null -> field(style) { isRefused = it }
            cellImage != null -> TableCellThumbnail(cellImage = cellImage, onOpen = onOpenImage)
            cellCheckbox != null -> RoundedCornerCheckbox(
                isChecked = cellCheckbox,
                size = 18f,
                onValueChange = { next -> onCheckboxToggle?.invoke(next) },
            )
            else -> NoteeInlineText(text = text, style = style)
        }
    }
}

// Fixed-size image thumbnail for table cells: avoids BoxWithConstraints/SubcomposeLayout so
// NoteeTableCells intrinsic width/height measurement stays deterministic and O(1) across large tables.
private val TableThumbWidth = 68.dp
private val TableThumbHeight = 96.dp
private val TableThumbShape = RoundedCornerShape(6.dp)

@Composable
private fun TableCellThumbnail(
    cellImage: NoteeTableCellImage,
    onOpen: (() -> Unit)?,
) {
    val path = cellImage.file.path
    val clickModifier = if (onOpen != null) {
        Modifier
            .clickable(role = Role.Button, onClick = onOpen)
            .pointerHoverIcon(PointerIcon.Hand)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(width = TableThumbWidth, height = TableThumbHeight)
            .clip(TableThumbShape)
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.borderSoft, TableThumbShape)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (path.isNotEmpty()) {
            val context = LocalPlatformContext.current
            val forPdf = LocalDrawsPdf.current
            val request = remember(path, forPdf) {
                ImageRequest.Builder(context)
                    .data(path)
                    .size(coil3.size.Size(Dimension(160), Dimension(224)))
                    .scale(Scale.FIT)
                    .precision(Precision.INEXACT)
                    .apply { if (forPdf) drawableInPdf() }
                    .build()
            }
            val painter = rememberAsyncImagePainter(model = request)
            val state by painter.state.collectAsState()
            PictureLoad(isLoading = state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading)
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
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
internal fun Modifier.fadedAtTheCutEdges(scroll: ScrollState, length: Dp = 28.dp): Modifier =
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
