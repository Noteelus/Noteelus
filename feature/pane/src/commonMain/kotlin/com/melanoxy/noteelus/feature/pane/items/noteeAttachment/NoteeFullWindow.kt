package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.Composable

// A layer over the whole window, a phone's whole screen, for the large view: no scrim of the
// platform's (the content draws its own) and no animation, so that it is gone in the frame it closes.
// Back closes it. It is part of the composition that shows it: taken out with it, as at the app lock.
// On a phone it is a window of its own, kept secure as the app's is
@Composable
internal expect fun NoteeFullWindow(
    onClose: () -> Unit,
    isFullScreen: Boolean = false,
    preferredOrientation: MediaFullScreenOrientation = MediaFullScreenOrientation.Unspecified,
    keepScreenOn: Boolean = false,
    content: @Composable () -> Unit,
)
