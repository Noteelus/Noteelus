package com.melanoxy.noteelus.ui.components.space

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LanWifi
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lan_send_menu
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
