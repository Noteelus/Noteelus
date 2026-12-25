package com.melanoxy.noteelus.core.platform

import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuComponent
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession

// Wraps a platform text context menu action item (TextContextMenuItem on Android,
// TextContextMenuItemWithComposableLeadingIcon on Skiko targets) so its onClick can run
// synchronous hooks before Copy/Cut or intercept Paste before Compose reads plain text.
expect fun wrapTextContextMenuComponent(
    component: TextContextMenuComponent,
    wrapOnClick: (original: TextContextMenuSession.() -> Unit) -> (TextContextMenuSession.() -> Unit),
): TextContextMenuComponent

// Appends a custom item to the platform text context menu (Android floating toolbar / Skiko dropdown).
expect fun TextContextMenuBuilderScope.addNoteeTextContextMenuItem(
    key: Any,
    label: String,
    onClick: TextContextMenuSession.() -> Unit,
)
