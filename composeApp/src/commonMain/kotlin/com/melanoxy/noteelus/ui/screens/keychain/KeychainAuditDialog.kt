package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.PasswordGenerator
import com.melanoxy.noteelus.data.keychain.entryKindIcon
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.keychain_audit_all_good
import com.melanoxy.noteelus.core.resources.keychain_audit_missing_totp
import com.melanoxy.noteelus.core.resources.keychain_audit_reused
import com.melanoxy.noteelus.core.resources.keychain_audit_summary
import com.melanoxy.noteelus.core.resources.keychain_audit_title
import com.melanoxy.noteelus.core.resources.keychain_audit_weak
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun KeychainAuditDialog(
    records: List<KeychainRecord>,
    onSelectRecord: (KeychainRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    val report = remember(records) { PasswordGenerator.auditEntries(records) }

    NoteeDialogBox(
        topCenterImageVector = KeychainIcons.SecurityAudit,
        dialogTitleResourceId = Res.string.keychain_audit_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = null,
        onConfirmation = {},
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(
                        Res.string.keychain_audit_summary,
                        report.totalCount,
                        report.weakEntries.size,
                        report.reusedGroups.sumOf { it.size },
                    ),
                    style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted),
                )

                if (report.issueCount == 0 && report.missingTotpLogins.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.keychain_audit_all_good),
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF3E9A68),
                        ),
                    )
                }

                if (report.weakEntries.isNotEmpty()) {
                    AuditSectionHeader(
                        title = stringResource(Res.string.keychain_audit_weak, report.weakEntries.size),
                        color = Notee.colors.error,
                    )
                    for (rec in report.weakEntries) {
                        AuditEntryRow(rec) {
                            onSelectRecord(rec)
                            onDismiss()
                        }
                    }
                }

                if (report.reusedGroups.isNotEmpty()) {
                    AuditSectionHeader(
                        title = stringResource(Res.string.keychain_audit_reused, report.reusedGroups.sumOf { it.size }),
                        color = Color(0xFFD9822B),
                    )
                    for (group in report.reusedGroups) {
                        for (rec in group) {
                            AuditEntryRow(rec) {
                                onSelectRecord(rec)
                                onDismiss()
                            }
                        }
                    }
                }

                if (report.missingTotpLogins.isNotEmpty()) {
                    AuditSectionHeader(
                        title = stringResource(Res.string.keychain_audit_missing_totp, report.missingTotpLogins.size),
                        color = Notee.colors.textMuted,
                    )
                    for (rec in report.missingTotpLogins.take(10)) {
                        AuditEntryRow(rec) {
                            onSelectRecord(rec)
                            onDismiss()
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun AuditSectionHeader(title: String, color: Color) {
    Text(
        text = title,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color),
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun AuditEntryRow(
    record: KeychainRecord,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entryKindIcon(record.entry.kind),
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.entry.title,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (record.entry.username.isNotBlank()) {
                Text(
                    text = record.entry.username,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.size(4.dp))
    }
}
