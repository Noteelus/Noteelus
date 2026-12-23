package com.melanoxy.noteelus.data.keychain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons

fun entryKindIcon(kind: KeychainEntryKind): ImageVector = when (kind) {
    KeychainEntryKind.LOGIN -> KeychainIcons.KeychainLogin
    KeychainEntryKind.CARD -> KeychainIcons.KeychainCard
    KeychainEntryKind.SECURE_NOTE -> KeychainIcons.KeychainSecret
}
