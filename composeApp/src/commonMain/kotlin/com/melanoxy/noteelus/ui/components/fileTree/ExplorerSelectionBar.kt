package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.explorer.ContainerElement
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.FolderElement
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.feature.shell.explorer.allRows
import com.melanoxy.noteelus.feature.shell.explorer.canTakeAll
import com.melanoxy.noteelus.feature.shell.explorer.explorerElementsOf
import com.melanoxy.noteelus.feature.shell.explorer.explorerRowsCount
import com.melanoxy.noteelus.feature.shell.explorer.selectedRowsOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeBarButton
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeBarCard
import com.melanoxy.noteelus.core.designsystem.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuLook
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Box
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.explorer_selection_move
import com.melanoxy.noteelus.core.resources.explorer_selection_move_to_root
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import org.jetbrains.compose.resources.stringResource

// The selection follows the rows: a row deleted leaves it, and so do the rows of a folder or a
// container the user closes. A row that moves keeps its key, and stays selected
@Composable
fun ExplorerSelectionPruning(tree: Tree<ExplorerElement>, actionBarUiState: ActionBarUiState) {
    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
    val notesTree = remember(spacesTree) { spacesTree.activeBranch()?.tree ?: NotesTree() }
    val setSelection = { keys: Set<String> -> actionBarUiState.onActionClick(ActionBarAction.SetExplorerSelection(keys)) }
    LaunchedEffect(notesTree) {
        val keys = actionBarUiState.explorerSelectionStateFlow.value
        if (keys.isEmpty()) return@LaunchedEffect
        val kept = keys intersect explorerElementsOf(notesTree).allRows().map { it.key }.toSet()
        if (kept != keys) setSelection(kept)
    }
    LaunchedEffect(tree) {
        var open = emptyMap<String, ExplorerElement>()
        snapshotFlow {
            tree.nodes.filterIsInstance<BranchNode<ExplorerElement>>().filter { it.isExpanded }.associate { it.content.key to it.content }
        }.collect { now ->
            val closed = open.filterKeys { it !in now }.values
            open = now
            val keys = actionBarUiState.explorerSelectionStateFlow.value
            if (closed.isEmpty() || keys.isEmpty()) return@collect
            val hidden = closed.flatMap { it.children.orEmpty().allRows() }.map { it.key }.toSet()
            if (keys.any { it in hidden }) setSelection(keys - hidden)
        }
    }
}

// The phone's selection mode: a small bar under the explorer's rows with how many are selected,
// Déplacer, Supprimer and Annuler. Back leaves the mode, as Annuler does
@Composable
fun ExplorerSelectionBar(actionBarUiState: ActionBarUiState, modifier: Modifier = Modifier) {
    val onAction = actionBarUiState.onActionClick
    val keys by actionBarUiState.explorerSelectionStateFlow.collectAsState()
    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
    val notesTree = remember(spacesTree) { spacesTree.activeBranch()?.tree ?: NotesTree() }
    val elements = remember(notesTree) { explorerElementsOf(notesTree) }
    val rows = remember(elements, keys) { selectedRowsOf(elements, keys) }
    val leave = { onAction(ActionBarAction.SetExplorerPicking(false)) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = leave)

    var isChoosingThePlace by remember { mutableStateOf(false) }
    val sizes = LocalNoteeMenuSizes.current
    NoteeBarCard(modifier) {
        // In a narrow drawer the count gives way first, never the buttons: « 12 éléments », or « 12 »
        // alone where the words would be cut
        val words = explorerRowsCount(rows)
        var isCut by remember(words) { mutableStateOf(false) }
        Text(
            text = if (isCut) rows.size.toString() else words,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { if (it.hasVisualOverflow && !isCut) isCut = true },
            color = Notee.colors.textMuted,
            style = NoteeStyle().copy(
                fontSize = sizes.labelSize, lineHeight = sizes.labelSize * 1.3f, letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = NoteeMenuLook.EntryPadding)
                .semantics { contentDescription = words },
        )
        Box {
            NoteeBarButton(stringResource(Res.string.explorer_selection_move), isMain = true, isEnabled = rows.isNotEmpty()) {
                isChoosingThePlace = true
            }
            NoteeMenu(
                expanded = isChoosingThePlace,
                onDismissRequest = { isChoosingThePlace = false },
                entries = explorerPlacesFor(rows, elements) { target -> onAction(ActionBarAction.MoveExplorerSelectionInto(target)) },
            )
        }
        NoteeBarButton(stringResource(Res.string.explorer_tool_delete), isMain = false, isEnabled = rows.isNotEmpty()) {
            onAction(ActionBarAction.DeleteExplorerSelectedItem)
        }
        NoteeBarButton(stringResource(Res.string.dialog_box_dismiss_button), isMain = false, isEnabled = true, onClick = leave)
    }
}

// Where Déplacer can take the rows: the root, each container and each folder, in the tree's order,
// a folder in a container named after it. A place that cannot take them all is shown, disabled
@Composable
private fun explorerPlacesFor(
    rows: List<ExplorerElement>,
    elements: List<ExplorerElement>,
    onChoose: (ExplorerElement?) -> Unit,
): List<NoteeMenuEntry> {
    val places = elements.allRows().filter { it !is NoteElement }
    val root = if (rows.isNotEmpty() && rows.all { it is FolderElement }) listOf(
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_selection_move_to_root), ActionbarIconPack.Folder,
            isEnabled = canTakeAll(null, rows), onClick = { onChoose(null) },
        ),
    ) else emptyList()
    return root + places.map { place ->
        NoteeMenuEntry.Action(
            label = place.container?.let { "${it.name} › ${place.name}" } ?: place.name,
            icon = if (place is ContainerElement) ActionbarIconPack.Box else ActionbarIconPack.Folder,
            isEnabled = canTakeAll(place, rows),
            onClick = { onChoose(place) },
        )
    }
}

// Under the rows, its middle under theirs
val ExplorerSelectionBarGap = 8.dp

// What the rows leave under them for the bar: a finger's entry, the card's inset and the gap
val ExplorerSelectionBarRoom = 48.dp + NoteeMenuLook.Inset * 2 + ExplorerSelectionBarGap * 2
