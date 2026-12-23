package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchOccurrence
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.DeepSearchSpaceGroup
import com.melanoxy.noteelus.data.search.GatedDeepSearchCorpusFlow
import com.melanoxy.noteelus.data.search.findAccentInsensitiveHighlightRanges
import com.melanoxy.noteelus.data.semantic.DeepSearchHybridMerger
import com.melanoxy.noteelus.data.semantic.SemanticModality
import com.melanoxy.noteelus.data.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.menu.commandKeysName
import com.melanoxy.noteelus.ui.components.items.actionBar.NotesMapEntrySign
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.accentColorOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.semantic_badge_audio
import noteelus.composeapp.generated.resources.semantic_badge_text
import noteelus.composeapp.generated.resources.semantic_badge_visual
import noteelus.composeapp.generated.resources.a11y_gallery_clear_search
import noteelus.composeapp.generated.resources.a11y_icon_settings
import noteelus.composeapp.generated.resources.action_item_agenda
import noteelus.composeapp.generated.resources.action_item_files
import noteelus.composeapp.generated.resources.action_item_notes_map
import noteelus.composeapp.generated.resources.action_item_import_note
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.top_bar_find_in_note
import noteelus.composeapp.generated.resources.top_bar_no_matching_notes
import noteelus.composeapp.generated.resources.top_bar_quick_actions
import noteelus.composeapp.generated.resources.top_bar_search_a11y
import noteelus.composeapp.generated.resources.top_bar_search_actions_label
import noteelus.composeapp.generated.resources.top_bar_search_active_badge
import noteelus.composeapp.generated.resources.top_bar_search_count_file_many
import noteelus.composeapp.generated.resources.top_bar_search_count_file_one
import noteelus.composeapp.generated.resources.top_bar_search_count_note_many
import noteelus.composeapp.generated.resources.top_bar_search_count_note_one
import noteelus.composeapp.generated.resources.top_bar_search_count_occ_many
import noteelus.composeapp.generated.resources.top_bar_search_count_occ_one
import noteelus.composeapp.generated.resources.top_bar_search_file_badge
import noteelus.composeapp.generated.resources.top_bar_search_page_badge
import noteelus.composeapp.generated.resources.top_bar_search_file_in_note
import noteelus.composeapp.generated.resources.top_bar_search_hint
import noteelus.composeapp.generated.resources.top_bar_search_locked_many
import noteelus.composeapp.generated.resources.top_bar_search_locked_one
import noteelus.composeapp.generated.resources.top_bar_search_open_hint
import noteelus.composeapp.generated.resources.top_bar_search_recent_notes
import noteelus.composeapp.generated.resources.top_bar_search_scope_active
import noteelus.composeapp.generated.resources.top_bar_search_scope_active_named
import noteelus.composeapp.generated.resources.top_bar_search_scope_all
import org.jetbrains.compose.resources.stringResource

@Stable
class DesktopTopBarSlot {
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalDesktopTopBarSlot = compositionLocalOf<DesktopTopBarSlot?> { null }

private data class QuickSearchNoteItem(
    val noteId: Long,
    val title: String,
    val spaceId: Long?,
    val spaceName: String?,
    val spaceDotColor: Color?,
    val icon: String? = null,
)

private class RightAlignedBelowAnchorPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val desiredX = (anchorBounds.right - popupContentSize.width).coerceIn(marginPx, maxX)
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val desiredY = (anchorBounds.bottom + gapPx).coerceIn(marginPx, maxY)
        return IntOffset(desiredX, desiredY)
    }
}

internal fun buildDeepSearchHighlightedText(
    text: String,
    query: String,
    highlightColor: Color,
    highlightBg: Color = Color.Transparent,
): AnnotatedString = buildAnnotatedString {
    val ranges = findAccentInsensitiveHighlightRanges(text, query)
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var cursor = 0
    for (range in ranges) {
        val start = range.first.coerceIn(0, text.length)
        val end = (range.last + 1).coerceIn(start, text.length)
        if (start > cursor) {
            append(text.substring(cursor, start))
        }
        if (end > start) {
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.SemiBold,
                    background = highlightBg,
                )
            ) {
                append(text.substring(start, end))
            }
        }
        cursor = end
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

@Composable
fun DesktopPureTopBar(
    actionBarUiState: ActionBarUiState,
    onToggleFindInNote: () -> Unit,
    isPaletteOpen: Boolean,
    onPaletteOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    inTitleBar: Boolean = false,
    onSearchBarBoundsChanged: ((Rect) -> Unit)? = null,
    onOpenDeepSearchResult: ((DeepSearchOccurrence, String) -> Unit)? = null,
) {
    val shortcutHint = commandKeysName('P')
    val barHeight = if (inTitleBar) 24.dp else 28.dp

    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
    val defaultAccent by actionBarUiState.defaultAccentStateFlow.collectAsState()
    val isMacDesktop = getPlatform().platformOs == PlatformOs.MAC

    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(DeepSearchScope.ALL_SPACES) }
    var selectedIndex by remember { mutableStateOf(0) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val isDeepSearchActive = isPaletteOpen && query.isNotBlank()
    DisposableEffect(actionBarUiState.deepSearchCorpusStateFlow, isDeepSearchActive) {
        val gated = actionBarUiState.deepSearchCorpusStateFlow as? GatedDeepSearchCorpusFlow
        if (isDeepSearchActive && gated != null) {
            gated.acquire()
            onDispose { gated.release() }
        } else {
            onDispose {}
        }
    }
    val deepSearchCorpus = if (isDeepSearchActive) {
        actionBarUiState.deepSearchCorpusStateFlow.collectAsState().value
    } else {
        DeepSearchCorpus()
    }

    val untitledLabel = stringResource(Res.string.file_name_untitled)
    val fileInNoteTemplate = stringResource(Res.string.top_bar_search_file_in_note)

    val recentNotes = remember(isPaletteOpen, spacesTree, defaultAccent, untitledLabel) {
        if (!isPaletteOpen) return@remember emptyList()
        val active = spacesTree.activeBranch()
        val activeSpaceId = active?.space?.id
        val orderedBranches = buildList {
            if (active != null) add(active)
            spacesTree.spaces.filterTo(this) { it.space.id != activeSpaceId }
        }
        orderedBranches.flatMap { branch ->
            val dot = accentColorOf(branch.space.accentColor ?: defaultAccent)
            branch.tree.containers
                .filter { !it.container.isKeychain && !it.isLocked }
                .flatMap { c -> c.folders.flatMap { it.notes } + c.notes }
                .plus(branch.tree.folders.flatMap { it.notes })
                .map { note ->
                    QuickSearchNoteItem(
                        noteId = note.id,
                        title = note.title.ifBlank { untitledLabel },
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        spaceDotColor = dot,
                        icon = note.icon,
                    )
                }
        }.take(6)
    }

    val noteUuidByNoteId = remember(isDeepSearchActive, spacesTree) {
        if (!isDeepSearchActive) emptyMap()
        else buildMap<Long, String> {
            for (branch in spacesTree.spaces) {
                for (cb in branch.tree.containers) {
                    if (cb.container.isKeychain || cb.isLocked) continue
                    for (fb in cb.folders) {
                        for (n in fb.notes) put(n.id, n.uuid)
                    }
                    for (n in cb.notes) put(n.id, n.uuid)
                }
                for (fb in branch.tree.folders) {
                    for (n in fb.notes) put(n.id, n.uuid)
                }
            }
        }
    }

    var deepResults by remember { mutableStateOf(DeepSearchResults(query = "")) }
    LaunchedEffect(isPaletteOpen, isDeepSearchActive, deepSearchCorpus, spacesTree, noteUuidByNoteId, query, scope, fileInNoteTemplate) {
        if (!isPaletteOpen) return@LaunchedEffect
        val trimmed = query.trim()
        val lockedCount = if (isDeepSearchActive) {
            if (scope == DeepSearchScope.ACTIVE_SPACE) deepSearchCorpus.lockedContainerCountActive
            else deepSearchCorpus.lockedContainerCountAll
        } else {
            if (scope == DeepSearchScope.ACTIVE_SPACE) {
                spacesTree.activeBranch()?.tree?.containers?.count { !it.container.isKeychain && it.isLocked } ?: 0
            } else {
                spacesTree.spaces.sumOf { b -> b.tree.containers.count { !it.container.isKeychain && it.isLocked } }
            }
        }
        if (trimmed.isEmpty()) {
            deepResults = DeepSearchResults(query = query, lockedContainerCount = lockedCount)
        } else {
            val formatter: (String) -> String = { noteTitle -> fileInNoteTemplate.replace("%1\$s", noteTitle) }
            val lexical = withContext(Dispatchers.Default) {
                DeepSearchEngine.search(
                    corpus = deepSearchCorpus,
                    rawQuery = query,
                    scope = scope,
                    maxTotal = 60,
                    attachedInNoteFormatter = formatter,
                )
            }
            deepResults = lexical
            if (trimmed.length >= 2) {
                delay(140L)
                val semanticHits = SemanticSearchBridge.searchNotesAndFiles(
                    query = trimmed,
                    scope = scope,
                    corpus = deepSearchCorpus,
                    noteUuidByNoteId = noteUuidByNoteId,
                    limit = 30,
                )
                if (semanticHits.isNotEmpty()) {
                    deepResults = withContext(Dispatchers.Default) {
                        DeepSearchHybridMerger.merge(
                            lexical = lexical,
                            semanticHits = semanticHits,
                            corpus = deepSearchCorpus,
                            noteUuidByNoteId = noteUuidByNoteId,
                            scope = scope,
                            maxTotal = 60,
                            attachedInNoteFormatter = formatter,
                        )
                    }
                }
            }
        }
    }

    val flatOccurrences = remember(deepResults) {
        deepResults.groups.flatMap { it.occurrences }
    }

    LaunchedEffect(isPaletteOpen) {
        query = ""
        scope = DeepSearchScope.ALL_SPACES
        selectedIndex = 0
        hadFocus = false
        if (isPaletteOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun closePalette() {
        onPaletteOpenChange(false)
        focusManager.clearFocus()
    }

    fun openRecentNote(item: QuickSearchNoteItem) {
        if (item.spaceId != null) {
            actionBarUiState.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(item.spaceId, item.noteId))
        } else {
            actionBarUiState.onActionClick(ActionBarAction.OpenSharedNote(item.noteId))
        }
        closePalette()
    }

    fun openOccurrence(occ: DeepSearchOccurrence) {
        if (onOpenDeepSearchResult != null) {
            val effectiveQuery = if (occ.kind == DeepSearchResultKind.FILE) {
                occ.fileDisplayName ?: query
            } else {
                query
            }
            onOpenDeepSearchResult.invoke(occ, effectiveQuery)
        } else if (occ.spaceId != null) {
            actionBarUiState.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(occ.spaceId, occ.noteId))
        } else {
            actionBarUiState.onActionClick(ActionBarAction.OpenSharedNote(occ.noteId))
        }
        closePalette()
    }

    val searchShape = RoundedCornerShape(8.dp)
    val omnibarLabel = stringResource(Res.string.top_bar_search_a11y)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isDark = Notee.colors.isDark
    val idleBg = if (isDark) lerp(Notee.colors.windowBg, Notee.colors.cardBg, 0.55f) else Color(0xFFE7EAEF)
    val hoverBg = if (isDark) lerp(Notee.colors.windowBg, Notee.colors.cardBg, 0.80f) else Color(0xFFE1E5EC)
    val idleBorder = if (isDark) Notee.colors.cardBorder else Color(0xFFD9DEE7)
    val hoverBorder = if (isDark) Notee.colors.border else Color(0xFFCBD2DE)
    val openBorder = lerp(idleBorder, Notee.colors.accent, 0.65f)

    val surfaceBg by animateColorAsState(
        targetValue = when {
            isPaletteOpen -> Notee.colors.cardBg
            isHovered -> hoverBg
            else -> idleBg
        },
        animationSpec = tween(120),
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPaletteOpen -> openBorder
            isHovered -> hoverBorder
            else -> idleBorder
        },
        animationSpec = tween(120),
    )
    val borderWidth = 1.dp
    val keycapBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val leadingIconTint = if (isPaletteOpen) Notee.colors.accent else Notee.colors.textMuted.copy(alpha = 0.85f)

    val hasQuery = query.trim().isNotEmpty()
    val isQuerySettled = deepResults.query == query
    val activeListSize = if (hasQuery) flatOccurrences.size else recentNotes.size

    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    val expandedWidth = remember(windowWidthPx, density) {
        if (windowWidthPx <= 0) 680.dp
        else with(density) { (windowWidthPx.toDp() - 24.dp).coerceIn(340.dp, 680.dp) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (inTitleBar) Modifier
                else Modifier.padding(top = 2.dp, bottom = 4.dp, start = 4.dp, end = 4.dp)
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .widthIn(max = if (inTitleBar) 300.dp else 320.dp)
                    .fillMaxWidth()
                    .height(barHeight)
                    .onGloballyPositioned { coordinates ->
                        onSearchBarBoundsChanged?.invoke(coordinates.boundsInRoot())
                    }
                    .clip(searchShape)
                    .background(surfaceBg, searchShape)
                    .border(
                        width = borderWidth,
                        color = borderColor,
                        shape = searchShape,
                    )
                    .then(
                        if (!isPaletteOpen) {
                            Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .focusProperties { canFocus = false }
                                .semantics { contentDescription = omnibarLabel }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { onPaletteOpenChange(true) },
                                )
                        } else {
                            Modifier.semantics { contentDescription = omnibarLabel }
                        }
                    )
                    .padding(start = 9.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = NoteeIconPack.Search,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = leadingIconTint,
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (!isPaletteOpen || query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.top_bar_search_hint),
                            color = Notee.colors.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isPaletteOpen) {
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                selectedIndex = 0
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Notee.colors.text,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            ),
                            cursorBrush = SolidColor(Notee.colors.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) hadFocus = true
                                    else if (hadFocus) onPaletteOpenChange(false)
                                }
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val isCmdMod = if (isMacDesktop) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed && !event.isMetaPressed
                                    when {
                                        event.key == Key.Escape -> {
                                            closePalette()
                                            true
                                        }
                                        isCmdMod && !event.isShiftPressed && !event.isAltPressed && event.key == Key.P -> {
                                            closePalette()
                                            true
                                        }
                                        event.key == Key.DirectionDown -> {
                                            if (activeListSize > 0) {
                                                selectedIndex = (selectedIndex + 1) % activeListSize
                                            }
                                            true
                                        }
                                        event.key == Key.DirectionUp -> {
                                            if (activeListSize > 0) {
                                                selectedIndex = (selectedIndex - 1 + activeListSize) % activeListSize
                                            }
                                            true
                                        }
                                        event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                            if (hasQuery) {
                                                val target = flatOccurrences.getOrNull(selectedIndex) ?: flatOccurrences.firstOrNull()
                                                if (target != null) openOccurrence(target)
                                            } else {
                                                val target = recentNotes.getOrNull(selectedIndex) ?: recentNotes.firstOrNull()
                                                if (target != null) openRecentNote(target)
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                },
                        )
                    }
                }
                if (isPaletteOpen && query.isNotEmpty()) {
                    val clearLabel = stringResource(Res.string.a11y_gallery_clear_search)
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(keycapBg, RoundedCornerShape(5.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                query = ""
                                selectedIndex = 0
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NoteeIconPack.X,
                            contentDescription = clearLabel,
                            modifier = Modifier.size(11.dp),
                            tint = Notee.colors.textMuted,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .background(keycapBg, RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortcutHint,
                            color = Notee.colors.textMuted,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (isPaletteOpen) {
                val activeSpaceName = spacesTree.activeBranch()?.space?.name.orEmpty()
                QuickCommandPaletteMenu(
                    query = query,
                    hasQuery = hasQuery,
                    isQuerySettled = isQuerySettled,
                    expandedWidth = expandedWidth,
                    scope = scope,
                    onScopeChange = {
                        scope = it
                        selectedIndex = 0
                    },
                    activeSpaceName = activeSpaceName,
                    defaultAccent = defaultAccent,
                    recentNotes = recentNotes,
                    deepResults = deepResults,
                    flatOccurrences = flatOccurrences,
                    selectedIndex = selectedIndex.coerceIn(0, (activeListSize - 1).coerceAtLeast(0)),
                    onHoverIndex = { selectedIndex = it },
                    onSelectRecentNote = ::openRecentNote,
                    onSelectOccurrence = ::openOccurrence,
                    onDismiss = ::closePalette,
                    onAction = { action ->
                        actionBarUiState.onActionClick(action)
                        closePalette()
                    },
                    onToggleFindInNote = {
                        onToggleFindInNote()
                        closePalette()
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickCommandPaletteMenu(
    query: String,
    hasQuery: Boolean,
    isQuerySettled: Boolean,
    expandedWidth: Dp,
    scope: DeepSearchScope,
    onScopeChange: (DeepSearchScope) -> Unit,
    activeSpaceName: String,
    defaultAccent: AccentColor,
    recentNotes: List<QuickSearchNoteItem>,
    deepResults: DeepSearchResults,
    flatOccurrences: List<DeepSearchOccurrence>,
    selectedIndex: Int,
    onHoverIndex: (Int) -> Unit,
    onSelectRecentNote: (QuickSearchNoteItem) -> Unit,
    onSelectOccurrence: (DeepSearchOccurrence) -> Unit,
    onDismiss: () -> Unit,
    onAction: (ActionBarAction) -> Unit,
    onToggleFindInNote: () -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 6.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val positionProvider = remember(gapPx, marginPx) {
        RightAlignedBelowAnchorPositionProvider(gapPx = gapPx, marginPx = marginPx)
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Notee.colors.menuBg,
            border = BorderStroke(1.dp, Notee.colors.cardBorder),
            shadowElevation = 12.dp,
        ) {
            if (!hasQuery) {
                EmptyQuickPaletteContent(
                    recentNotes = recentNotes,
                    selectedIndex = selectedIndex,
                    lockedContainerCount = deepResults.lockedContainerCount,
                    onSelectRecentNote = onSelectRecentNote,
                    onAction = onAction,
                    onToggleFindInNote = onToggleFindInNote,
                )
            } else {
                ExpandedDeepSearchContent(
                    query = query,
                    isQuerySettled = isQuerySettled,
                    expandedWidth = expandedWidth,
                    scope = scope,
                    onScopeChange = onScopeChange,
                    activeSpaceName = activeSpaceName,
                    defaultAccent = defaultAccent,
                    deepResults = deepResults,
                    flatOccurrences = flatOccurrences,
                    selectedIndex = selectedIndex,
                    onHoverIndex = onHoverIndex,
                    onSelectOccurrence = onSelectOccurrence,
                    onAction = onAction,
                    onToggleFindInNote = onToggleFindInNote,
                )
            }
        }
    }
}

@Composable
private fun EmptyQuickPaletteContent(
    recentNotes: List<QuickSearchNoteItem>,
    selectedIndex: Int,
    lockedContainerCount: Int,
    onSelectRecentNote: (QuickSearchNoteItem) -> Unit,
    onAction: (ActionBarAction) -> Unit,
    onToggleFindInNote: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(360.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = stringResource(Res.string.top_bar_search_recent_notes),
            color = Notee.colors.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (recentNotes.isEmpty()) {
                Text(
                    text = stringResource(Res.string.top_bar_no_matching_notes),
                    color = Notee.colors.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            } else {
                recentNotes.forEachIndexed { idx, item ->
                    val isHighlighted = idx == selectedIndex && selectedIndex > 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (isHighlighted) Modifier.background(Notee.colors.accent.copy(alpha = 0.12f))
                                else Modifier
                            )
                            .clickable { onSelectRecentNote(item) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = noteIconVector(item.icon),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Notee.colors.icon,
                        )
                        Text(
                            text = item.title,
                            color = Notee.colors.text,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (item.spaceName != null && item.spaceDotColor != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(item.spaceDotColor, CircleShape),
                                )
                                Text(
                                    text = item.spaceName,
                                    color = Notee.colors.textMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = Notee.colors.cardBorder,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.top_bar_quick_actions),
                color = Notee.colors.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            if (lockedContainerCount > 0) {
                LockedContainersNotice(lockedContainerCount)
            }
        }

        QuickActionRow(
            label = stringResource(Res.string.top_bar_find_in_note),
            icon = NoteeIconPack.ManageSearch,
            shortcut = KeyShortcut.FIND.keysName(),
            onClick = onToggleFindInNote,
        )
        QuickActionRow(
            label = stringResource(Res.string.action_item_new_note),
            icon = NoteeIconPack.FilePlus2,
            onClick = { onAction(ActionBarAction.CreateNewNote) },
        )
        QuickActionRow(
            label = stringResource(Res.string.action_item_agenda),
            icon = AgendaEntrySign,
            shortcut = KeyShortcut.AGENDA.keysName(),
            onClick = { onAction(ActionBarAction.OpenAgenda) },
        )
        QuickActionRow(
            label = stringResource(Res.string.action_item_files),
            icon = FilesEntrySign,
            shortcut = KeyShortcut.FILES.keysName(),
            onClick = { onAction(ActionBarAction.OpenFilesLibrary) },
        )
        QuickActionRow(
            label = stringResource(Res.string.action_item_notes_map),
            icon = NotesMapEntrySign,
            shortcut = KeyShortcut.NOTES_MAP.keysName(),
            onClick = { onAction(ActionBarAction.OpenNotesMap) },
        )
        QuickActionRow(
            label = stringResource(Res.string.action_item_import_note),
            icon = ActionbarIconPack.FileSymlink,
            onClick = { onAction(ActionBarAction.ImportNote) },
        )
        QuickActionRow(
            label = stringResource(Res.string.a11y_icon_settings),
            icon = ActionbarIconPack.Settings,
            onClick = { onAction(ActionBarAction.OpenNoteeSettings) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedDeepSearchContent(
    query: String,
    isQuerySettled: Boolean,
    expandedWidth: Dp,
    scope: DeepSearchScope,
    onScopeChange: (DeepSearchScope) -> Unit,
    activeSpaceName: String,
    defaultAccent: AccentColor,
    deepResults: DeepSearchResults,
    flatOccurrences: List<DeepSearchOccurrence>,
    selectedIndex: Int,
    onHoverIndex: (Int) -> Unit,
    onSelectOccurrence: (DeepSearchOccurrence) -> Unit,
    onAction: (ActionBarAction) -> Unit,
    onToggleFindInNote: () -> Unit,
) {
    val selectedOccurrence = flatOccurrences.getOrNull(selectedIndex) ?: flatOccurrences.firstOrNull()
    val listScrollState = rememberScrollState()
    val rowBounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    var listViewportHeight by remember { mutableStateOf(0) }

    LaunchedEffect(deepResults.query, deepResults.groups.size) {
        rowBounds.clear()
    }

    LaunchedEffect(selectedIndex, flatOccurrences.size, listViewportHeight) {
        val bounds = rowBounds[selectedIndex] ?: return@LaunchedEffect
        val (rowTop, rowHeight) = bounds
        val rowBottom = rowTop + rowHeight
        val currentScroll = listScrollState.value
        if (rowTop < currentScroll) {
            listScrollState.animateScrollTo(rowTop)
        } else if (listViewportHeight > 0 && rowBottom > currentScroll + listViewportHeight) {
            listScrollState.animateScrollTo(rowBottom - listViewportHeight)
        }
    }

    Column(
        modifier = Modifier.width(expandedWidth),
    ) {
        // 1. Scope selector + summary counts
        DeepSearchScopeBar(
            scope = scope,
            onScopeChange = onScopeChange,
            activeSpaceName = activeSpaceName,
            deepResults = deepResults,
        )

        HorizontalDivider(color = Notee.colors.cardBorder)

        // 2. Space-grouped occurrence list (plain Column + verticalScroll avoids SubcomposeLayout intrinsic crash)
        if (flatOccurrences.isEmpty()) {
            if (isQuerySettled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(Res.string.top_bar_no_matching_notes),
                        color = Notee.colors.textMuted,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 236.dp)
                    .onGloballyPositioned { listViewportHeight = it.size.height }
                    .verticalScroll(listScrollState)
                    .padding(vertical = 4.dp),
            ) {
                var runningIndex = 0
                for (group in deepResults.groups) {
                    SpaceGroupHeaderRow(
                        group = group,
                        defaultAccent = defaultAccent,
                    )
                    for (occ in group.occurrences) {
                        val flatIndex = runningIndex++
                        DeepSearchOccurrenceRow(
                            occurrence = occ,
                            query = deepResults.query.ifBlank { query },
                            isSelected = flatIndex == selectedIndex,
                            onBoundsKnown = { top, height -> rowBounds[flatIndex] = top to height },
                            onHover = { onHoverIndex(flatIndex) },
                            onClick = { onSelectOccurrence(occ) },
                        )
                    }
                }
            }
        }

        // 3. Live context preview pane
        if (selectedOccurrence != null) {
            HorizontalDivider(color = Notee.colors.cardBorder)
            DeepSearchPreviewPane(
                occurrence = selectedOccurrence,
                query = deepResults.query.ifBlank { query },
                defaultAccent = defaultAccent,
                onOpen = { onSelectOccurrence(selectedOccurrence) },
            )
        }

        // 4. Compact horizontal Quick Actions + locked containers notice
        HorizontalDivider(color = Notee.colors.cardBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.top_bar_search_actions_label),
                    color = Notee.colors.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterVertically).padding(end = 2.dp),
                )
                QuickActionChip(
                    label = stringResource(Res.string.top_bar_find_in_note),
                    shortcut = KeyShortcut.FIND.keysName(),
                    onClick = onToggleFindInNote,
                )
                QuickActionChip(
                    label = stringResource(Res.string.action_item_new_note),
                    onClick = { onAction(ActionBarAction.CreateNewNote) },
                )
                QuickActionChip(
                    label = stringResource(Res.string.action_item_agenda),
                    shortcut = KeyShortcut.AGENDA.keysName(),
                    onClick = { onAction(ActionBarAction.OpenAgenda) },
                )
                QuickActionChip(
                    label = stringResource(Res.string.action_item_files),
                    shortcut = KeyShortcut.FILES.keysName(),
                    onClick = { onAction(ActionBarAction.OpenFilesLibrary) },
                )
                QuickActionChip(
                    label = stringResource(Res.string.action_item_notes_map),
                    shortcut = KeyShortcut.NOTES_MAP.keysName(),
                    onClick = { onAction(ActionBarAction.OpenNotesMap) },
                )
                QuickActionChip(
                    label = stringResource(Res.string.action_item_import_note),
                    onClick = { onAction(ActionBarAction.ImportNote) },
                )
                QuickActionChip(
                    label = stringResource(Res.string.a11y_icon_settings),
                    onClick = { onAction(ActionBarAction.OpenNoteeSettings) },
                )
            }
            if (deepResults.lockedContainerCount > 0) {
                Spacer(Modifier.width(10.dp))
                LockedContainersNotice(deepResults.lockedContainerCount)
            }
        }
    }
}

@Composable
private fun DeepSearchScopeBar(
    scope: DeepSearchScope,
    onScopeChange: (DeepSearchScope) -> Unit,
    activeSpaceName: String,
    deepResults: DeepSearchResults,
) {
    val pillContainerBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f)
    val activeLabel = if (activeSpaceName.isNotBlank() && activeSpaceName.length <= 16) {
        stringResource(Res.string.top_bar_search_scope_active_named, activeSpaceName)
    } else {
        stringResource(Res.string.top_bar_search_scope_active)
    }

    val occText = if (deepResults.totalOccurrences == 1) {
        stringResource(Res.string.top_bar_search_count_occ_one)
    } else {
        stringResource(Res.string.top_bar_search_count_occ_many, deepResults.totalOccurrences)
    }
    val noteText = if (deepResults.totalNotes == 1) {
        stringResource(Res.string.top_bar_search_count_note_one)
    } else {
        stringResource(Res.string.top_bar_search_count_note_many, deepResults.totalNotes)
    }
    val fileText = when {
        deepResults.totalFiles == 1 -> stringResource(Res.string.top_bar_search_count_file_one)
        deepResults.totalFiles > 1 -> stringResource(Res.string.top_bar_search_count_file_many, deepResults.totalFiles)
        else -> null
    }
    val statsSummary = buildString {
        append(occText)
        if (deepResults.totalNotes > 0) append(" · ").append(noteText)
        if (fileText != null) append(" · ").append(fileText)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(pillContainerBg, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ScopePillButton(
                label = stringResource(Res.string.top_bar_search_scope_all),
                selected = scope == DeepSearchScope.ALL_SPACES,
                onClick = { onScopeChange(DeepSearchScope.ALL_SPACES) },
            )
            ScopePillButton(
                label = activeLabel,
                selected = scope == DeepSearchScope.ACTIVE_SPACE,
                onClick = { onScopeChange(DeepSearchScope.ACTIVE_SPACE) },
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = statsSummary,
            color = Notee.colors.textMuted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScopePillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(
                if (selected) Modifier.background(Notee.colors.accent.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                else Modifier
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Notee.colors.accent else Notee.colors.textMuted,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SpaceGroupHeaderRow(
    group: DeepSearchSpaceGroup,
    defaultAccent: AccentColor,
) {
    val dotColor = accentColorOf(group.spaceAccentColor ?: defaultAccent)
    val badgeBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(dotColor, CircleShape),
        )
        Text(
            text = group.spaceName,
            color = Notee.colors.text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (group.isActiveSpace) {
            Box(
                modifier = Modifier
                    .background(badgeBg, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = stringResource(Res.string.top_bar_search_active_badge),
                    color = Notee.colors.textMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun DeepSearchOccurrenceRow(
    occurrence: DeepSearchOccurrence,
    query: String,
    isSelected: Boolean,
    onBoundsKnown: (top: Int, height: Int) -> Unit,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val isHovered by rowInteraction.collectIsHoveredAsState()
    LaunchedEffect(isHovered) {
        if (isHovered) onHover()
    }

    val highlightColor = Notee.colors.accent
    val highlightBg = Notee.colors.accent.copy(alpha = 0.16f)
    val displayTitle = if (occurrence.kind == DeepSearchResultKind.FILE) {
        occurrence.fileDisplayName ?: occurrence.noteTitle
    } else {
        occurrence.noteTitle
    }
    val annotatedTitle = remember(displayTitle, query, highlightColor, highlightBg) {
        buildDeepSearchHighlightedText(displayTitle, query, highlightColor, highlightBg)
    }
    val annotatedSnippet = remember(occurrence.snippet, query, highlightColor, highlightBg) {
        buildDeepSearchHighlightedText(occurrence.snippet, query, highlightColor, highlightBg)
    }
    val rowIcon = when (occurrence.kind) {
        DeepSearchResultKind.FILE -> {
            if (occurrence.fileDisplayName?.endsWith(".pdf", ignoreCase = true) == true) {
                ActionbarIconPack.FileTypePdf
            } else {
                ActionbarIconPack.FileDescription
            }
        }
        DeepSearchResultKind.NOTE -> noteIconVector(occurrence.noteIcon)
    }
    val badgeBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                onBoundsKnown(coords.positionInParent().y.toInt(), coords.size.height)
            }
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isSelected) Modifier.background(Notee.colors.accent.copy(alpha = 0.12f))
                else Modifier
            )
            .hoverable(rowInteraction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = rowIcon,
            contentDescription = null,
            modifier = Modifier.padding(top = 2.dp).size(14.dp),
            tint = if (isSelected) Notee.colors.accent else Notee.colors.icon,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = annotatedTitle,
                        color = Notee.colors.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (occurrence.pathLabel.isNotBlank()) {
                        Text(
                            text = "· ${occurrence.pathLabel}",
                            color = Notee.colors.textMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (occurrence.isSemanticOnly) {
                        val badgeRes = when (occurrence.semanticModality) {
                            SemanticModality.IMAGE, SemanticModality.VIDEO -> Res.string.semantic_badge_visual
                            SemanticModality.AUDIO -> Res.string.semantic_badge_audio
                            else -> Res.string.semantic_badge_text
                        }
                        Box(
                            modifier = Modifier
                                .background(Notee.colors.accent.copy(alpha = 0.13f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = stringResource(badgeRes),
                                color = Notee.colors.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                when {
                    occurrence.kind == DeepSearchResultKind.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            occurrence.filePageNumber?.let { pageNum ->
                                Box(
                                    modifier = Modifier
                                        .background(Notee.colors.accent.copy(alpha = 0.13f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.top_bar_search_page_badge, pageNum),
                                        color = Notee.colors.accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .background(badgeBg, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.top_bar_search_file_badge),
                                    color = Notee.colors.textMuted,
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                    occurrence.lineNumber != null -> {
                        Text(
                            text = "L.${occurrence.lineNumber}",
                            color = Notee.colors.textMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            if (occurrence.snippet.isNotBlank()) {
                Text(
                    text = annotatedSnippet,
                    color = Notee.colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DeepSearchPreviewPane(
    occurrence: DeepSearchOccurrence,
    query: String,
    defaultAccent: AccentColor,
    onOpen: () -> Unit,
) {
    val previewBg = if (Notee.colors.isDark) Color.Black.copy(alpha = 0.20f) else Color(0xFFF7F8FA)
    val keycapBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val dotColor = accentColorOf(occurrence.spaceAccentColor ?: defaultAccent)
    val highlightColor = Notee.colors.accent
    val highlightBg = Notee.colors.accent.copy(alpha = 0.18f)

    val previewTitle = if (occurrence.kind == DeepSearchResultKind.FILE) {
        occurrence.fileDisplayName ?: occurrence.noteTitle
    } else {
        occurrence.noteTitle
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(previewBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(dotColor, CircleShape),
                )
                Text(
                    text = previewTitle,
                    color = Notee.colors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("· ")
                        append(occurrence.spaceName)
                        if (occurrence.pathLabel.isNotBlank()) {
                            append(" / ")
                            append(occurrence.pathLabel)
                        }
                    },
                    color = Notee.colors.textMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(keycapBg, RoundedCornerShape(5.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(Res.string.top_bar_search_open_hint),
                    color = Notee.colors.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        HorizontalDivider(color = Notee.colors.cardBorder.copy(alpha = 0.6f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 164.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (occurrence.previewLines.isEmpty()) {
                Text(
                    text = occurrence.snippet.ifBlank { previewTitle },
                    color = Notee.colors.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            } else {
                occurrence.previewLines.forEach { line ->
                    val annotatedLine = remember(line.text, query, highlightColor, highlightBg) {
                        buildDeepSearchHighlightedText(line.text.ifEmpty { " " }, query, highlightColor, highlightBg)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (line.isMatchLine) Modifier.background(Notee.colors.accent.copy(alpha = 0.11f))
                                else Modifier
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = line.lineNumber.toString(),
                            color = Notee.colors.textMuted.copy(alpha = 0.7f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.width(24.dp),
                        )
                        Text(
                            text = annotatedLine,
                            color = Notee.colors.text,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    shortcut: String? = null,
    onClick: () -> Unit,
) {
    val chipBg = if (Notee.colors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(chipBg, RoundedCornerShape(6.dp))
            .border(1.dp, Notee.colors.cardBorder, RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = Notee.colors.text,
            fontSize = 11.5.sp,
            maxLines = 1,
        )
        if (shortcut != null) {
            Text(
                text = shortcut,
                color = Notee.colors.textMuted,
                fontSize = 10.5.sp,
            )
        }
    }
}

@Composable
private fun LockedContainersNotice(lockedCount: Int) {
    val label = if (lockedCount == 1) {
        stringResource(Res.string.top_bar_search_locked_one)
    } else {
        stringResource(Res.string.top_bar_search_locked_many, lockedCount)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.Lock,
            contentDescription = null,
            modifier = Modifier.size(11.dp),
            tint = Notee.colors.textMuted,
        )
        Text(
            text = label,
            color = Notee.colors.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickActionRow(
    label: String,
    icon: ImageVector,
    shortcut: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = Notee.colors.icon,
        )
        Text(
            text = label,
            color = Notee.colors.text,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        if (shortcut != null) {
            Text(
                text = shortcut,
                color = Notee.colors.textMuted,
                fontSize = 11.sp,
            )
        }
    }
}
