package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// A layer of the window itself, over everything it shows
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun NoteeFullWindow(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            usePlatformInsets = false,
            scrimColor = Color.Transparent,
            animateTransition = false,
        ),
        content = content,
    )
}
