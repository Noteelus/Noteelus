package com.melanoxy.noteelus.ui.components.items.noteLinkPicker

import androidx.compose.animation.animateColorAsState
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import noteelus.composeapp.generated.resources.trash_locked_line
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.ui.components.fileTree.matchesExplorerQuery
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.NoteeOutlinedTextField
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.noteIconTint
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.note_link_picker_none
import noteelus.composeapp.generated.resources.note_link_picker_search
import org.jetbrains.compose.resources.stringResource

// A note « Lier une note » can link to: its folder, as the explorer names it, and its title
data class NoteLinkChoice(
    val noteId: Long,
    val uuid: String,
    val title: String,
    val folder: String,
    val icon: String? = null,
    val iconColor: String? = null,
)

// Every live note but the one the link goes into, in the explorer's order, each with where it is:
// « <conteneur> / <dossier> », or the container's name alone for a note directly in it. Nothing of a
// locked encrypted container, whose rows the tree should not hold anyway
fun noteLinkChoicesOf(tree: NotesTree, openNoteId: Long?): List<NoteLinkChoice> {
    fun choices(notes: List<NoteEntity>, where: String) = notes.filter { it.id != openNoteId }
        .map { NoteLinkChoice(noteId = it.id, uuid = it.uuid, title = it.title, folder = where, icon = it.icon, iconColor = it.iconColor) }
    return tree.containers.filter { !it.isLocked }.flatMap { branch ->
        branch.folders.flatMap { choices(it.notes, "${branch.container.name} / ${it.folder.name}") } +
            choices(branch.notes, branch.container.name)
    } + tree.folders.flatMap { choices(it.notes, it.folder.name) }
}

fun noteLinkChoicesOf(spacesTree: SpacesTree, openNoteId: Long?): List<NoteLinkChoice> {
    if (spacesTree.spaces.size < 2) {
        return spacesTree.activeBranch()?.let { noteLinkChoicesOf(it.tree, openNoteId) } ?: emptyList()
    }
    val active = spacesTree.activeBranch()
    val others = spacesTree.spaces.filter { it.space.id != active?.space?.id }
    val ordered = listOfNotNull(active) + others
    return ordered.flatMap { branch ->
        val base = noteLinkChoicesOf(branch.tree, openNoteId)
        if (branch.space.id == active?.space?.id) base
        else base.map { it.copy(folder = "${branch.space.name} · ${it.folder}") }
    }
}

// Whether a note's title holds what is searched, case and accents ignored, as the explorer's search:
// « ete » finds « Été ». The picker and the notes offered while a ::note line is typed match alike
fun noteLinkMatches(title: String, query: String): Boolean = query.isBlank() || matchesExplorerQuery(title, query.trim())

// What the picker shows and keeps while it is open: the search typed, and the note picked. With
// none picked, the first note shown is the one the confirm button links
// lockedContainers: the encrypted containers that are locked, each a row of its own that asks for
// its password (onUnlock): nothing of their notes is in the choices
class NoteLinkPickerState(
    val choices: List<NoteLinkChoice>,
    val lockedContainers: List<ContainerEntity> = emptyList(),
    val onUnlock: (ContainerEntity) -> Unit = {},
) {
    val query = MutableStateFlow("")
    val picked = MutableStateFlow<Long?>(null)

    // The notes whose title holds the search, case and accents ignored, in the explorer's order
    fun shownFor(query: String): List<NoteLinkChoice> =
        query.trim().let { typed -> if (typed.isEmpty()) choices else choices.filter { noteLinkMatches(it.title, typed) } }

    // The note the confirm button links, among those shown
    fun chosen(): NoteLinkChoice? {
        val shown = shownFor(query.value)
        return shown.firstOrNull { it.noteId == picked.value } ?: shown.firstOrNull()
    }
}

// The inside of the « Lier une note » dialog: a search over the titles, then the notes of this
// device under their folders, the one to link lit as in the explorer
@Composable
fun NoteLinkPicker(state: NoteLinkPickerState) {
    val query by state.query.collectAsState()
    val picked by state.picked.collectAsState()
    val shown = remember(query, state) { state.shownFor(query) }
    val chosenId = shown.firstOrNull { it.noteId == picked }?.noteId ?: shown.firstOrNull()?.noteId

    Column(modifier = Modifier.fillMaxWidth()) {
        NoteeOutlinedTextField(textFieldValueMutableStateFlow = state.query, labelResourceId = Res.string.note_link_picker_search)

        // Only its name can match the search, as in the explorer
        val locked = state.lockedContainers.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        if (shown.isEmpty() && locked.isEmpty()) Text(
            modifier = Modifier.padding(top = MediumPadding),
            text = stringResource(Res.string.note_link_picker_none),
            style = NoteeStyle().copy(color = Notee.colors.textFaded, fontSize = SmallTextSize, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal)
        )

        var folder: String? = null
        shown.forEach { choice ->
            if (choice.folder != folder) {
                folder = choice.folder
                Text(
                    modifier = Modifier.padding(start = DefaultPadding, top = MediumPadding, bottom = DefaultPadding),
                    text = choice.folder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(color = Notee.colors.textFaded, fontSize = SmallTextSize)
                )
            }
            NoteLinkRow(choice = choice, isChosen = choice.noteId == chosenId, onPick = { state.picked.value = choice.noteId })
        }
        if (locked.isNotEmpty()) Column(Modifier.padding(top = MediumPadding)) {
            locked.forEach { container -> LockedContainerRow(container) { state.onUnlock(container) } }
        }
    }
}

// A locked container: its padlock in its colour and « Coffre · verrouillé »; a click asks for its
// password, then the picker shows its notes
@Composable
private fun LockedContainerRow(container: ContainerEntity, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val background by animateColorAsState(if (isHovered) Notee.colors.text.copy(alpha = 0.06f).compositeOver(Notee.colors.dialogBg) else Color.Transparent)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(background)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = MediumPadding, vertical = DefaultPadding + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            modifier = Modifier.size(SmallIconSize * 0.8f),
            imageVector = ActionbarIconPack.Lock,
            contentDescription = null,
            tint = containerSwatchOf(container.color),
        )
        Text(
            modifier = Modifier.padding(start = MediumPadding),
            text = stringResource(Res.string.trash_locked_line, container.name),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(color = Notee.colors.textDefault, fontWeight = FontWeight.Normal)
        )
    }
}

@Composable
private fun NoteLinkRow(choice: NoteLinkChoice, isChosen: Boolean, onPick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val background by animateColorAsState(
        when {
            isChosen -> Notee.colors.selectionRowBg
            isHovered -> Notee.colors.text.copy(alpha = 0.06f).compositeOver(Notee.colors.dialogBg)
            else -> Color.Transparent
        }
    )
    // As a row of the explorer, lit or not
    val content = Notee.colors.textDefault

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(background)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = isChosen }
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onPick)
            .padding(horizontal = MediumPadding, vertical = DefaultPadding + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            modifier = Modifier.size(SmallIconSize * 0.8f),
            imageVector = noteIconVector(choice.icon),
            contentDescription = null,
            tint = noteIconTint(choice.iconColor, content),
        )
        Text(
            modifier = Modifier.padding(start = MediumPadding),
            text = choice.title.ifEmpty { stringResource(Res.string.file_name_untitled) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(color = content, fontWeight = FontWeight.Normal)
        )
    }
}
