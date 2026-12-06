package com.melanoxy.noteelus.ui.components.items.noteeDialogBox

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_confirm_button
import org.jetbrains.compose.resources.StringResource

data class NoteeDialogBoxStateItem (
    val topCenterImageVector: ImageVector? = null,
    val dialogTitleResourceId: StringResource? = null,
    val dialogTitleArgument: String? = null, // for a title that names something, as « Supprimer 5 notes ? »
    val dialogTextResourceId: StringResource? = null,
    val dialogTextArgument: String? = null,
    val dismissTextResourceId:StringResource? = null,
    val onDismissRequest: suspend () -> Unit = {},
    val confirmTextResourceId:StringResource = Res.string.dialog_box_confirm_button,
    val isConfirmDestructive: Boolean = false,
    val onConfirmation: suspend () -> Unit = {},
    val additionalButtonTextResourceId:StringResource? = null,
    val onAdditionalButtonClicked: suspend () -> Unit = {},
    val additionalContent: (@Composable () -> Unit)? = null,
    // A dialog that takes files dragged from the Finder or the Explorer, wherever they land on the
    // window: it closes as after a button, and gets the files. While they are over it, the line
    // dropTextResourceId shows in place of the dialog's text. Nothing on a phone, with no such drag
    val onFilesDropped: ((List<PlatformFile>) -> Unit)? = null,
    val dropTextResourceId: StringResource? = null,
    // The additional button leads to a second step of the same flow, as « Utiliser d'anciens
    // fichiers » to its gallery: the dialog it gives takes this one's place at once, with no frame
    // without a dialog between them (null: the dialog closes)
    val additionalStep: (() -> NoteeDialogBoxStateItem?)? = null,
    // Optional second full-width secondary button placed below additionalButtonTextResourceId
    val secondaryAdditionalButtonTextResourceId: StringResource? = null,
    val onSecondaryAdditionalButtonClicked: suspend () -> Unit = {},
    val secondaryAdditionalStep: (() -> NoteeDialogBoxStateItem?)? = null,
    val keepsDialogOpenOnSecondaryAdditional: Boolean = false,
    // A dialog that draws the whole of itself in the host's place, as that gallery. steps.show puts
    // another dialog in its place at once (its first step again on Back), or closes it with null.
    // The host closes it at the app's lock and at any container's lock, as any other
    val wholeContent: (@Composable (steps: NoteeDialogSteps) -> Unit)? = null,
)

// What a dialog that draws itself is given to go on to another dialog, or to close
fun interface NoteeDialogSteps {
    fun show(next: NoteeDialogBoxStateItem?)
}