package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.common.NativeText

sealed class NoteeEvent {

    data class DisplaySnackBar(
        val messageNativeText: NativeText,
        val isSuccess: Boolean = false,
    ) : NoteeEvent()

    data class DisplayNoteeDialogBox(val noteeDialogBoxStateItem: NoteeDialogBoxStateItem) : NoteeEvent()
}
