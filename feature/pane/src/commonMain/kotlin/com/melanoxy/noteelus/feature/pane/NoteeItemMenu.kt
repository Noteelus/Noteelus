package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.core.designsystem.utils.staysDownAndStill
import com.melanoxy.noteelus.core.designsystem.utils.takeTheLift
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.melanoxy.noteelus.feature.shell.drive.attachmentShareMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.MagicEraserIcon
import com.melanoxy.noteelus.core.resources.local_ai_edit_image
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.TextScan
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.feature.pane.items.noteeCallout.nameResource
import com.melanoxy.noteelus.core.resources.composition_menu_callout_type
import com.melanoxy.noteelus.core.resources.composition_menu_delete
import com.melanoxy.noteelus.core.resources.composition_menu_download
import com.melanoxy.noteelus.core.resources.composition_menu_edit_caption
import com.melanoxy.noteelus.core.resources.image_text_action
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.hasOnlineVideo
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.isVideoCard
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.core.resources.composition_menu_title_level
import com.melanoxy.noteelus.core.resources.toolbar_heading_1
import com.melanoxy.noteelus.core.resources.toolbar_heading_2
import com.melanoxy.noteelus.core.resources.toolbar_heading_3
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import com.melanoxy.noteelus.core.resources.composition_menu_move_down
import com.melanoxy.noteelus.core.resources.composition_menu_move_up
import org.jetbrains.compose.resources.stringResource

// The area of the rendered pane whose menu is open, where the pointer was, and the entries the text
// under the pointer gave at that moment: a press can clear a selection before the menu is drawn.
// keepsTheFocus for a menu opened over a text being typed in, which keeps its caret, its selection
// and the keys, as the toolbar's buttons leave them; isRightClick for one a right click opened
data class OpenItemMenu(
    val key: String,
    val depth: Int,
    val downUptimeMillis: Long,
    val offset: Offset,
    val textEntries: List<NoteeMenuEntry> = emptyList(),
    val keepsTheFocus: Boolean = false,
    val isRightClick: Boolean = false,
    val isExplicit: Boolean = false,
)

// Coordinates open menus across nested areas so only the innermost menu opens
class ItemMenuState {
    var openMenu by mutableStateOf<OpenItemMenu?>(null)
        private set

    // The press a picture move holds, by its time: its long press opens no menu until the finger
    // lifts without moving, since dragging reorders or moves the picture
    var heldDown: Long? = null
    // A primary press in a picture or video stops any enclosing block or section menu from opening
    // on a long press (right clicks and the « ··· » button keep their menus)
    var suppressedDown: Long? = null
    private var held: OpenItemMenu? = null
    private var released: Long? = null
    private var nextExplicitId: Long = -1L

    fun openBlockMenu(key: String, offset: Offset = Offset(12f, 12f)) {
        val id = nextExplicitId--
        openMenu = OpenItemMenu(
            key = key,
            depth = Int.MAX_VALUE / 2,
            downUptimeMillis = id,
            offset = offset,
            isExplicit = true,
        )
    }

    // Opens a menu unless a deeper area from the same gesture already opened its menu
    fun requestOpen(
        key: String,
        depth: Int,
        downUptimeMillis: Long,
        offset: Offset,
        textEntries: List<NoteeMenuEntry> = emptyList(),
        keepsTheFocus: Boolean = false,
        isRightClick: Boolean = false,
    ) {
        if (!isRightClick && downUptimeMillis == suppressedDown) return
        val request = OpenItemMenu(key, depth, downUptimeMillis, offset, textEntries, keepsTheFocus, isRightClick)
        if (downUptimeMillis == heldDown && released != downUptimeMillis) {
            // The innermost area's, as when it opens at once
            if (held?.takeIf { it.downUptimeMillis == downUptimeMillis && it.depth > depth } == null) held = request
            return
        }
        val current = openMenu
        if (current != null && current.downUptimeMillis == downUptimeMillis && current.depth > depth) {
            return
        }
        openMenu = request
    }

    // The finger of a held press lifted without moving: the menu its long press asked for opens, and
    // one asked for later opens at once
    fun release(downUptimeMillis: Long) {
        released = downUptimeMillis
        held?.takeIf { it.downUptimeMillis == downUptimeMillis }?.let { openMenu = it }
        held = null
    }

    // Closes the menu when an entry is selected or dismissed
    fun close() {
        openMenu = null
    }
}

// The text menus inside one area of the pane give their entries to the area's menu, so that a right
// click shows one menu. The desktop's text menu fills it (Copier when text is selected); nothing does
// on a phone, where the system's selection toolbar stays
class PaneTextMenus {
    private val sources = mutableListOf<() -> List<NoteeMenuEntry>>()

    fun add(source: () -> List<NoteeMenuEntry>) {
        sources += source
    }

    fun remove(source: () -> List<NoteeMenuEntry>) {
        sources -= source
    }

    // The texts that offer entries for what is under the pointer, as a link's: given where the
    // pointer was pressed, in the window
    private val pointSources = mutableListOf<(Offset) -> List<NoteeMenuEntry>>()

    fun addAtPoint(source: (Offset) -> List<NoteeMenuEntry>) {
        pointSources += source
    }

    fun removeAtPoint(source: (Offset) -> List<NoteeMenuEntry>) {
        pointSources -= source
    }

    // The text of the area being typed in, which gives what its caret or its selection offers, as the
    // toolbar's marks: null from a text that is not typed in now
    private val typedSources = mutableListOf<() -> List<NoteeMenuEntry>?>()

    fun addTyped(source: () -> List<NoteeMenuEntry>?) {
        typedSources += source
    }

    fun removeTyped(source: () -> List<NoteeMenuEntry>?) {
        typedSources -= source
    }

    // Paste interceptors registered by focused pane text fields so right-click Coller preserves
    // lossless Notee source when pasting content copied from the rendered view.
    private val pasteHandlers = mutableListOf<() -> Boolean>()

    fun addPasteHandler(handler: () -> Boolean) {
        pasteHandlers += handler
    }

    fun removePasteHandler(handler: () -> Boolean) {
        pasteHandlers -= handler
    }

    fun handlePaste(): Boolean = pasteHandlers.any { it() }

    // The entries of what is under the pointer, then those of the text being typed in, then those
    // of the first text that has something to offer now, as Couper, Copier and Coller, in groups
    fun entriesNow(at: Offset? = null): PaneTextEntries {
        val atPoint = at?.let { point -> pointSources.firstNotNullOfOrNull { source -> source(point).takeIf { it.isNotEmpty() } } }.orEmpty()
        val typed = typedSources.firstNotNullOfOrNull { it() }
        val texts = sources.firstNotNullOfOrNull { source -> source().takeIf { it.isNotEmpty() } }.orEmpty()
        return PaneTextEntries(groupedMenuEntries(atPoint, typed.orEmpty(), texts), isTypedIn = typed != null)
    }
}

// What the texts of an area offer at a press, and whether one of them is being typed in: its menu
// then leaves it the focus
class PaneTextEntries(val entries: List<NoteeMenuEntry>, val isTypedIn: Boolean)

val LocalPaneTextMenus = staticCompositionLocalOf<PaneTextMenus?> { null }

// The pane's menus and how deep the current area is, for an element that opens a menu of its own
class PaneMenuScope(val menus: ItemMenuState, val depth: Int, val key: String = "")

val LocalPaneMenuScope = staticCompositionLocalOf<PaneMenuScope?> { null }

// Wraps a rendered pane item: its menu opens on a right click or a long press
@Composable
internal fun NoteeItemMenu(
    item: CompositionItem,
    onEditInEditor: (String) -> Unit,
    menus: ItemMenuState,
    depth: Int,
    content: @Composable () -> Unit,
) {
    val insert = paneItemInsert(item)
    val entries = paneItemMenuEntries(item, onEditInEditor, insert)
    // A mouse long press on a picture, a gif or a video opens the large view: no item menu.
    // On touch, double-tap opens the large view and long press is dedicated to the context submenu.
    // A map handles touch/pointer drag directly on its canvas, so long press stays clear of its menu.
    // Whiteboard preview only opens full screen on tap, so long press opens its context menu.
    val isMediaAttachment = item is CompositionItem.Attachment &&
        (item.uiState.kind == NoteeAttachmentKind.Gallery || item.uiState.isVideoCard || item.uiState.hasOnlineVideo)
    val opensOnLongPress = item !is CompositionItem.Map && !isMediaAttachment
    val opensOnTouchLongPress = item !is CompositionItem.Map
    PaneMenuBox(
        menus = menus,
        key = item.key,
        depth = depth,
        entries = entries,
        modifier = Modifier.fillMaxWidth(),
        opensOnLongPress = opensOnLongPress,
        opensOnTouchLongPress = opensOnTouchLongPress,
    ) {
        CompositionLocalProvider(LocalPaneItemMenuEntries provides entries, LocalPaneItemInsert provides insert) { content() }
    }
}

// The entries of the item an area is in, which a part's own menu, as a list item's, shows under its own
internal val LocalPaneItemMenuEntries = staticCompositionLocalOf<List<NoteeMenuEntry>> { emptyList() }

// « Insérer » of the item an area is in, written under the item: a table's cells offer it in their
// own menus, and a text's « Lier une note » writes there
class PaneItemInsert(val entry: NoteeMenuEntry.SubMenu, val onInsert: (PaneInsertKind) -> Unit)

internal val LocalPaneItemInsert = staticCompositionLocalOf<PaneItemInsert?> { null }

// « Insérer »: what the + under the block offers, written under it (or directly on an empty line).
// Not in a note of a newer Notee, which the pane only reads. Made once for the block, of words
// the pane read once
@Suppress("NOTHING_TO_INLINE") // Inline, so that a block composed again calls no function more
@Composable
internal inline fun paneItemInsert(item: CompositionItem): PaneItemInsert? {
    val blocks = LocalPaneBlocks.current
    val insertLabels = blocks?.insertLabels
    return if (blocks == null || insertLabels == null) null else remember(blocks, insertLabels, item.key) {
        val onInsert = { kind: PaneInsertKind -> blocks.onInsert(item.key, kind) }
        PaneItemInsert(
            entry = NoteeMenuEntry.SubMenu(
                label = insertLabels.insert,
                icon = ActionbarIconPack.Plus,
                entries = paneInsertMenuEntries(insertLabels, onInsert),
            ),
            onInsert = onInsert,
        )
    }
}

// A part of an item with entries of its own above those of its item, as a list item's indent or an
// attachment's caption
@Composable
internal fun PaneItemPartMenuArea(
    key: String,
    entries: List<NoteeMenuEntry>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val itemEntries = LocalPaneItemMenuEntries.current
    PaneMenuArea(key, if (itemEntries.isEmpty()) entries else entries + NoteeMenuEntry.Divider + itemEntries, modifier, content = content)
}

// The entries of an item's menu. A lot that gives an item more to do adds them here, by the item's
// kind, above Modifier dans l'éditeur, which every item has
@Composable
fun paneItemMenuEntries(
    item: CompositionItem,
    onEditInEditor: (String) -> Unit,
    insert: PaneItemInsert? = paneItemInsert(item),
): List<NoteeMenuEntry> {
    val editInEditor = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_edit_in_editor),
        icon = ActionbarIconPack.Pencil,
        onClick = { onEditInEditor(item.key) },
    )

    // A graph's « Réglages du graphique », a map's « Réglages de la carte », a field's « Réglages du champ », and what the other kinds do
    val own = ownMenuEntries(item) + paneGraphMenuEntries(item) + paneMapMenuEntries(item) + paneWhiteboardMenuEntries(item) + paneFieldMenuEntries(item)
    // Every block of the pane moves up or down in its list, as its handle drags it
    val moves = LocalPaneBlockMoves.current?.let { moves ->
        listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_move_up),
                icon = ActionbarIconPack.ArrowMoveUp,
                isEnabled = moves.up != null,
                onClick = { moves.up?.invoke() },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_move_down),
                icon = ActionbarIconPack.ArrowMoveDown,
                isEnabled = moves.down != null,
                onClick = { moves.down?.invoke() },
            ),
        )
    }.orEmpty()
    // What destroys, as a divider's or a file's Supprimer, comes last, in a group of its own
    val (destroys, keeps) = own.partition { it is NoteeMenuEntry.Action && it.isDestructive }
    return groupedMenuEntries(keeps, moves, listOfNotNull(insert?.entry), listOf(editInEditor), destroys)
}

// Groups of entries, the empty ones left out, a divider between two
internal fun groupedMenuEntries(vararg groups: List<NoteeMenuEntry>): List<NoteeMenuEntry> =
    groups.filter { it.isNotEmpty() }.reduceOrNull { above, below -> above + NoteeMenuEntry.Divider + below }.orEmpty()

// What an item's own menu does, by its kind: a title's level, a callout's type, a divider's or widget's Supprimer
@Composable
private fun ownMenuEntries(item: CompositionItem): List<NoteeMenuEntry> {
    val blocks = LocalPaneBlocks.current
    return when (item) {
        is CompositionItem.Title -> item.uiState.onLevel?.let { onLevel ->
            listOf(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(Res.string.composition_menu_title_level),
                    icon = ToolbarIconPack.TextSize,
                    // The toolbar's three sizes, in its words: a level past 3 is drawn as the third
                    entries = listOf(Res.string.toolbar_heading_1, Res.string.toolbar_heading_2, Res.string.toolbar_heading_3)
                        .mapIndexed { index, words ->
                            val level = index + 1
                            NoteeMenuEntry.Action(
                                label = stringResource(words),
                                isEnabled = level != item.uiState.level,
                                onClick = { onLevel(level) },
                            )
                        },
                )
            )
        }.orEmpty()
        is CompositionItem.Callout -> item.onType?.let { onType ->
            listOf(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(Res.string.composition_menu_callout_type),
                    icon = ToolbarIconPack.Blockquote,
                    entries = NoteeCalloutType.entries.map { type ->
                        NoteeMenuEntry.Action(
                            label = stringResource(type.nameResource()),
                            isEnabled = type != item.type,
                            onClick = { onType(type) },
                        )
                    },
                )
            )
        }.orEmpty()
        is CompositionItem.Divider -> item.onDelete?.let { onDelete -> listOf(paneDeleteEntry(onDelete)) }.orEmpty()
        // A gallery's pictures and a video have menus of their own, which end with this one
        is CompositionItem.Attachment -> if (item.uiState.hasPictureControls) emptyList() else attachmentMenuEntries(item.uiState)
        is CompositionItem.Graph,
        is CompositionItem.Map,
        is CompositionItem.Whiteboard,
        is CompositionItem.Variable,
        is CompositionItem.NoteLink,
        is CompositionItem.Api,
        is CompositionItem.Details,
        is CompositionItem.WebClip,
        is CompositionItem.Table,
        is CompositionItem.Error -> blocks?.let { listOf(paneDeleteEntry { it.onDelete(item.key) }) }.orEmpty()
        else -> emptyList()
    }
}

// Modifier la légende and Supprimer for the file of an attachment, or for each picture of a gallery
// in an entry named after it
@Composable
private fun attachmentMenuEntries(uiState: NoteeAttachmentUiState): List<NoteeMenuEntry> {
    val onEditCaption = uiState.onEditCaption
    val onEditImage = uiState.onEditImage
    val onExtractText = uiState.onExtractText
    val onSaveCopy = uiState.onSaveCopy
    val onEmailAttachment = uiState.onEmailAttachment
    val onSendToLanPeer = uiState.onSendToLanPeer?.takeIf { uiState.lanPeers.isNotEmpty() }
    val onDelete = uiState.onDelete
    if (onEditCaption == null && onEditImage == null && onExtractText == null && onSaveCopy == null && onEmailAttachment == null && onSendToLanPeer == null &&
        uiState.onShareByLink == null && onDelete == null
    ) return emptyList()
    val editCaption = stringResource(Res.string.composition_menu_edit_caption)
    val editImageLabel = stringResource(Res.string.local_ai_edit_image)
    val extractTextLabel = stringResource(Res.string.image_text_action)
    val downloadLabel = stringResource(Res.string.composition_menu_download)
    val entriesOf: @Composable (NoteeAttachedFile) -> List<NoteeMenuEntry> = { file ->
        listOfNotNull(
            onEditCaption?.let { edit -> NoteeMenuEntry.Action(label = editCaption, icon = ActionbarIconPack.Pencil, onClick = { edit(file) }) },
            onEditImage?.let { editImg -> NoteeMenuEntry.Action(label = editImageLabel, icon = MagicEraserIcon, onClick = { editImg(file) }) },
            onExtractText?.let { extract -> NoteeMenuEntry.Action(label = extractTextLabel, icon = ActionbarIconPack.TextScan, onClick = { extract(file) }) },
            onSaveCopy?.let { save -> NoteeMenuEntry.Action(label = downloadLabel, icon = ActionbarIconPack.Download, onClick = { save(file) }) },
            attachmentShareMenuEntry(
                lanPeers = uiState.lanPeers,
                onSystemShare = uiState.onShareSystem?.let { share -> { share(file) } },
                onEmail = onEmailAttachment?.let { email -> { email(file) } },
                onSendLanPeer = uiState.onSendToLanPeer?.let { send -> { peer -> send(file, peer) } },
                onShareByLink = uiState.onShareByLink?.let { share -> { share(file) } },
            ),
            onDelete?.let { del -> paneDeleteEntry { del(file) } },
        )
    }
    val files = uiState.files.filter { it.place != null }
    if (files.isEmpty()) return emptyList()
    return if (files.size == 1) entriesOf(files[0]) else files.map { file ->
        NoteeMenuEntry.SubMenu(label = file.alt.ifEmpty { file.name }, icon = ActionbarIconPack.FileTypeJpg, entries = entriesOf(file))
    }
}

// Whether the attachment's pictures, or its video, have their own controls and menus in the pane
private val NoteeAttachmentUiState.hasPictureControls
    get() = (kind == NoteeAttachmentKind.Gallery || isVideoCard) && onPictureKey != null

// Supprimer, in red, as in every menu of the pane
@Composable
internal fun paneDeleteEntry(onDelete: () -> Unit) = NoteeMenuEntry.Action(
    label = stringResource(Res.string.composition_menu_delete),
    icon = ActionbarIconPack.Trash,
    isDestructive = true,
    onClick = onDelete,
)

// A part of an item with a menu of its own, as a table's row or a title's level: a right click on it
// opens its menu and not the item's. The key names it in the whole pane, as "table 0 row 2". Outside
// the pane's menus, as in an export, it is only its content
@Composable
internal fun PaneMenuArea(
    key: String,
    entries: List<NoteeMenuEntry>,
    modifier: Modifier = Modifier,
    opensOnLongPress: Boolean = true,
    opensOnTouchLongPress: Boolean = opensOnLongPress,
    content: @Composable () -> Unit,
) {
    val scope = LocalPaneMenuScope.current
    if (scope == null) {
        Box(modifier) { content() }
    } else {
        PaneMenuBox(scope.menus, key, scope.depth + 1, entries, modifier, opensOnLongPress, opensOnTouchLongPress, content)
    }
}

// What the last open menu showed: the menu fades out with its entries, where it was
private class LastMenu(var value: OpenItemMenu? = null)

@Composable
private fun PaneMenuBox(
    menus: ItemMenuState,
    key: String,
    depth: Int,
    entries: List<NoteeMenuEntry>,
    modifier: Modifier,
    opensOnLongPress: Boolean = true,
    opensOnTouchLongPress: Boolean = opensOnLongPress,
    content: @Composable () -> Unit,
) {
    val textMenus = remember { PaneTextMenus() }
    val paneSelection = LocalPaneSelection.current
    val scope = remember(menus, depth, key) { PaneMenuScope(menus, depth, key) }
    val open = menus.openMenu?.takeIf { it.key == key }
    val last = remember { LastMenu() }
    if (open != null) last.value = open
    val shown = open ?: last.value
    val multiEntries = if (open != null && paneSelection?.hasMultiSelection == true) paneNoteSelectionMenuEntries(paneSelection) else emptyList()
    val textEntries = multiEntries.ifEmpty { shown?.textEntries.orEmpty() }
    // Where the box is in the window, for a text inside to tell what the pointer was pressed on
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun inWindow(position: Offset) = placed[0]?.takeIf { it.isAttached }?.localToWindow(position)

    Box(
        modifier = modifier
            .onGloballyPositioned { placed[0] = it }
            .pointerInput(key, opensOnLongPress, opensOnTouchLongPress) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Press) continue
                        val down = event.changes.firstOrNull { it.pressed } ?: continue
                        val allowsLongPress = if (down.type == PointerType.Touch) opensOnTouchLongPress else opensOnLongPress
                        if (event.buttons.isSecondaryPressed) {
                            val winPos = inWindow(down.position)
                            if (paneSelection != null && paneSelection.hasMultiSelection) {
                                val pt = winPos?.let { paneSelection.pointAtWindow(it) }
                                if (pt != null && paneSelection.containsSourceOffset(pt.sourceOffset)) {
                                    menus.requestOpen(key, depth, down.uptimeMillis, down.position, emptyList(), keepsTheFocus = true, isRightClick = true)
                                    event.changes.forEach { it.consume() }
                                    continue
                                } else {
                                    paneSelection.clear()
                                }
                            } else if (paneSelection?.hasSingleBlockSelection == true) {
                                paneSelection.clearSingleBlock()
                            }
                            val texts = textMenus.entriesNow(winPos)
                            menus.requestOpen(key, depth, down.uptimeMillis, down.position, texts.entries, keepsTheFocus = texts.isTypedIn, isRightClick = true)
                            // The text inside opens no menu of its own: this one holds its entries,
                            // and a text typed in keeps its caret and its selection
                            event.changes.forEach { it.consume() }
                        } else if (!allowsLongPress) {
                            menus.suppressedDown = down.uptimeMillis
                        } else if (event.changes.count { it.pressed } == 1 && (down.type == PointerType.Touch || event.buttons.isPrimaryPressed) && staysDownAndStill(down)) {
                            if (down.type == PointerType.Touch && paneSelection?.hasAnySelection == true) continue
                            if (menus.suppressedDown == down.uptimeMillis) continue
                            menus.requestOpen(key, depth, down.uptimeMillis, down.position, textMenus.entriesNow(inWindow(down.position)).entries)
                            if (menus.heldDown != down.uptimeMillis) {
                                takeTheLift(down, PointerEventPass.Initial)
                            }
                        }
                    }
                }
            }
    ) {
        CompositionLocalProvider(
            LocalPaneTextMenus provides textMenus,
            LocalPaneMenuScope provides scope,
        ) {
            content()
        }

        NoteeMenu(
            expanded = open != null,
            onDismissRequest = { menus.close() },
            entries = if (textEntries.isEmpty()) entries else textEntries + NoteeMenuEntry.Divider + entries,
            at = shown?.offset ?: Offset.Zero,
            // Over a text typed in, the keys stay in the text, as the toolbar's buttons leave them
            isFocusable = shown?.keepsTheFocus != true,
        )
    }
}
