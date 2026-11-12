package com.melanoxy.noteelus.ui.components.items.noteeDialogBox

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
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
    val onConfirmation: suspend () -> Unit = {},
    val additionalButtonTextResourceId:StringResource? = null,
    val onAdditionalButtonClicked: suspend () -> Unit = {},
    val additionalContent: (@Composable () -> Unit)? = null,
)