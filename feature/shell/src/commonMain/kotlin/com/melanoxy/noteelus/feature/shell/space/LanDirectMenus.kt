package com.melanoxy.noteelus.feature.shell.space

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.data.lan.LanDirectOutgoingFile
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lan_send_menu
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Shared context-menu submenu listing currently discovered LAN peers.
 * Returns null when [lanPeers] is empty so offline menus remain untouched.
 */
@Composable
fun lanSendToPeerSubMenu(
    lanPeers: List<LanPeer>,
    labelRes: StringResource = Res.string.lan_send_menu,
    onSelectPeer: (LanPeer) -> Unit,
): NoteeMenuEntry.SubMenu? {
    if (lanPeers.isEmpty()) return null
    return NoteeMenuEntry.SubMenu(
        label = stringResource(labelRes),
        icon = ActionbarIconPack.LanWifi,
        entries = lanPeers.map { peer ->
            NoteeMenuEntry.Action(
                label = peer.deviceName,
                icon = ActionbarIconPack.LanWifi,
                onClick = { onSelectPeer(peer) },
            )
        },
    )
}

/**
 * Triggers [onPress] on a secondary (right-click) pointer press when [enabled].
 */
fun Modifier.onLanSecondaryPress(
    enabled: Boolean,
    key: Any? = Unit,
    onPress: () -> Unit,
): Modifier = if (!enabled) this else this.pointerInput(key, true) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.buttons.isSecondaryPressed && event.changes.any { it.changedToDown() }) {
                event.changes.forEach { it.consume() }
                onPress()
            }
        }
    }
}

/**
 * Opens the system multi-file picker for files of any type.
 */
suspend fun pickDiskFiles(filePicker: FilePicker? = null): List<PlatformFile> =
    if (filePicker != null) {
        filePicker.pickFiles(emptyList())
    } else {
        FileKit.pickFile(
            type = PickerType.File(emptyList()),
            mode = PickerMode.Multiple(),
        ) ?: emptyList()
    }

/**
 * Opens the system multi-file picker and maps selected files to [LanDirectOutgoingFile].
 */
suspend fun pickDiskFilesForLanSend(filePicker: FilePicker? = null): List<LanDirectOutgoingFile> =
    pickDiskFiles(filePicker).map { file ->
        LanDirectOutgoingFile(displayName = file.name) { file.openRandomAccess() }
    }
