package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.utils.NativeText

sealed class NoteeEvent {

    data class DisplaySnackBar(
        val messageNativeText: NativeText,
        val actionLabelNativeText: String? = null,
        val onActionClicked: (() -> Unit)? = null,
        val onActionDismissed: () -> Unit = {},
        val isWithInfiniteDuration: Boolean = false,
        val isSuccess: Boolean = false,
    ) : NoteeEvent()

    data class DisplayNoteeDialogBox(val noteeDialogBoxStateItem: NoteeDialogBoxStateItem) : NoteeEvent()
}