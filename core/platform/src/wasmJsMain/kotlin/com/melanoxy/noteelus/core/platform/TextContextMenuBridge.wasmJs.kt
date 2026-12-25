package com.melanoxy.noteelus.core.platform

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuComponent
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession

actual fun wrapTextContextMenuComponent(
    component: TextContextMenuComponent,
    wrapOnClick: (original: TextContextMenuSession.() -> Unit) -> (TextContextMenuSession.() -> Unit),
): TextContextMenuComponent = component

@OptIn(ExperimentalFoundationApi::class)
actual fun TextContextMenuBuilderScope.addNoteeTextContextMenuItem(
    key: Any,
    label: String,
    onClick: TextContextMenuSession.() -> Unit,
) {
    item(key = key, label = label, onClick = onClick)
}
