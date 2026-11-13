package com.melanoxy.noteelus.ui.components.items.vault

import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOpen
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.copy_out_text
import noteelus.composeapp.generated.resources.copy_out_title
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_text_as_it_is
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.move_out_button
import noteelus.composeapp.generated.resources.move_out_some
import noteelus.composeapp.generated.resources.move_out_text
import noteelus.composeapp.generated.resources.move_out_title
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

// The questions at the border (docs/design/encrypted-containers.md, §5), asked before notes leave an
// encrypted container for a plain place. Lot K4 asks them: until then the border is closed (K2's
// « Les notes n'entrent pas encore dans un conteneur chiffré et n'en sortent pas »), and a question
// put before that refusal would ask for nothing

// « Sortir de « Coffre » ? » with how many notes leave the encryption: all those moved, or some of
// the rows selected (« 2 des 5 notes sortent de « Coffre » »)
suspend fun moveOutQuestion(containerName: String, leaving: Int, moved: Int, onMove: suspend () -> Unit): NoteeDialogBoxStateItem {
    val text = if (leaving == moved) getPluralString(Res.plurals.move_out_text, leaving, leaving)
    else getString(Res.string.move_out_some, leaving, moved, containerName)
    return NoteeDialogBoxStateItem(
        topCenterImageVector = ActionbarIconPack.LockOpen,
        dialogTitleResourceId = Res.string.move_out_title,
        dialogTitleArgument = containerName,
        dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
        dialogTextArgument = text,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        confirmTextResourceId = Res.string.move_out_button,
        onConfirmation = onMove,
    )
}

// « Copier hors de « Coffre » ? »: the copies will not be encrypted, the originals stay
fun copyOutQuestion(containerName: String, onCopy: suspend () -> Unit): NoteeDialogBoxStateItem = NoteeDialogBoxStateItem(
    topCenterImageVector = ActionbarIconPack.LockOpen,
    dialogTitleResourceId = Res.string.copy_out_title,
    dialogTitleArgument = containerName,
    dialogTextResourceId = Res.string.copy_out_text,
    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
    confirmTextResourceId = Res.string.explorer_tool_copy,
    onConfirmation = onCopy,
)
