package com.melanoxy.noteelus.feature.shell.space

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.utils.KeepScreenOn
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lan_transfer_cancel
import com.melanoxy.noteelus.core.resources.lan_transfer_receiving
import com.melanoxy.noteelus.core.resources.lan_transfer_sending
import com.melanoxy.noteelus.core.resources.lan_transfer_waiting
import com.melanoxy.noteelus.data.lan.LanDirectProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource

// A small file is there before anyone could read a card about it
private const val CARD_DELAY_MILLIS = 500L

// The files on their way to another device or from it, for as long as they take, over the screens
@Composable
fun LanTransferCards(
    transfersFlow: StateFlow<List<LanDirectProgress>>,
    onCancel: (transferId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transfers by transfersFlow.collectAsState()
    if (transfers.isEmpty()) return
    // A phone that sleeps cuts the transfer
    KeepScreenOn()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        transfers.sortedBy { it.transferId }.forEach { transfer ->
            key(transfer.transferId) {
                var isDue by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(CARD_DELAY_MILLIS)
                    isDue = true
                }
                AnimatedVisibility(visible = isDue, enter = fadeIn(), exit = fadeOut()) {
                    LanTransferCard(transfer) { onCancel(transfer.transferId) }
                }
            }
        }
    }
}

@Composable
private fun LanTransferCard(transfer: LanDirectProgress, onCancel: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val peer = transfer.peerName
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, shape)
            .clip(shape)
            .background(Notee.colors.cardBg)
            .border(0.5.dp, Notee.colors.border, shape)
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(ActionbarIconPack.LanWifi, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = transfer.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val quiet = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted)
                    Text(
                        text = when {
                            transfer.waitingAcceptance -> stringResource(Res.string.lan_transfer_waiting, peer)
                            transfer.isOutgoing -> stringResource(Res.string.lan_transfer_sending, peer)
                            else -> stringResource(Res.string.lan_transfer_receiving, peer)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = quiet,
                        modifier = Modifier.weight(1f),
                    )
                    val total = driveSizeText(transfer.totalBytes)
                    Text(
                        text = if (transfer.waitingAcceptance) total else "${driveSizeText(transfer.bytesTransferred)} / $total",
                        maxLines = 1,
                        softWrap = false,
                        style = quiet,
                    )
                }
            }
            NoteeIconButton(
                icon = NoteeIconPack.X,
                onClick = onCancel,
                label = stringResource(Res.string.lan_transfer_cancel),
                size = 32.dp,
                iconSize = 14.dp,
                tint = Notee.colors.textMuted,
            )
        }
        if (!transfer.waitingAcceptance && transfer.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { (transfer.bytesTransferred.toFloat() / transfer.totalBytes).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp).height(4.dp).clip(CircleShape),
                color = Notee.colors.accent,
                trackColor = Notee.colors.border,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}
