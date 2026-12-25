package com.melanoxy.noteelus.core.platform

import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuComponent
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession

actual fun wrapTextContextMenuComponent(
    component: TextContextMenuComponent,
    wrapOnClick: (original: TextContextMenuSession.() -> Unit) -> (TextContextMenuSession.() -> Unit),
): TextContextMenuComponent {
    if (component !is TextContextMenuItem) return component
    return TextContextMenuItem(
        key = component.key,
        label = component.label,
        leadingIcon = component.leadingIcon,
        onClick = wrapOnClick(component.onClick),
    )
}

actual fun TextContextMenuBuilderScope.addNoteeTextContextMenuItem(
    key: Any,
    label: String,
    onClick: TextContextMenuSession.() -> Unit,
) {
    item(key = key, label = label, onClick = onClick)
}
