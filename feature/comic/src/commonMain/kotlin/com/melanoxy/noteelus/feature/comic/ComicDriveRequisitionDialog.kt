package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_drive_available_label
import com.melanoxy.noteelus.core.resources.comic_drive_cancel_request
import com.melanoxy.noteelus.core.resources.comic_drive_dialog_not_signed_in
import com.melanoxy.noteelus.core.resources.comic_drive_dialog_subtitle_none
import com.melanoxy.noteelus.core.resources.comic_drive_dialog_subtitle_requested
import com.melanoxy.noteelus.core.resources.comic_drive_dialog_subtitle_uploading
import com.melanoxy.noteelus.core.resources.comic_drive_manage_sources
import com.melanoxy.noteelus.core.resources.comic_drive_request_action
import com.melanoxy.noteelus.core.resources.comic_drive_uploading_label
import com.melanoxy.noteelus.core.resources.comic_drive_waiting_disk
import org.jetbrains.compose.resources.stringResource

/**
 * Formats byte counts cleanly for comic cloud-backing status displays.
 */
internal fun formatComicByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 Mo"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        val gb = mb / 1024.0
        val rounded = (gb * 10.0).toInt() / 10.0
        "$rounded Go"
    } else if (mb >= 10.0) {
        "${mb.toInt()} Mo"
    } else {
        val rounded = (mb * 10.0).toInt() / 10.0
        "$rounded Mo"
    }
}

@Composable
internal fun ComicDriveRequisitionDialog(
    item: ComicLibraryItem,
    isDriveSignedIn: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onRequestDriveBacking: (Boolean) -> Unit,
    onManageSources: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    val canRequestPortable = isDriveSignedIn && item.storedName.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)
    val state = item.driveBackingState
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ComicCoverArtBox(
                    item = item,
                    loadCover = loadCover,
                    widthPx = 180,
                    showFallbackTitle = false,
                    cornerRadius = 6.dp,
                    isOffline = item.isOfflineUnavailable,
                    modifier = Modifier.width(62.dp).aspectRatio(2f / 3f),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = cleanComicDisplayTitle(item.effectiveTitle),
                        color = colors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    )
                    val metaLine = buildList {
                        item.effectiveSeries?.takeIf { it.isNotBlank() }?.let(::add)
                        item.effectiveIssueNumber?.takeIf { it.isNotBlank() }?.let { add("#$it") }
                    }.joinToString(" · ")
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 12.sp),
                        )
                    }
                    val sizeLine = buildList {
                        add(item.format.badgeLabel)
                        item.sizeBytes?.takeIf { it > 0L }?.let { add(formatComicByteSize(it)) }
                    }.joinToString(" · ")
                    Text(
                        text = sizeLine,
                        color = colors.textMuted,
                        maxLines = 1,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                    )
                }
            }

            if (canRequestPortable) {
                when (state) {
                    ComicDriveBackingState.REQUESTED -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                                .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Cloud,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(Res.string.comic_drive_waiting_disk),
                                color = colors.accent,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                        Text(
                            text = stringResource(Res.string.comic_drive_dialog_subtitle_requested),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        )
                    }
                    ComicDriveBackingState.UPLOADING -> {
                        val frac = (item.driveUploadProgress ?: 0f).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(Res.string.comic_drive_uploading_label),
                                color = colors.accent,
                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                            LinearProgressIndicator(
                                progress = { frac },
                                color = colors.accent,
                                trackColor = colors.cardBorder,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = stringResource(Res.string.comic_drive_dialog_subtitle_uploading),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 12.sp, lineHeight = 17.sp),
                            )
                        }
                    }
                    ComicDriveBackingState.AVAILABLE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Cloud,
                                contentDescription = null,
                                tint = readGreen,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(Res.string.comic_drive_available_label),
                                color = readGreen,
                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    ComicDriveBackingState.NONE -> {
                        Text(
                            text = stringResource(Res.string.comic_drive_dialog_subtitle_none),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(Res.string.comic_drive_dialog_not_signed_in),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                )
            }

            HorizontalDivider(color = colors.dividerSoft)

            val hasPrimaryAction = canRequestPortable && (
                state == ComicDriveBackingState.NONE ||
                    state == ComicDriveBackingState.REQUESTED ||
                    state == ComicDriveBackingState.UPLOADING
                )
            val fontScale = LocalDensity.current.fontScale
            val footerTextStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val primaryTextStyle = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

            val manageSourcesButton: @Composable () -> Unit = {
                TextButton(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    onClick = {
                        onDismiss()
                        onManageSources()
                    },
                ) {
                    Text(
                        text = stringResource(Res.string.comic_drive_manage_sources),
                        color = colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = footerTextStyle,
                    )
                }
            }

            val cancelButton: @Composable () -> Unit = {
                TextButton(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    onClick = onDismiss,
                ) {
                    Text(
                        text = stringResource(Res.string.comic_crop_cancel),
                        color = colors.text,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = footerTextStyle,
                    )
                }
            }

            val primaryButton: @Composable (Modifier) -> Unit = { btnModifier ->
                if (canRequestPortable) {
                    when (state) {
                        ComicDriveBackingState.NONE -> {
                            Button(
                                modifier = btnModifier,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                onClick = {
                                    onRequestDriveBacking(true)
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                ),
                                shape = RoundedCornerShape(CornerShapeInSize),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(Res.string.comic_drive_request_action),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = primaryTextStyle,
                                )
                            }
                        }
                        ComicDriveBackingState.REQUESTED, ComicDriveBackingState.UPLOADING -> {
                            OutlinedButton(
                                modifier = btnModifier,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                onClick = {
                                    onRequestDriveBacking(false)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(CornerShapeInSize),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_drive_cancel_request),
                                    color = colors.error,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = primaryTextStyle,
                                )
                            }
                        }
                        ComicDriveBackingState.AVAILABLE -> Unit
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSingleRow = !hasPrimaryAction || maxWidth >= (430f * fontScale).dp
                if (useSingleRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        manageSourcesButton()
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            cancelButton()
                            if (hasPrimaryAction) {
                                primaryButton(Modifier)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (hasPrimaryAction) {
                            primaryButton(Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            manageSourcesButton()
                            cancelButton()
                        }
                    }
                }
            }
        }
    }
}
