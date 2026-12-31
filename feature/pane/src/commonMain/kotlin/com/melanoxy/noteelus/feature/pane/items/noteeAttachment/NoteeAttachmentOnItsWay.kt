package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonLook
import com.melanoxy.noteelus.core.designsystem.components.iconButtonBackground
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_cancel
import com.melanoxy.noteelus.core.resources.composition_attachment_coming
import com.melanoxy.noteelus.core.resources.composition_attachment_coming_lan
import com.melanoxy.noteelus.core.resources.composition_attachment_failed
import com.melanoxy.noteelus.core.resources.composition_attachment_failed_lan
import com.melanoxy.noteelus.core.resources.composition_attachment_importing
import com.melanoxy.noteelus.core.resources.composition_attachment_not_on_drive
import com.melanoxy.noteelus.core.resources.composition_attachment_retry
import com.melanoxy.noteelus.feature.pane.LocalPaneSelection
import com.melanoxy.noteelus.feature.pane.suppressPaneBlockClick
import org.jetbrains.compose.resources.stringResource

// A file of the note that Drive is bringing, or failed to bring: a quiet panel set into the pane
// as a file chip is, its icon breathing while the file comes, and Réessayer once it failed. The
// breath is read in a layer: the pane composes nothing again while it runs. A file not on Drive
// yet has the same panel at rest: nothing is on its way, it will once Drive has it
@Composable
internal fun NoteeAttachmentOnItsWay(
    label: String,
    failed: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    notOnDriveYet: Boolean = false,
    isLanSpace: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .padding(horizontal = MediumPadding + 4.dp, vertical = MediumPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MediumPadding + 4.dp),
    ) {
        if (failed) {
            Icon(ActionbarIconPack.AlertTriangle, contentDescription = null, tint = Notee.colors.textMuted, modifier = Modifier.size(18.dp))
        } else if (notOnDriveYet) {
            Icon(
                ActionbarIconPack.Download, contentDescription = null, tint = Notee.colors.textMuted,
                modifier = Modifier.size(18.dp).graphicsLayer { alpha = RestingAlpha },
            )
        } else {
            val breath = rememberInfiniteTransition()
            val alpha = breath.animateFloat(
                initialValue = RestingAlpha, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
            )
            Icon(
                ActionbarIconPack.Download, contentDescription = null, tint = Notee.colors.textMuted,
                modifier = Modifier.size(18.dp).graphicsLayer { this.alpha = alpha.value },
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = Notee.colors.text,
                style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    when {
                        failed && isLanSpace -> Res.string.composition_attachment_failed_lan
                        failed -> Res.string.composition_attachment_failed
                        notOnDriveYet -> Res.string.composition_attachment_not_on_drive
                        isLanSpace -> Res.string.composition_attachment_coming_lan
                        else -> Res.string.composition_attachment_coming
                    }
                ),
                color = Notee.colors.textMuted,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
            )
        }
        if (failed) {
            NoteeAttachmentPanelButton(
                text = stringResource(Res.string.composition_attachment_retry),
                color = Notee.colors.accent,
                onClick = onRetry,
            )
        }
    }
}

// The breath's low point, and the icon of a file that waits for Drive
private const val RestingAlpha = 0.35f

@Composable
internal fun NoteeImportingAttachment(
    label: String,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .padding(horizontal = MediumPadding + 4.dp, vertical = MediumPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MediumPadding + 4.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = Notee.colors.accent,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = Notee.colors.text,
                style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(Res.string.composition_attachment_importing),
                color = Notee.colors.textMuted,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
            )
        }
        if (onCancel != null) {
            NoteeAttachmentPanelButton(
                text = stringResource(Res.string.composition_attachment_cancel),
                color = Notee.colors.textMuted,
                onClick = onCancel,
            )
        }
    }
}

// A small text button with the icon buttons' look: lit under the pointer, more while pressed
@Composable
private fun NoteeAttachmentPanelButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val paneSelection = LocalPaneSelection.current
    Text(
        text = text,
        color = color,
        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.SemiBold),
        modifier = Modifier
            .suppressPaneBlockClick(paneSelection)
            .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
            .background(iconButtonBackground(interactionSource))
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = MediumPadding, vertical = 4.dp),
    )
}
