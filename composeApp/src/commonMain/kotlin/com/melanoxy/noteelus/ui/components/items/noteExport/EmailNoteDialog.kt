package com.melanoxy.noteelus.ui.components.items.noteExport

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.melanoxy.noteelus.ui.components.EmailNoteAttachmentItem
import com.melanoxy.noteelus.ui.components.EmailNoteDialogState
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Mail
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_large_close
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.email_dialog_attachment_missing
import com.melanoxy.noteelus.core.resources.email_dialog_attachment_online
import com.melanoxy.noteelus.core.resources.email_dialog_confirm
import com.melanoxy.noteelus.core.resources.email_dialog_encrypted_warning
import com.melanoxy.noteelus.core.resources.email_dialog_include_attachments
import com.melanoxy.noteelus.core.resources.email_dialog_include_body
import com.melanoxy.noteelus.core.resources.email_dialog_include_body_hint
import com.melanoxy.noteelus.core.resources.email_dialog_include_pdf
import com.melanoxy.noteelus.core.resources.email_dialog_large_warning
import com.melanoxy.noteelus.core.resources.email_dialog_nothing_selected
import com.melanoxy.noteelus.core.resources.email_dialog_preparing
import com.melanoxy.noteelus.core.resources.email_dialog_subject_label
import com.melanoxy.noteelus.core.resources.email_dialog_subject_placeholder
import com.melanoxy.noteelus.core.resources.email_dialog_title
import com.melanoxy.noteelus.core.resources.email_dialog_total_size
import com.melanoxy.noteelus.core.resources.gallery_library_clear
import com.melanoxy.noteelus.core.resources.menu_text_select_all
import org.jetbrains.compose.resources.stringResource

private const val EMAIL_LARGE_ATTACHMENTS_THRESHOLD_BYTES = 20L * 1024L * 1024L
private val EmailDialogCornerRadius = 12.dp
private val EmailButtonCornerRadius = 8.dp

@Composable
fun EmailNoteDialog(
    state: EmailNoteDialogState,
    onSubjectChange: (String) -> Unit,
    onIncludeBodyChange: (Boolean) -> Unit,
    onIncludePdfChange: (Boolean) -> Unit,
    onToggleAttachment: (String) -> Unit,
    onSetAllAttachmentsSelected: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val windowWidth = with(density) { containerSize.width.toDp() }
    val windowHeight = with(density) { containerSize.height.toDp() }
    val dialogWidth = min(windowWidth * 0.94f, 480.dp)
    val dialogMaxHeight = min(windowHeight * 0.88f, 680.dp)

    Dialog(
        onDismissRequest = { if (!state.isPreparing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            EmailNoteDialogCard(
                state = state,
                modifier = Modifier
                    .width(dialogWidth)
                    .heightIn(max = dialogMaxHeight),
                onSubjectChange = onSubjectChange,
                onIncludeBodyChange = onIncludeBodyChange,
                onIncludePdfChange = onIncludePdfChange,
                onToggleAttachment = onToggleAttachment,
                onSetAllAttachmentsSelected = onSetAllAttachmentsSelected,
                onConfirm = onConfirm,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
internal fun EmailNoteDialogCard(
    state: EmailNoteDialogState,
    onSubjectChange: (String) -> Unit,
    onIncludeBodyChange: (Boolean) -> Unit,
    onIncludePdfChange: (Boolean) -> Unit,
    onToggleAttachment: (String) -> Unit,
    onSetAllAttachmentsSelected: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectableAttachments = state.attachments.filter { it.isSelectable }
    val selectedAttachments = selectableAttachments.filter { it.isSelected }
    val totalSelectedBytes = selectedAttachments.sumOf { it.sizeBytes ?: 0L }
    val hasSelection = state.includeBody || state.includePdf || selectedAttachments.isNotEmpty()
    val allSelected = selectableAttachments.isNotEmpty() && selectableAttachments.all { it.isSelected }
    val shape = RoundedCornerShape(EmailDialogCornerRadius)

    Column(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.dialogBg)
            .border(1.dp, Notee.colors.border, shape),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = ActionbarIconPack.Mail,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(Res.string.email_dialog_title),
                style = NoteeStyle().copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(if (!state.isPreparing) PointerIcon.Hand else PointerIcon.Default)
                    .clickable(
                        enabled = !state.isPreparing,
                        role = Role.Button,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.composition_large_close),
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)

        // Body
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .background(Notee.colors.windowBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.isEncryptedNote) {
                EmailNoticeBanner(
                    text = stringResource(Res.string.email_dialog_encrypted_warning),
                    isWarning = true,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.email_dialog_subject_label),
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.textMuted,
                    ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Notee.colors.dialogBg)
                        .border(1.dp, Notee.colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    if (state.subject.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.email_dialog_subject_placeholder),
                            style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                        )
                    }
                    BasicTextField(
                        value = state.subject,
                        onValueChange = onSubjectChange,
                        singleLine = true,
                        enabled = !state.isPreparing,
                        textStyle = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            SettingsCard(
                {
                    SettingsSwitchRow(
                        label = stringResource(Res.string.email_dialog_include_body),
                        description = stringResource(Res.string.email_dialog_include_body_hint),
                        checked = state.includeBody,
                        onCheckedChange = { if (!state.isPreparing) onIncludeBodyChange(it) },
                    )
                },
                {
                    SettingsSwitchRow(
                        label = stringResource(Res.string.email_dialog_include_pdf),
                        checked = state.includePdf,
                        onCheckedChange = { if (!state.isPreparing) onIncludePdfChange(it) },
                    )
                },
            )

            if (state.attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            SettingsSectionHeader(stringResource(Res.string.email_dialog_include_attachments))
                        }
                        if (selectableAttachments.isNotEmpty()) {
                            SettingsAction(
                                text = stringResource(
                                    if (allSelected) Res.string.gallery_library_clear else Res.string.menu_text_select_all
                                ),
                                onClick = {
                                    if (!state.isPreparing) onSetAllAttachmentsSelected(!allSelected)
                                },
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Notee.colors.dialogBg)
                            .border(1.dp, Notee.colors.border, RoundedCornerShape(10.dp)),
                    ) {
                        state.attachments.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
                            }
                            EmailAttachmentRow(
                                item = item,
                                enabled = item.isSelectable && !state.isPreparing,
                                onToggle = { onToggleAttachment(item.storedName) },
                            )
                        }
                    }

                    if (selectedAttachments.isNotEmpty() && totalSelectedBytes > 0L) {
                        Text(
                            text = stringResource(Res.string.email_dialog_total_size, driveSizeText(totalSelectedBytes)),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    if (totalSelectedBytes > EMAIL_LARGE_ATTACHMENTS_THRESHOLD_BYTES) {
                        EmailNoticeBanner(
                            text = stringResource(Res.string.email_dialog_large_warning),
                            isWarning = true,
                        )
                    }
                }
            }

            if (!hasSelection) {
                Text(
                    text = stringResource(Res.string.email_dialog_nothing_selected),
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.error),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)

        // Footer
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Notee.colors.headerBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !state.isPreparing,
                modifier = Modifier
                    .heightIn(min = ButtonDefaults.MinHeight)
                    .pointerHoverIcon(if (!state.isPreparing) PointerIcon.Hand else PointerIcon.Default),
                shape = RoundedCornerShape(EmailButtonCornerRadius),
                border = BorderStroke(1.dp, Notee.colors.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Notee.colors.dialogBg,
                    contentColor = Notee.colors.text,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Text(
                    text = stringResource(Res.string.dialog_box_dismiss_button),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
            }

            val canConfirm = hasSelection && !state.isPreparing
            val disabledBg = if (Notee.colors.isDark) Notee.colors.border else Notee.colors.text.copy(alpha = 0.09f)
            val disabledFg = if (Notee.colors.isDark) Notee.colors.textMuted.copy(alpha = 0.78f) else Notee.colors.textMuted
            Button(
                onClick = onConfirm,
                enabled = canConfirm,
                modifier = Modifier
                    .heightIn(min = ButtonDefaults.MinHeight)
                    .pointerHoverIcon(if (canConfirm) PointerIcon.Hand else PointerIcon.Default),
                shape = RoundedCornerShape(EmailButtonCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Notee.colors.accent,
                    contentColor = Notee.colors.onAccent,
                    disabledContainerColor = disabledBg,
                    disabledContentColor = disabledFg,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            ) {
                if (state.isPreparing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = disabledFg,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(
                        if (state.isPreparing) Res.string.email_dialog_preparing else Res.string.email_dialog_confirm
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canConfirm) Notee.colors.onAccent else disabledFg,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EmailAttachmentRow(
    item: EmailNoteAttachmentItem,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.isSelected && item.isSelectable,
            onCheckedChange = if (enabled) { _ -> onToggle() } else null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = Notee.colors.accent,
                checkmarkColor = Notee.colors.onAccent,
                uncheckedColor = Notee.colors.textMuted,
            ),
            modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = item.displayName,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                color = if (item.isSelectable) Notee.colors.text else Notee.colors.textMuted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        val badgeText = when {
            !item.isSelectable -> stringResource(Res.string.email_dialog_attachment_missing)
            item.isOnlineOnly && item.sizeBytes != null ->
                "${stringResource(Res.string.email_dialog_attachment_online)} · ${driveSizeText(item.sizeBytes)}"
            item.isOnlineOnly -> stringResource(Res.string.email_dialog_attachment_online)
            item.sizeBytes != null -> driveSizeText(item.sizeBytes)
            else -> ""
        }
        if (badgeText.isNotEmpty()) {
            Text(
                text = badgeText,
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EmailNoticeBanner(
    text: String,
    isWarning: Boolean,
) {
    val warningColor = if (Notee.colors.isDark) Color(0xFFF59E0B) else Color(0xFFB45309)
    val bg = if (isWarning) warningColor.copy(alpha = 0.12f) else Notee.colors.insetBg
    val fg = if (isWarning) warningColor else Notee.colors.textMuted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.AlertTriangle,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
            modifier = Modifier.weight(1f),
        )
    }
}
