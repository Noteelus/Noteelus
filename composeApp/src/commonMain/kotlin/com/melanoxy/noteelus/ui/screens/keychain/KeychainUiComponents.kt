package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.ClipboardClearStatus
import com.melanoxy.noteelus.data.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.PasswordStrength
import com.melanoxy.noteelus.data.keychain.StrengthTier
import com.melanoxy.noteelus.data.keychain.TotpCode
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.EyeOff
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.keychain_action_autotype
import com.melanoxy.noteelus.core.resources.keychain_action_copy
import com.melanoxy.noteelus.core.resources.keychain_action_hide
import com.melanoxy.noteelus.core.resources.keychain_action_reveal
import com.melanoxy.noteelus.core.resources.keychain_clipboard_clear_in
import com.melanoxy.noteelus.core.resources.keychain_clipboard_copied_no_clear
import com.melanoxy.noteelus.core.resources.keychain_strength_fair
import com.melanoxy.noteelus.core.resources.keychain_strength_good
import com.melanoxy.noteelus.core.resources.keychain_strength_strong
import com.melanoxy.noteelus.core.resources.keychain_strength_weak
import com.melanoxy.noteelus.core.resources.keychain_totp_label
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

internal fun entryKindIcon(kind: KeychainEntryKind): ImageVector = when (kind) {
    KeychainEntryKind.LOGIN -> KeychainIcons.KeychainLogin
    KeychainEntryKind.CARD -> KeychainIcons.KeychainCard
    KeychainEntryKind.SECURE_NOTE -> KeychainIcons.KeychainSecret
}

@Composable
internal fun strengthColor(tier: StrengthTier): Color = when (tier) {
    StrengthTier.WEAK -> Notee.colors.error
    StrengthTier.FAIR -> Color(0xFFD9822B)
    StrengthTier.GOOD -> Color(0xFF4F8CC9)
    StrengthTier.STRONG -> Color(0xFF3E9A68)
}

@Composable
internal fun strengthLabel(tier: StrengthTier): String = stringResource(
    when (tier) {
        StrengthTier.WEAK -> Res.string.keychain_strength_weak
        StrengthTier.FAIR -> Res.string.keychain_strength_fair
        StrengthTier.GOOD -> Res.string.keychain_strength_good
        StrengthTier.STRONG -> Res.string.keychain_strength_strong
    }
)

@Composable
internal fun PasswordStrengthMeter(
    strength: PasswordStrength,
    modifier: Modifier = Modifier,
) {
    val color = strengthColor(strength.tier)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (i in 1..4) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i <= strength.score) color else Notee.colors.borderSoft)
                )
            }
        }
        Text(
            text = strengthLabel(strength.tier),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color),
        )
    }
}

@Composable
internal fun KeychainFieldRow(
    label: String,
    value: String,
    concealed: Boolean = false,
    monospace: Boolean = false,
    onCopy: () -> Unit,
    onAutoType: (() -> Unit)? = null,
    trailingExtra: (@Composable () -> Unit)? = null,
) {
    var isRevealed by remember(value) { mutableStateOf(!concealed) }
    val shownText = if (!concealed || isRevealed) value else "•".repeat(value.length.coerceIn(8, 18))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = shownText,
                style = NoteeStyle().copy(
                    fontSize = 14.sp,
                    fontFamily = if (monospace || (!isRevealed && concealed)) FontFamily.Monospace else FontFamily.Default,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
                maxLines = if (concealed && !isRevealed) 1 else 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailingExtra?.invoke()
        if (concealed) {
            IconButton(
                onClick = { isRevealed = !isRevealed },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (isRevealed) ActionbarIconPack.EyeOff else ActionbarIconPack.Eye,
                    contentDescription = stringResource(
                        if (isRevealed) Res.string.keychain_action_hide else Res.string.keychain_action_reveal
                    ),
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (onAutoType != null) {
            IconButton(
                onClick = onAutoType,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = KeychainIcons.AutoTypeKeyboard,
                    contentDescription = stringResource(Res.string.keychain_action_autotype),
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = KeychainIcons.CopySecret,
                contentDescription = stringResource(Res.string.keychain_action_copy),
                tint = Notee.colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun LiveTotpCard(
    totpInput: String,
    fixedEpochSeconds: Long? = null,
    onCopyCode: (String) -> Unit,
    onAutoTypeCode: ((String) -> Unit)? = null,
) {
    val config = remember(totpInput) { TotpGenerator.parseTotpInput(totpInput) } ?: return
    var nowSec by remember(fixedEpochSeconds) {
        mutableLongStateOf(fixedEpochSeconds ?: Clock.System.now().epochSeconds)
    }
    if (fixedEpochSeconds == null) {
        LaunchedEffect(totpInput) {
            while (true) {
                nowSec = Clock.System.now().epochSeconds
                delay(500L)
            }
        }
    }
    val code: TotpCode = TotpGenerator.generateTotp(config, nowSec) ?: return
    val isExpiring = code.remainingSeconds <= 5
    val ringColor = if (isExpiring) Notee.colors.error else Notee.colors.accent
    val trackColor = Notee.colors.borderSoft

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .border(1.dp, ringColor.copy(alpha = 0.35f), RoundedCornerShape(CornerShapeInSize))
            .clickable { onCopyCode(code.code) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(32.dp)) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * code.progress,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            Text(
                text = "${code.remainingSeconds}",
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isExpiring) ringColor else Notee.colors.textMuted,
                ),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.keychain_totp_label),
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            Text(
                text = code.formatted,
                style = NoteeStyle().copy(
                    fontSize = 20.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (isExpiring) ringColor else Notee.colors.text,
                    letterSpacing = 1.5.sp,
                ),
            )
        }
        if (onAutoTypeCode != null) {
            IconButton(
                onClick = { onAutoTypeCode(code.code) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = KeychainIcons.AutoTypeKeyboard,
                    contentDescription = stringResource(Res.string.keychain_action_autotype),
                    tint = Notee.colors.icon,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        IconButton(
            onClick = { onCopyCode(code.code) },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = KeychainIcons.CopySecret,
                contentDescription = stringResource(Res.string.keychain_action_copy),
                tint = Notee.colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun SecureClipboardBanner(
    status: ClipboardClearStatus?,
    modifier: Modifier = Modifier,
) {
    if (status == null) return
    val text = if (status.totalSeconds > 0) {
        stringResource(Res.string.keychain_clipboard_clear_in, status.label, status.remainingSeconds)
    } else {
        stringResource(Res.string.keychain_clipboard_copied_no_clear, status.label)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Notee.colors.inverseBar)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = KeychainIcons.CopySecret,
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.inverseBarContent),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
