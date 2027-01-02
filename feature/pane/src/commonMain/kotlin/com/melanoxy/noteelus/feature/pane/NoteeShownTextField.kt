package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed as isPointerShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.core.designsystem.utils.staysDownAndStill
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.layout.onGloballyPositioned
import com.melanoxy.noteelus.core.database.model.isPaneSelectionKey
import com.melanoxy.noteelus.core.notee.NoteeClipboardPayload
import com.melanoxy.noteelus.core.platform.ProvideNoteeRichTextClipboard
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.addNoteeTextContextMenuItem
import com.melanoxy.noteelus.core.platform.detectGboardChipPaste
import com.melanoxy.noteelus.core.platform.rememberNoteeRichClipboardController
import org.koin.compose.currentKoinScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.linkField.NoteeFormulaField
import com.melanoxy.noteelus.core.designsystem.linkField.NoteeLinkField
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalSuppressDrawerSwipe
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGesturesRect
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Eraser
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Link
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_link
import com.melanoxy.noteelus.core.resources.composition_menu_remove_link
import com.melanoxy.noteelus.core.resources.menu_text_extend_selection
import com.melanoxy.noteelus.core.resources.menu_text_select_all_note
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.staticCompositionLocalOf

// A text of the pane that can be typed in, in its laid-out look. At rest it is the text the pane
// shows, its links working; a tap puts a caret where it fell, and the same text, in the same place
// and the same look, becomes a field. What is typed is written into the note as it goes, and the
// field shows what the note then shows. A paragraph in lot 6e; a title, an item or a quote in 6f
internal class NoteeShownTextController {
    internal val isEditingState = mutableStateOf(false)
    val isEditing: Boolean get() = isEditingState.value

    internal var startEditingAtWindowOffset: ((Offset?) -> Unit)? = null
    internal var hasLinkAtWindowOffset: ((Offset) -> Boolean)? = null

    fun startEditingAt(windowOffset: Offset? = null) {
        startEditingAtWindowOffset?.invoke(windowOffset)
    }

    fun hasLinkAt(windowOffset: Offset): Boolean = hasLinkAtWindowOffset?.invoke(windowOffset) == true
}

@Composable
internal fun NoteeShownTextField(
    text: AnnotatedString,
    style: TextStyle,
    editing: NoteeShownEditing,
    modifier: Modifier = Modifier,
    startsFocused: Boolean = false,
    // The item's menu, which a right click or a long press opens: while the text is typed in, the
    // field's own menu, Couper, Copier, Coller, takes its place
    isItemMenuOpen: Boolean = false,
    closeItemMenu: () -> Unit = {},
    // The key of the pane's menu this text is in, when it gives that menu's state itself
    menuKey: String? = null,
    // What shows while the text is empty, in its style, as a callout's type: nothing is written for it
    placeholder: AnnotatedString? = null,
    // An empty text draws nothing at rest, as the body of a callout that has none
    showsNothingWhenEmpty: Boolean = false,
    // The key the pane gives the caret to this text by, as to an empty line of the note under a gap
    caretKey: String? = null,
    // The rows of the block this text is in, its lines for a paragraph, told where they are laid out
    paneRows: PaneRows? = null,
    activateOnSingleTap: Boolean = true,
    controller: NoteeShownTextController? = null,
) {
    val editor = remember { NoteeShownTextEditor(text, editing.blockNow(), editing) }
    // A text drawn with the focus asked for it, as the paragraph Enter opened in place of the item
    // that goes in the same frame, is a field at once: it takes the focus in that frame, and no key
    // typed after it finds no text to go to
    val editingState = controller?.isEditingState ?: remember { mutableStateOf(startsFocused || editing.focus != null) }
    if (controller != null && (startsFocused || editing.focus != null)) {
        remember(controller) {
            editingState.value = true
            true
        }
    }
    var isEditing by editingState
    val laysOutRows = paneRows?.takeIf { !it.isList }
    // ↑ at its start and ↓ at its end take the caret to the text of the pane above or under it, an
    // empty line of the note included (4.2). Outside the pane, as in an export, there is none
    val carets = LocalPaneCarets.current
    // What is typed here after a tap gave the caret to another text, until it has the focus, is its
    editor.tappedElsewhere = remember(carets, editor) { carets?.let { placed -> { placed.tappedOtherThan(editor) } } ?: NO_TAP }
    val menuScope = LocalPaneMenuScope.current
    val isMenuOpen = isItemMenuOpen || menuKey != null && menuScope?.menus?.openMenu?.key == menuKey
    val closeMenu: () -> Unit = if (menuKey != null) ({ menuScope?.menus?.close() }) else closeItemMenu

    // Each new reading of the note, once
    val read = remember { arrayOf<Any?>(text, editing) }
    if (read[0] !== text || read[1] !== editing) {
        read[0] = text
        read[1] = editing
        editor.onRead(text, editing.blockNow(), editing)
    }

    // The item Enter opened, or the one a Backspace went back to, takes the focus where it asks
    val focus = editing.focus
    LaunchedEffect(focus) {
        if (focus != null) {
            editor.startAt(focus.caret, focus.selectsAll, focus.fromEnd)
            isEditing = true
        }
    }

    // A link's own entries in the pane's menu, for the link under the pointer: Modifier le lien,
    // and Retirer le lien, which keeps its text. A bare address is a link by itself: it can only be
    // given a text
    val linkMenu = remember { LinkMenuTarget() }
    val editLabel = stringResource(Res.string.composition_menu_edit_link)
    val removeLabel = stringResource(Res.string.composition_menu_remove_link)
    val latestLabels by rememberUpdatedState(editLabel to removeLabel)
    val paneMenus = LocalPaneTextMenus.current
    val linkEntries: (Offset) -> List<NoteeMenuEntry> = remember(editor) {
        { at ->
            val range = linkMenu.linkAt(at)
            val edit = range?.let(editor::linkEditAt)?.takeIf { it.link != null }
            if (range == null || edit == null) emptyList() else listOfNotNull(
                NoteeMenuEntry.Action(latestLabels.first, ToolbarIconPack.Link, onClick = {
                    editor.editLinkAt(range)
                    isEditing = true
                }),
                if (edit.link?.isBare == true) null else NoteeMenuEntry.Action(latestLabels.second, ToolbarIconPack.Eraser, onClick = {
                    editor.removeLink(range)
                }),
            )
        }
    }
    // What its caret or its selection offers first in the menu of a right click while it is typed in
    // (row R): the toolbar's marks on the selection; the link, a formula, a field's value, code and a
    // link to a note at the caret. Read at the press, on the selection it then has. A phone keeps
    // the system's own bar over a selection
    val around = remember { TextMenuAround() }
    around.blocks = LocalPaneBlocks.current
    around.insert = LocalPaneItemInsert.current
    val typedEntries: () -> List<NoteeMenuEntry>? = remember(editor) {
        {
            val blocks = around.blocks
            val latestInsert = around.insert
            val labels = blocks?.textLabels
            val toolbar = editor.editing.toolbar
            if (!isEditing || blocks == null || blocks.isTouch || labels == null || toolbar == null) null else {
                editor.endTheBurst()
                val selection = editor.value.selection
                val actions = object : PaneTextActions {
                    override fun format(function: (TextAndSelection) -> TextAndSelection) = editor.formatAt(selection, function)
                    override fun link() = editor.openLinkField(selection)
                    override fun formula() = editor.openFormulaField(selection)
                    override fun value(name: String) {
                        editor.writeAt(selection) { next -> paneValueSources(name, next) }
                    }
                    override val noteLink = latestInsert?.let { insert -> { insert.onInsert(PaneInsertKind.NoteLink) } }
                }
                paneTextMenuEntries(labels, !selection.collapsed, editor.isInAWord(selection), toolbar.takesMarks, toolbar.fieldNames(), actions)
            }
        }
    }
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()
    val clipboardManager = LocalClipboardManager.current
    val touchCaretTracker = LocalPaneTouchCaretTracker.current
    val isTouch = LocalPaneIsTouch.current ?: !platformIsDesktop()
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
    val floatingBarState = LocalPrettyViewFloatingBarState.current
    val haptic = LocalHapticFeedback.current
    val paneSelection = LocalPaneSelection.current
    val paneRemoteCursors = LocalPaneRemoteCursors.current
    val topItemKey = LocalPaneTopItemKey.current
    val textKey = editing.toolbar?.textKey.orEmpty()
    val focusRequester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }

    // Unified paste router:
    // - Code blocks always accept plain text only.
    // - Empty / unwritten paragraphs accept blockRaw (e.g. "# Title" at the top of a note).
    // - Replacing an entire block with a block payload replaces the whole block cleanly.
    // - Pasting inside a non-empty line uses inlineRaw (never injects "# " mid-sentence).
    // - Multi-block payloads fall back to PaneNoteSelection.
    val pastePayloadAt: (NoteeClipboardPayload, TextRange) -> Boolean = { payload, sel ->
        if (!payload.hasFormatting) false
        else {
            val tb = editor.editing.toolbar
            val block = editor.expectedBlock
            if (tb?.takesMarks == false) false
            else when {
                (block == null || (block.text.isEmpty() && sel.min == 0 && sel.max == 0)) && payload.rawForBlock != null ->
                    tb?.pasteRawBlock?.invoke(block, payload.rawForBlock!!) == true ||
                        (paneSelection != null && if (block == null) {
                            paneSelection.onPasteTextInPane(payload.rawForBlock!!, true, null)
                        } else {
                            paneSelection.replaceRangeWithRaw(block.start, block.start, payload.rawForBlock!!)
                        })
                block != null && tb?.isSubBlock != true && editor.committedText.isNotEmpty() && sel.min == 0 && sel.max == editor.committedText.length &&
                    payload.blockRaw != null && paneSelection != null &&
                    paneSelection.replaceRangeWithRaw(block.start, block.start + block.text.length, payload.blockRaw!!) -> true
                payload.rawForInline != null && editor.pasteRaw(payload.rawForInline!!, sel) -> true
                payload.blockRaw != null && paneSelection != null -> {
                    val minSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, sel.min) else null
                    val maxSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, sel.max) else null
                    when {
                        minSrc != null && maxSrc != null && minSrc < maxSrc ->
                            paneSelection.replaceRangeWithRaw(minSrc, maxSrc, payload.blockRaw!!)
                        block == null ->
                            paneSelection.onPasteTextInPane(payload.blockRaw!!, true, null)
                        tb != null ->
                            paneSelection.onPasteTextInPane(payload.blockRaw!!, true, tb.textKey.substringBefore('#').ifEmpty { null })
                        else -> false
                    }
                }
                else -> false
            }
        }
    }
    val prepareCopyPayload: () -> NoteeClipboardPayload? = {
        val sel = editor.value.selection
        val tb = editor.editing.toolbar
        val block = editor.expectedBlock
        if (tb == null || block == null || sel.collapsed || sel.max > editor.value.text.length) null
        else {
            val plain = editor.value.text.substring(sel.min, sel.max)
            val slices = tb.copySlices(block, sel.min, sel.max)
            val html = tb.copyHtml(block, sel.min, sel.max)
            if (slices == null && html.isNullOrEmpty()) null
            else NoteeClipboardPayload(
                plain = plain,
                inlineRaw = slices?.inlineRaw,
                blockRaw = slices?.blockRaw,
                html = html,
            )
        }
    }
    val clipboardController = rememberNoteeRichClipboardController(
        prepareCopyPayload = prepareCopyPayload,
        onPastePayload = { payload ->
            editor.linkField == null && editor.formulaField == null && pastePayloadAt(payload, editor.value.selection)
        },
    )
    val pasteHandler: () -> Boolean = remember(editor, clipboardController) {
        { isEditing && hadFocus && editor.linkField == null && editor.formulaField == null && clipboardController.pasteSync() }
    }
    DisposableEffect(paneMenus, linkEntries, typedEntries, pasteHandler) {
        paneMenus?.addAtPoint(linkEntries)
        paneMenus?.addTyped(typedEntries)
        paneMenus?.addPasteHandler(pasteHandler)
        onDispose {
            paneMenus?.removeAtPoint(linkEntries)
            paneMenus?.removeTyped(typedEntries)
            paneMenus?.removePasteHandler(pasteHandler)
        }
    }

    // How this text takes the caret that ↑ or ↓ sends it, told to the pane each time it is placed
    fun pointAtShown(shownOffset: Int): PaneSelectionPoint? {
        val tb = editor.editing.toolbar ?: return null
        val block = editor.expectedBlock ?: return null
        val clamped = shownOffset.coerceIn(0, editor.value.text.length)
        val source = tb.sourceOffsetOf(block, clamped) ?: return null
        return PaneSelectionPoint(sourceOffset = source, textKey = tb.textKey.ifEmpty { null }, shownOffset = clamped)
    }
    fun reportLocalCursor(selection: TextRange) {
        val tb = editor.editing.toolbar ?: return
        val block = editor.expectedBlock ?: return
        val len = editor.value.text.length
        val startShown = selection.start.coerceIn(0, len)
        val endShown = selection.end.coerceIn(0, len)
        if (startShown != endShown) {
            val mapped = tb.sourceRangeOf?.invoke(block, TextRange(minOf(startShown, endShown), maxOf(startShown, endShown)))
            if (mapped != null) {
                if (startShown <= endShown) tb.onCursorChange(mapped.min, mapped.max)
                else tb.onCursorChange(mapped.max, mapped.min)
                return
            }
        }
        val startSrc = tb.sourceOffsetOf(block, startShown) ?: return
        val endSrc = tb.sourceOffsetOf(block, endShown) ?: startSrc
        tb.onCursorChange(startSrc, endSrc)
    }
    val resolveRemoteCursors: () -> List<DrawnRemoteCursor> = remember(editor, paneRemoteCursors) {
        {
            val cursors = paneRemoteCursors?.cursors.orEmpty()
            val tb = editor.editing.toolbar
            val block = editor.expectedBlock
            if (cursors.isEmpty() || tb == null || block == null) {
                emptyList()
            } else {
                cursors.mapNotNull { cursor ->
                    val caretOffset = tb.shownCaretOf(block, cursor.selectionEnd)
                    val selRange = if (cursor.selectionStart != cursor.selectionEnd) {
                        tb.shownRangeOf(
                            block,
                            minOf(cursor.selectionStart, cursor.selectionEnd),
                            maxOf(cursor.selectionStart, cursor.selectionEnd),
                        )
                    } else {
                        null
                    }
                    if (caretOffset == null && selRange == null) null
                    else DrawnRemoteCursor(
                        deviceId = cursor.deviceId,
                        deviceName = cursor.deviceName,
                        color = lanPeerColor(cursor.colorIndex),
                        caretOffset = caretOffset,
                        selectionRange = selRange,
                    )
                }
            }
        }
    }
    val textTarget = remember(editor, textKey) {
        PaneTextTarget(
            textKey = textKey,
            coordinates = { linkMenu.coordinates },
            layout = { linkMenu.layout },
            shownLength = { linkMenu.text.length },
            sourceOffsetOf = { at ->
                val tb = editor.editing.toolbar
                val block = editor.expectedBlock
                if (tb != null && block != null) tb.sourceOffsetOf(block, at) else null
            },
            selectSingle = { startShown, endShown ->
                val wasEditing = isEditing
                editor.selectRange(startShown, endShown)
                isEditing = true
                if (wasEditing) runCatching { focusRequester.requestFocus() }
            },
            menuKey = { menuScope?.key?.ifEmpty { null } ?: topItemKey },
            blockKey = { topItemKey },
            shownOffsetOf = { src ->
                val tb = editor.editing.toolbar
                val block = editor.expectedBlock
                if (tb != null && block != null && src in block.start..(block.start + block.text.length)) {
                    tb.shownCaretOf(block, src)
                } else null
            },
        )
    }
    if (paneSelection != null && textKey.isNotEmpty()) {
        DisposableEffect(paneSelection, textKey, textTarget) {
            paneSelection.registerTarget(textTarget)
            onDispose { paneSelection.unregisterTarget(textKey, textTarget) }
        }
    }
    // A text that lost the focus a moment ago still has its field until the next frame: it is asked
    // for the focus there, since no new field comes that would take it (arrows held down, 14 November)
    val recordTouchCaret: (Int, Int) -> Unit = { minCaret, maxCaret ->
        if (isTouch) {
            val tracker = touchCaretTracker
            val listCoords = tracker?.listCoordinates ?: around.blocks?.listCoordinates
            val fieldCoords = linkMenu.coordinates
            val laidOut = linkMenu.layout
            if (tracker != null && listCoords != null && listCoords.isAttached && fieldCoords != null && fieldCoords.isAttached && laidOut != null) {
                val computeBottom: () -> Float? = {
                    val liveList = tracker.listCoordinates ?: around.blocks?.listCoordinates
                    val liveField = linkMenu.coordinates
                    val liveLayout = linkMenu.layout
                    if (liveList != null && liveList.isAttached && liveField != null && liveField.isAttached && liveLayout != null) {
                        val textLen = liveLayout.layoutInput.text.length
                        val sRect = liveLayout.getCursorRect(minCaret.coerceIn(0, textLen))
                        val eRect = liveLayout.getCursorRect(maxCaret.coerceIn(0, textLen))
                        liveList.localPositionOf(liveField, Offset(0f, maxOf(sRect.bottom, eRect.bottom))).y
                    } else null
                }
                computeBottom()?.let { bottomInViewport ->
                    tracker.recordCaret(bottomInViewport, liveProvider = computeBottom)
                }
            }
        }
    }
    val takeCaret = remember(editor, isTouch, softwareKeyboardController) {
        { caret: Int ->
            paneSelection?.clear()
            editor.startAt(caret)
            pointAtShown(editor.value.selection.start)?.let { paneSelection?.recordCaret(it) }
            reportLocalCursor(editor.value.selection)
            isEditing = true
            runCatching { focusRequester.requestFocus() }
            if (isTouch) softwareKeyboardController?.show()
            Unit
        }
    }

    // Backspace at this text's start, asked by Delete at the end of the text above it
    val joinAbove = remember(editor) {
        { editor.editing.onKey?.invoke(NoteeShownKey.BackspaceAtStart, editor.expectedBlock, 0, editor.value.text, editor::onKeyWrote) == true }
    }

    if (controller != null) {
        val latestText by rememberUpdatedState(text)
        val latestEditing by rememberUpdatedState(editing)
        val latestPlaceholder by rememberUpdatedState(placeholder)
        SideEffect {
            controller.startEditingAtWindowOffset = { windowPos ->
                val rest = editor.restText(latestText, latestEditing)
                val showsPlaceholder = rest.isBlank() && latestPlaceholder != null
                val targetAt = if (showsPlaceholder) {
                    rest.length
                } else if (windowPos != null) {
                    val placed = linkMenu.coordinates?.takeIf { it.isAttached }
                    val laidOut = linkMenu.layout?.takeIf { it.layoutInput.text.text == rest.text }
                    if (placed != null && laidOut != null) {
                        laidOut.getOffsetForPosition(placed.windowToLocal(windowPos)).coerceIn(0, rest.length)
                    } else {
                        rest.length
                    }
                } else {
                    rest.length
                }
                editor.startAt(targetAt)
                pointAtShown(editor.value.selection.start)?.let { paneSelection?.recordCaret(it) }
                reportLocalCursor(editor.value.selection)
                recordTouchCaret(editor.value.selection.min, editor.value.selection.max)
                isEditing = true
                carets?.tapped(editor)
                if (isTouch) softwareKeyboardController?.show()
            }
            controller.hasLinkAtWindowOffset = { windowPos -> linkMenu.hasInteractiveAt(windowPos) }
        }
        DisposableEffect(controller) {
            onDispose {
                controller.startEditingAtWindowOffset = null
                controller.hasLinkAtWindowOffset = null
            }
        }
    }

    if (!isEditing) {
        val rest = editor.restText(text, editing)
        if (rest.isEmpty() && showsNothingWhenEmpty) return
        // A title of spaces shows its placeholder too, as it did before it could be typed in
        val showsPlaceholder = rest.isBlank() && placeholder != null
        linkMenu.text = rest
        NoteeInlineText(
            modifier = modifier.onGloballyPositioned { linkMenu.coordinates = it; carets?.place(editor, it, takeCaret, caretKey, joinAbove); laysOutRows?.placed(it) },
            text = if (showsPlaceholder) placeholder!! else rest,
            style = style,
            onTapAt = if (!activateOnSingleTap) null else { at ->
                val targetAt = if (showsPlaceholder) rest.length else at
                editor.startAt(targetAt)
                pointAtShown(editor.value.selection.start)?.let { paneSelection?.recordCaret(it) }
                reportLocalCursor(editor.value.selection)
                recordTouchCaret(editor.value.selection.min, editor.value.selection.max)
                isEditing = true
                carets?.tapped(editor)
                if (isTouch) softwareKeyboardController?.show()
            },
            onTouchLongPress = if (!isTouch || paneSelection == null || showsPlaceholder || rest.isEmpty()) null else { pointerId, localPos, at ->
                val range = wordRangeAt(rest.text, at)
                val tb = editor.editing.toolbar
                val block = editor.expectedBlock
                val startSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, range.start) else null
                val endSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, range.end) else null
                if (startSrc != null && endSrc != null) {
                    val resolvedKey = tb?.textKey?.ifEmpty { null }
                    val startPt = PaneSelectionPoint(startSrc, resolvedKey, range.start)
                    val endPt = PaneSelectionPoint(endSrc, resolvedKey, range.end)
                    val listCoords = around.blocks?.listCoordinates?.takeIf { it.isAttached }
                    val selfCoords = linkMenu.coordinates?.takeIf { it.isAttached }
                    val listPos = if (listCoords != null && selfCoords != null) listCoords.localPositionOf(selfCoords, localPos) else null
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    paneSelection.beginTouchWordSelection(pointerId, startPt, endPt, listPos)
                } else false
            },
            onMouseSelectionPress = if (paneSelection == null) null else { pointerId, localPos, downAt, isShift ->
                val targetAt = if (showsPlaceholder) rest.length else downAt.coerceIn(0, rest.length)
                val tb = editor.editing.toolbar
                val block = editor.expectedBlock
                val source = if (tb != null && block != null) tb.sourceOffsetOf(block, targetAt) else null
                val winPos = linkMenu.coordinates?.takeIf { it.isAttached }?.localToWindow(localPos) ?: localPos
                if (source != null) {
                    val pt = PaneSelectionPoint(source, tb?.textKey?.ifEmpty { null }, targetAt)
                    paneSelection.beginMousePress(pointerId, winPos, pt, isShift)
                    true
                } else false
            },
            selectionRange = if (paneSelection == null) null else {
                { paneSelection.shownRangeFor(textKey, rest.length, editor.expectedBlock, editor.editing.toolbar) }
            },
            onTextLayout = {
                linkMenu.layout = it
                laysOutRows?.laidOut(it)
                if (paneSelection?.hasAnySelection == true) paneSelection.touchLayoutTick++
            },
            remoteCursors = if (paneRemoteCursors == null) null else resolveRemoteCursors,
        )
        return
    }

    // The colour a Text gives it, so that the field draws it the same
    val fieldStyle = style.copy(color = style.color.takeOrElse { LocalContentColor.current })
    // The words of its menu, read once it is typed in, in the app's language
    around.blocks?.let { PaneTextLabelsReader(it) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val caretPadPx = with(density) { 60.dp.toPx() }
    val maxPadTargetHeightPx = with(density) { 120.dp.toPx() }
    val dotsColor = Notee.colors.textFaded
    val latestCloseItemMenu by rememberUpdatedState(closeMenu)
    // Whether the last Tab pressed was taken, so that its other events are taken too
    val tabTaken = remember { BooleanArray(1) }

    // Annuler and Rétablir go to the note's history, never to the field's own. Backspace at the very
    // start and Tab follow the rules of the kind of text, when it has some
    val keys: (KeyEvent) -> Boolean = keys@{ event ->
        val current = editor.editing
        val onKey = current.onKey
        val isTab = event.key == Key.Tab || event.utf16CodePoint == 9
        val format = formatOf(event.toShortcut())
        // The menu of a right click leaves the keys here: Esc closes it, and any other key closes it
        // before it does what it does
        if (isMenuOpen && event.type == KeyEventType.KeyDown) latestCloseItemMenu()
        if (isMenuOpen && event.key == Key.Escape) return@keys true
        when {
            // Cmd+A / Ctrl+A selects the entire note in the rendered pane
            event.isSelectAllShortcut() && paneSelection != null && editor.linkField == null && editor.formulaField == null -> {
                paneSelection.selectAll()
            }
            // Prime copy/cut payload synchronously BEFORE Compose collapses/clears the selection.
            (event.isPaneSelectionKey(Key.C) || event.isPaneSelectionKey(Key.X)) && event.type == KeyEventType.KeyDown &&
                editor.linkField == null && editor.formulaField == null && run {
                    clipboardController.primeCopy()
                    false
                } -> false
            // Cmd+V / Ctrl+V preserves lossless Notee source and converts external HTML when pasting.
            event.isPaneSelectionKey(Key.V) && editor.linkField == null && editor.formulaField == null && clipboardController.pasteSync() -> true
            // Cmd+B, Cmd+I and Cmd+U do what the toolbar's buttons do, and type nothing
            format != null -> {
                if (event.type == KeyEventType.KeyDown) editor.formatSelection(format)
                true
            }
            // Cmd+K opens the link field, as the toolbar's button does
            event.toShortcut() == KeyShortcut.LINK -> {
                if (event.type == KeyEventType.KeyDown) editor.openLinkField()
                true
            }
            event.toShortcut() == KeyShortcut.UNDO -> {
                if (event.type == KeyEventType.KeyDown) { current.onUndo(); editor.onUndoOrRedo() }
                true
            }
            event.toShortcut() == KeyShortcut.REDO -> {
                if (event.type == KeyEventType.KeyDown) { current.onRedo(); editor.onUndoOrRedo() }
                true
            }
            isTab && event.type == KeyEventType.KeyDown && event.key == Key.Tab -> {
                val tabText = current.tabText
                tabTaken[0] = when {
                    // Shift+Tab types nothing, and the focus stays
                    tabText != null -> { if (!event.isShiftPressed) editor.typeAtSelection(tabText); true }
                    onKey != null -> onKey(
                        if (event.isShiftPressed) NoteeShownKey.ShiftTab else NoteeShownKey.Tab,
                        editor.expectedBlock, editor.value.selection.min, editor.value.text, editor::onKeyWrote,
                    )
                    else -> false
                }
                tabTaken[0]
            }
            isTab -> tabTaken[0]
            // ↑ on the first line or ↓ on the last of a text next to a picture with no empty line past
            // it: a line of its own opened past the picture. Else ↑ at the start and ↓ at the end take
            // the caret to the text above or under, an empty line of the note included (4.2): the
            // lines around a picture are where the caret goes, and only where there is none is one opened
            (event.key == Key.DirectionUp || event.key == Key.DirectionDown) && (carets != null || current.onArrowOut != null) &&
                !event.isShiftPressed && editor.value.selection.collapsed && editor.value.composition == null -> {
                val isDown = event.key == Key.DirectionDown
                val caret = editor.value.selection.start
                val arrowOut = current.onArrowOut?.takeIf { isOnTheEdgeLine(layout, caret, down = isDown) }
                if (arrowOut != null && (event.type != KeyEventType.KeyDown || arrowOut(isDown))) true else {
                    val isAtTheEdge = caret == if (isDown) editor.value.text.length else 0
                    val isOnEdge = isOnTheEdgeLine(layout, caret, down = isDown)
                    val target = when {
                        isAtTheEdge -> carets?.nextText(editor, isDown, includeArrowsOnly = true, blocks = around.blocks)
                        isOnEdge -> carets?.nextText(editor, isDown, includeArrowsOnly = true, blocks = around.blocks)?.takeIf { it.arrowsOnly }
                        else -> null
                    }
                    if (target != null && event.type == KeyEventType.KeyDown) {
                        val takeFrom = target.takeFrom
                        if (takeFrom != null) {
                            takeFrom(isDown, caretXOf(layout, linkMenu.coordinates, editor.value.text.length, caret))
                        } else {
                            target.take(if (isDown) 0 else Int.MAX_VALUE)
                        }
                    }
                    target != null
                }
            }
            // ← at the start and → at the end go on in the text above or under, as in one text
            (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) && carets != null &&
                !event.isShiftPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed &&
                editor.value.selection.collapsed && editor.value.composition == null &&
                editor.value.selection.start == (if (event.key == Key.DirectionRight) editor.value.text.length else 0) -> {
                val isDown = event.key == Key.DirectionRight
                val take = carets.next(editor, isDown)
                if (take != null && event.type == KeyEventType.KeyDown) take(if (isDown) 0 else Int.MAX_VALUE)
                take != null
            }
            // Backspace at the start: the rule of the text's kind (an empty item leaves its list, an
            // item or a paragraph joins the one above); where there is none, the caret goes to the end
            // of the text above, so that the key is never lost
            event.key == Key.Backspace && (onKey != null || carets != null) && editor.value.selection == TextRange.Zero &&
                (editor.value.composition == null || editor.value.composition?.start == 0) -> {
                val isDown = event.type == KeyEventType.KeyDown
                if (isDown && editor.value.composition != null) {
                    editor.onValueChange(editor.value.copy(composition = null), baseText = editor.value.text)
                }
                val wrote = isDown && onKey != null && onKey(NoteeShownKey.BackspaceAtStart, editor.expectedBlock, 0, editor.value.text, editor::onKeyWrote)
                val above = if (wrote) null else carets?.next(editor, false)
                if (isDown && above != null) above(Int.MAX_VALUE)
                wrote || above != null
            }
            // Delete at the end is Backspace at the start of the text under it: that text joins this
            // one where its kind has the rule, else the caret goes to its start
            event.key == Key.Delete && carets != null && editor.value.selection.collapsed && editor.value.composition == null &&
                editor.value.selection.start == editor.value.text.length -> {
                val under = carets.nextText(editor, true)
                if (under != null && event.type == KeyEventType.KeyDown && under.joinAbove?.invoke() != true) under.take(0)
                under != null
            }
            // Enter with a rule of its kind, or before the text the focus was sent to has it, is a
            // key here, and the field types no line end; else it is a line end typed in the text.
            // Flush active IME composition on KeyDown before running enterKey so Gboard Enter commits
            // and triggers the block's Enter rule on the first tap.
            (event.key == Key.Enter || event.key == Key.NumPadEnter) && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed -> {
                if (event.type == KeyEventType.KeyDown) {
                    if (editor.value.composition != null) {
                        editor.onValueChange(editor.value.copy(composition = null))
                    }
                    editor.enterKey()
                } else {
                    false
                }
            }
            else -> false
        }
    }

    val activeSel = editor.value.selection
    val drawerSwipeSuppression = LocalSuppressDrawerSwipe.current
    val suppressDrawerSwipe = isTouch && hadFocus && !activeSel.collapsed
    DisposableEffect(drawerSwipeSuppression, suppressDrawerSwipe) {
        if (!suppressDrawerSwipe || drawerSwipeSuppression == null) {
            onDispose {}
        } else {
            drawerSwipeSuppression.acquire()
            onDispose { drawerSwipeSuppression.release() }
        }
    }
    val renderedValue = editor.value
    val handleOutsetX = with(density) { 44.dp.toPx() }
    val handleOutsetTop = with(density) { 12.dp.toPx() }
    val handleOutsetBottom = with(density) { 56.dp.toPx() }
    val excludeStartHandle = isTouch && hadFocus && layout != null && (!activeSel.collapsed || activeSel.start == 0)
    val excludeEndHandle = isTouch && hadFocus && layout != null && !activeSel.collapsed
    val isDesktopPlatform = platformIsDesktop()
    val extendSelectionLabel = stringResource(Res.string.menu_text_extend_selection)
    val selectAllNoteLabel = stringResource(Res.string.menu_text_select_all_note)
    ProvideNoteeRichTextClipboard(
        controller = clipboardController,
        systemClipboard = systemClipboard,
    ) {
        BasicTextField(
        value = renderedValue,
        onValueChange = { changed ->
            // Prime copy/cut payload synchronously before native Android Copy/Cut collapses or deletes selection.
            if (!renderedValue.selection.collapsed && (changed.selection.collapsed || changed.text != renderedValue.text)) {
                clipboardController.primeCopy()
            }
            // Fallback for Gboard clipboard suggestion chips that bypass PasteKey and arrive via IME.
            val chipPaste = if (!isDesktopPlatform && changed.composition == null && changed.text != renderedValue.text) {
                val currentClipPlain = runCatching { systemClipboard?.text() }.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: runCatching { clipboardManager.getText()?.text }.getOrNull()?.takeIf { it.isNotEmpty() }
                detectGboardChipPaste(editor.committedText, renderedValue.text, changed, isDesktopPlatform, currentClipPlain)
            } else null
            chipPaste?.let { (from, to, payload) ->
                if (renderedValue.composition != null) {
                    editor.onValueChange(renderedValue.copy(composition = null), baseText = renderedValue.text)
                }
                if (pastePayloadAt(payload, TextRange(from, to))) {
                    return@BasicTextField
                }
            }
            editor.onValueChange(changed, baseText = renderedValue.text)
            if (hadFocus) {
                pointAtShown(editor.value.selection.start)?.let { paneSelection?.recordCaret(it) }
                reportLocalCursor(editor.value.selection)
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .then(
                if (!isTouch || paneSelection == null) Modifier else Modifier.appendTextContextMenuComponents {
                    if (topItemKey != null) {
                        addNoteeTextContextMenuItem(PaneExtendSelectionMenuKey, extendSelectionLabel) {
                            paneSelection.selectBlock(topItemKey)
                            close()
                        }
                    }
                    addNoteeTextContextMenuItem(PaneSelectAllNoteMenuKey, selectAllNoteLabel) {
                        paneSelection.selectAll()
                        close()
                    }
                }
            )
            .notSystemGesturesRect(enabled = excludeStartHandle) {
                val laidOut = layout ?: return@notSystemGesturesRect Rect.Zero
                val r = laidOut.getCursorRect(activeSel.min.coerceIn(0, laidOut.layoutInput.text.length))
                Rect(r.left - handleOutsetX, r.top - handleOutsetTop, r.left + handleOutsetX, r.bottom + handleOutsetBottom)
            }
            .notSystemGesturesRect(enabled = excludeEndHandle) {
                val laidOut = layout ?: return@notSystemGesturesRect Rect.Zero
                val r = laidOut.getCursorRect(activeSel.max.coerceIn(0, laidOut.layoutInput.text.length))
                Rect(r.right - handleOutsetX, r.top - handleOutsetTop, r.right + handleOutsetX, r.bottom + handleOutsetBottom)
            }
            .then(
                // While editing on touch, suppress Noteelus's block menu/row drag on press. For
                // non-empty fields, fire free cross-block word selection slightly before Compose's
                // native long-press handles so dragging can leave the block immediately; empty lines
                // keep Android's native Paste popup untouched.
                if (!isTouch) Modifier else Modifier.pointerInput(menuScope, around.blocks, paneSelection) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Press) continue
                            if (event.changes.count { it.pressed } != 1) continue
                            val down = event.changes.firstOrNull { it.pressed } ?: continue
                            if (down.type != PointerType.Touch) continue
                            menuScope?.menus?.suppressedDown = down.uptimeMillis
                            around.blocks?.menus?.suppressedDown = down.uptimeMillis
                            val textNow = editor.value.text
                            if (paneSelection != null && textNow.isNotEmpty() && editor.linkField == null && editor.formulaField == null) {
                                val earlyTimeout = (viewConfiguration.longPressTimeoutMillis - 50L).coerceAtLeast(250L)
                                if (staysDownAndStill(down, timeoutMillis = earlyTimeout)) {
                                    if (editor.value.composition != null) {
                                        editor.onValueChange(editor.value.copy(composition = null), baseText = editor.value.text)
                                    }
                                    val committedNow = editor.value.text
                                    if (committedNow.isEmpty()) continue
                                    val laidOut = layout ?: continue
                                    val at = laidOut.getOffsetForPosition(down.position).coerceIn(0, committedNow.length)
                                    val range = wordRangeAt(committedNow, at)
                                    val tb = editor.editing.toolbar
                                    val block = editor.expectedBlock
                                    val startSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, range.start) else null
                                    val endSrc = if (tb != null && block != null) tb.sourceOffsetOf(block, range.end) else null
                                    if (startSrc != null && endSrc != null) {
                                        val resolvedKey = tb?.textKey?.ifEmpty { null }
                                        val startPt = PaneSelectionPoint(startSrc, resolvedKey, range.start)
                                        val endPt = PaneSelectionPoint(endSrc, resolvedKey, range.end)
                                        val listCoords = around.blocks?.listCoordinates?.takeIf { it.isAttached }
                                        val selfCoords = linkMenu.coordinates?.takeIf { it.isAttached }
                                        val listPos = if (listCoords != null && selfCoords != null) listCoords.localPositionOf(selfCoords, down.position) else null
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (paneSelection.beginTouchWordSelection(down.id, startPt, endPt, listPos)) {
                                            isEditing = false
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            )
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                    if (paneSelection != null && textKey.isNotEmpty()) {
                        paneSelection.setFocusedAnchorProvider(textKey) { pointAtShown(editor.value.selection.start) }
                    }
                    reportLocalCursor(editor.value.selection)
                    editor.editing.onFocusChange(true, editor.expectedBlock)
                    editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, true)
                    // What was typed before the focus came here, as just after Enter or a tap
                    editor.editing.focus?.let(editor::typeHeld)
                    carets?.focused(editor)?.let(editor::typeHeld)
                } else if (hadFocus) {
                    hadFocus = false
                    if (paneSelection != null && textKey.isNotEmpty()) {
                        paneSelection.setFocusedAnchorProvider(textKey, null)
                    }
                    editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, false)
                    editor.onFocusLost()
                    editor.editing.onFocusChange(false, null)
                    // The link field or the formula's card took the focus: the text stays as it is,
                    // and takes it back
                    if (editor.linkField == null && editor.formulaField == null) isEditing = false
                }
            }
            .then(
                if (paneSelection == null) Modifier else Modifier.pointerInput(paneSelection, editor) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Press || event.buttons.isSecondaryPressed) continue
                            val down = event.changes.firstOrNull { it.pressed } ?: continue
                            if (down.type != PointerType.Mouse) continue
                            val isShift = event.keyboardModifiers.isPointerShiftPressed
                            val winPos = linkMenu.coordinates?.takeIf { it.isAttached }?.localToWindow(down.position) ?: down.position
                            if (isShift && !hadFocus) {
                                val downAt = layout?.getOffsetForPosition(down.position) ?: 0
                                pointAtShown(downAt)?.let { paneSelection.beginMousePress(down.id, winPos, it, isShift = true) }
                            } else if (isShift && hadFocus) {
                                pointAtShown(editor.value.selection.start)?.let { anchorPt ->
                                    paneSelection.beginMousePress(down.id, winPos, anchorPt, isShift = false)
                                }
                            } else {
                                paneSelection.clear()
                                val downAt = layout?.getOffsetForPosition(down.position) ?: 0
                                pointAtShown(downAt)?.let { paneSelection.beginMousePress(down.id, winPos, it, isShift = false) }
                            }
                        }
                    }
                }
            )
            .onPreviewKeyEvent(keys)
            .onGloballyPositioned { linkMenu.coordinates = it; carets?.place(editor, it, takeCaret, caretKey, joinAbove); laysOutRows?.placed(it) }
            .drawBehind {
                val shown = editor.value.annotatedString
                val unknown = shown.getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, shown.length)
                if (unknown.isNotEmpty()) layout?.let { drawDotsUnder(it, unknown, dotsColor) }
                layout?.let { drawRemoteCursorSelections(it, resolveRemoteCursors()) }
            }
            .then(
                if (paneRemoteCursors == null) Modifier
                else Modifier.drawWithContent {
                    drawContent()
                    val cursors = resolveRemoteCursors()
                    if (cursors.isNotEmpty()) {
                        drawRemoteCursorCarets(layout, cursors)
                    }
                }
            )
            .then(
                if (!isTouch) Modifier
                else Modifier
                    .paneTouchBringIntoViewMargin(caretPadPx, caretPadPx, maxPadTargetHeightPx)
                    .bringIntoViewRequester(bringIntoViewRequester)
            ),
        textStyle = fieldStyle,
        cursorBrush = SolidColor(Notee.colors.text),
        visualTransformation = NoteeShownTransformation,
        onTextLayout = {
            layout = it
            linkMenu.layout = it
            laysOutRows?.laidOut(it)
            if (paneSelection?.hasAnySelection == true) paneSelection.touchLayoutTick++
        },
        decorationBox = { field ->
            // The placeholder where it was at rest, under the caret
            Box {
                if (placeholder != null && editor.value.text.isEmpty()) Text(text = placeholder, style = fieldStyle)
                field()
                editor.linkField?.let { linkField -> LinkFieldAtTheSelection(linkField, layout, editor, focusRequester) }
                editor.formulaField?.let { at -> FormulaFieldAtTheCaret(at, layout, editor, focusRequester) }
            }
        },
    )
    }
    linkMenu.text = editor.value.annotatedString

    if (isTouch) {
        val activeSelection = editor.value.selection
        val activeIslandMode = floatingBarState?.islandMode
        val bringIntoViewCaret = if (activeSelection.collapsed) activeSelection.start else -1
        LaunchedEffect(hadFocus, isSoftKeyboardOpen, activeIslandMode, bringIntoViewCaret, layout) {
            if (!hadFocus) return@LaunchedEffect
            withFrameNanos { }
            val laidOut = layout ?: return@LaunchedEffect
            val textLen = laidOut.layoutInput.text.length
            val startRect = laidOut.getCursorRect(activeSelection.min.coerceIn(0, textLen))
            val endRect = laidOut.getCursorRect(activeSelection.max.coerceIn(0, textLen))
            recordTouchCaret(activeSelection.min, activeSelection.max)
            if (!activeSelection.collapsed) return@LaunchedEffect
            val target = Rect(
                left = minOf(startRect.left, endRect.left),
                top = minOf(startRect.top, endRect.top),
                right = maxOf(startRect.right, endRect.right),
                bottom = maxOf(startRect.bottom, endRect.bottom),
            )
            runCatching { bringIntoViewRequester.bringIntoView(target) }
        }
    }

    LaunchedEffect(Unit) {
        if (paneSelection?.hasAnySelection == true) {
            isEditing = false
        } else if (editor.linkField == null && editor.formulaField == null) {
            focusRequester.requestFocus()
        }
    }
    if (paneSelection != null) {
        LaunchedEffect(paneSelection.hasAnySelection) {
            if (paneSelection.hasAnySelection && editor.linkField == null && editor.formulaField == null) {
                editor.onFocusLost()
                isEditing = false
            }
        }
    }
    // A text that goes from the screen with the focus tells no focus change: the toolbar goes back
    // to the editor
    DisposableEffect(Unit) {
        onDispose {
            if (paneSelection != null && textKey.isNotEmpty()) paneSelection.setFocusedAnchorProvider(textKey, null)
            editor.onFocusLost()
            editor.editing.toolbar?.onFocus?.invoke(editor.toolbarFocus, false)
        }
    }
    // The text the focus was sent to never took it: what was held for it is typed here after all
    val holdsFor = editor.holdsFor
    LaunchedEffect(holdsFor) {
        if (holdsFor != null) {
            delay(HELD_TEXT_MILLIS)
            editor.typeHeld(holdsFor)
        }
    }
    // A long press opens the item's menu once it has lasted: the field's selection wins. A right
    // click opens it with what the text offers first; explicit menu requests (e.g. from the bar) stay open
    LaunchedEffect(isMenuOpen) {
        val open = menuScope?.menus?.openMenu
        if (isMenuOpen && open?.isRightClick != true && open?.isExplicit != true) closeMenu()
    }
}

// The pane's blocks and the item's « Insérer » around a text, as last composed, for its menu to read
// when it opens
private object PaneExtendSelectionMenuKey
private object PaneSelectAllNoteMenuKey

private class TextMenuAround {
    var blocks: PaneBlocks? = null
    var insert: PaneItemInsert? = null
}

// Whether the caret at offset is on the text's last line, going down, or on its first, going up
private fun isOnTheEdgeLine(layout: TextLayoutResult?, offset: Int, down: Boolean): Boolean {
    if (layout == null) return false
    val line = layout.getLineForOffset(offset.coerceIn(0, layout.layoutInput.text.length))
    return if (down) line == layout.lineCount - 1 else line == 0
}

private fun caretXOf(layout: TextLayoutResult?, coordinates: LayoutCoordinates?, textLength: Int, caret: Int): Float? {
    val result = layout?.takeIf { it.layoutInput.text.length == textLength } ?: return null
    val box = coordinates?.takeIf { it.isAttached } ?: return null
    val localX = if (textLength == 0) 0f else result.getCursorRect(caret.coerceIn(0, textLength)).left
    return box.localToRoot(Offset(localX, 0f)).x
}

// The link field open on a text of the pane, under the start of the selection it was opened on.
// Once it closes, the text takes the focus back: the caret after the link it wrote, or the
// selection as it was
@Composable
private fun LinkFieldAtTheSelection(linkField: NoteeShownLinkField, layout: TextLayoutResult?, editor: NoteeShownTextEditor, focusRequester: FocusRequester) {
    val at = layout?.takeIf { it.layoutInput.text.length == editor.value.text.length }
        ?.getCursorRect(linkField.selection.min.coerceIn(0, editor.value.text.length))
    Box(
        Modifier
            .offset { IntOffset((at?.left ?: 0f).roundToInt(), (at?.top ?: 0f).roundToInt()) }
            .size(width = 0.dp, height = with(LocalDensity.current) { (at?.height ?: 0f).toDp() })
    ) {
        key(linkField) {
            NoteeLinkField(
                label = linkField.edit.label,
                address = linkField.edit.address,
                asksText = linkField.edit.asksText,
                onConfirm = { label, address -> editor.writeLink(label, address) },
                onDismiss = editor::closeLinkField,
            )
        }
    }
    DisposableEffect(linkField) { onDispose { runCatching { focusRequester.requestFocus() } } }
}

// The card that asks for a formula, under the caret it writes at. Once it closes, the text takes the
// focus back, the caret after the formula it wrote or where it was
@Composable
private fun FormulaFieldAtTheCaret(at: TextRange, layout: TextLayoutResult?, editor: NoteeShownTextEditor, focusRequester: FocusRequester) {
    val caret = layout?.takeIf { it.layoutInput.text.length == editor.value.text.length }
        ?.getCursorRect(at.min.coerceIn(0, editor.value.text.length))
    Box(
        Modifier
            .offset { IntOffset((caret?.left ?: 0f).roundToInt(), (caret?.top ?: 0f).roundToInt()) }
            .size(width = 0.dp, height = with(LocalDensity.current) { (caret?.height ?: 0f).toDp() })
    ) {
        key(at) {
            NoteeFormulaField(
                onConfirm = { formula -> editor.writeFormula(formula) },
                onDismiss = editor::closeFormulaField,
            )
        }
    }
    DisposableEffect(at) { onDispose { runCatching { focusRequester.requestFocus() } } }
}

// Where a text of the pane is and what it shows, as last laid out, for its menu to find the link
// under the pointer
private class LinkMenuTarget {
    var coordinates: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null
    var text: AnnotatedString = AnnotatedString("")

    // The range of the shown text of the link at this point of the window, or null
    fun linkAt(at: Offset): TextRange? {
        val placed = coordinates?.takeIf { it.isAttached } ?: return null
        val laidOut = layout?.takeIf { it.layoutInput.text.text == text.text } ?: return null
        val local = placed.windowToLocal(at)
        if (local.x < 0 || local.y < 0 || local.x > placed.size.width || local.y > placed.size.height) return null
        // The nearest boundary, which is after the letter under a pointer on its second half: the
        // letters on both sides of it are looked at
        val offset = laidOut.getOffsetForPosition(local)
        val link = text.getLinkAnnotations(maxOf(0, offset - 1), offset + 1)
            .firstOrNull { it.item is LinkAnnotation.Url && laidOut.getPathForRange(it.start, it.end).getBounds().contains(local) }
            ?: return null
        return TextRange(link.start, link.end)
    }

    fun hasInteractiveAt(at: Offset): Boolean {
        if (text.isEmpty()) return false
        val placed = coordinates?.takeIf { it.isAttached } ?: return false
        val laidOut = layout?.takeIf { it.layoutInput.text.text == text.text } ?: return false
        val local = placed.windowToLocal(at)
        if (local.x < 0 || local.y < 0 || local.x > placed.size.width || local.y > placed.size.height) return false
        val offset = laidOut.getOffsetForPosition(local)
        val from = maxOf(0, offset - 1)
        val to = offset + 1
        return text.getLinkAnnotations(from, to).any {
            laidOut.getPathForRange(it.start, it.end).getBounds().contains(local)
        } || text.getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, from, to).any {
            laidOut.getPathForRange(it.start, it.end).getBounds().contains(local)
        }
    }
}

// The toolbar function the keys of a button stand for: Cmd+B, Cmd+I, Cmd+U, Ctrl elsewhere
internal fun formatOf(shortcut: KeyShortcut?): ((TextAndSelection) -> TextAndSelection)? = when (shortcut) {
    KeyShortcut.BOLD -> TextAndSelection::toggleBold
    KeyShortcut.ITALIC -> TextAndSelection::toggleItalic
    KeyShortcut.UNDERLINE -> TextAndSelection::toggleUnderline
    else -> null
}

// How long a text holds what is typed for the text a key sent the focus to, which takes it once the
// pane has read the note again: far longer than a parse, even on a phone
private const val HELD_TEXT_MILLIS = 1_000L

private val NO_TAP: () -> NoteeFocusRequest? = { null }

// What the field draws of its text: the styles of its links too, which a field does not draw from
// their annotations
private object NoteeShownTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val links = text.getLinkAnnotations(0, text.length)
        if (links.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val linkStyles = links.mapNotNull { link ->
            (link.item as? LinkAnnotation.Url)?.styles?.style?.let { AnnotatedString.Range(it, link.start, link.end) }
        }
        // Rebuilt without the link annotations, which a field does not take
        val drawn = AnnotatedString(text = text.text, spanStyles = text.spanStyles + linkStyles, paragraphStyles = text.paragraphStyles)
        return TransformedText(drawn, OffsetMapping.Identity)
    }
}

// The texts of the pane the caret goes across with ↑ and ↓ (4.2), the empty lines of the note
// among them, each where it was last placed, and how it takes the caret. A text that left the
// pane is no longer placed, and is forgotten
internal class PaneCarets {
    // joinAbove: the text joins the one above it, as Backspace at its start does; false when its kind has no such rule
    // arrowsOnly: reached by ↑ and ↓ only (such as a table), skipped by ←, →, Backspace and Delete
    class Text(
        val coordinates: LayoutCoordinates,
        val take: (caret: Int) -> Unit,
        val key: String?,
        val joinAbove: (() -> Boolean)?,
        val takeFrom: ((fromTop: Boolean, x: Float?) -> Unit)? = null,
        val arrowsOnly: Boolean = false,
    )

    private val texts = HashMap<Any, Text>()

    fun place(
        id: Any,
        coordinates: LayoutCoordinates,
        take: (caret: Int) -> Unit,
        key: String? = null,
        joinAbove: (() -> Boolean)? = null,
        takeFrom: ((fromTop: Boolean, x: Float?) -> Unit)? = null,
        arrowsOnly: Boolean = false,
    ) {
        texts[id] = Text(coordinates, take, key, joinAbove, takeFrom, arrowsOnly)
    }

    // The text a tap gave the caret to, until a text takes the focus: it draws its field at the next
    // frame, and the keys typed before that in the text that still has the focus are held for it
    private var tap: Pair<Any, NoteeFocusRequest>? = null

    fun tapped(id: Any) {
        tap = id to NoteeFocusRequest(0)
    }

    // What a text other than id holds what is typed in it for, or null
    fun tappedOtherThan(id: Any): NoteeFocusRequest? = tap?.takeIf { it.first !== id && !it.second.isTaken }?.second

    // The text of id has the focus: the tap is over, and what was held for it if it was the one tapped
    fun focused(id: Any): NoteeFocusRequest? {
        val held = tap?.takeIf { it.first === id }?.second
        tap = null
        return held
    }

    // The text placed with this key takes the caret: false when none is placed in the pane now
    fun take(key: String, caret: Int): Boolean {
        val text = texts.values.firstOrNull { !it.arrowsOnly && it.key == key && it.coordinates.isAttached } ?: return false
        text.take(caret)
        return true
    }

    // How the text nearest under the one of id, or over it, takes the caret: null when none is placed
    fun next(id: Any, isDown: Boolean): ((Int) -> Unit)? = nextText(id, isDown)?.take

    // How the text nearest under what is placed there, a table, or over it, takes the caret
    fun nextFrom(place: LayoutCoordinates, isDown: Boolean): ((Int) -> Unit)? {
        texts.values.removeAll { !it.coordinates.isAttached }
        val top = place.positionInRoot().y
        val from = if (isDown) top + place.size.height - 1 else top
        return texts.values.asSequence()
            .filter { !it.arrowsOnly }
            .map { text -> text.coordinates.positionInRoot().y to text.take }
            .filter { (y, _) -> if (isDown) y > from else y < from }
            .minByOrNull { (y, _) -> abs(y - from) }?.second
    }

    fun nextText(
        id: Any,
        isDown: Boolean,
        includeArrowsOnly: Boolean = false,
        blocks: PaneBlocks? = null,
    ): Text? {
        texts.values.removeAll { !it.coordinates.isAttached }
        val origin = texts[id]?.coordinates ?: return null
        val from = origin.positionInRoot().y
        val candidates = texts.entries.asSequence()
            .filter { it.key != id }
            .map { (_, text) -> text.coordinates.positionInRoot().y to text }
            .filter { (top, text) -> (includeArrowsOnly || !text.arrowsOnly) && if (isDown) top > from else top < from }
        val nearest = candidates.minByOrNull { (top, _) -> abs(top - from) }?.second ?: return null
        if (!nearest.arrowsOnly || !hasBlockBetween(origin, nearest.coordinates, isDown, blocks)) return nearest
        return candidates.filter { (_, text) -> !text.arrowsOnly }.minByOrNull { (top, _) -> abs(top - from) }?.second
    }

    private fun hasBlockBetween(
        from: LayoutCoordinates,
        to: LayoutCoordinates,
        isDown: Boolean,
        blocks: PaneBlocks?,
    ): Boolean {
        val list = blocks?.listCoordinates?.takeIf { it.isAttached && from.isAttached && to.isAttached } ?: return false
        val fromBox = list.localBoundingBoxOf(from, clipBounds = false)
        val toBox = list.localBoundingBoxOf(to, clipBounds = false)
        val gapTop = if (isDown) fromBox.bottom else toBox.bottom
        val gapBottom = if (isDown) toBox.top else fromBox.top
        if (gapBottom <= gapTop) return false
        return blocks.bounds.values.any { rect ->
            rect.top >= gapTop - 1f && rect.bottom <= gapBottom + 1f
        }
    }
}

internal val LocalPaneCarets = staticCompositionLocalOf<PaneCarets?> { null }
