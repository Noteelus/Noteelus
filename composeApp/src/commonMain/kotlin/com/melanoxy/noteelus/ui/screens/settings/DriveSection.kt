package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.CalendarAccountState
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveQuota
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.SecondaryDriveStatus
import com.melanoxy.noteelus.data.drive.TakenOutElsewhere
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import noteelus.composeapp.generated.resources.drive_default_media_storage_desc_large
import noteelus.composeapp.generated.resources.drive_default_media_storage_desc_local
import noteelus.composeapp.generated.resources.drive_default_media_storage_desc_online
import noteelus.composeapp.generated.resources.drive_default_media_storage_title
import noteelus.composeapp.generated.resources.note_storage_local_short
import noteelus.composeapp.generated.resources.note_storage_online_only_large_short
import noteelus.composeapp.generated.resources.note_storage_online_only_short
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ExternalLink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Logout
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Refresh
import noteelus.composeapp.generated.resources.a11y_drive_account_menu
import noteelus.composeapp.generated.resources.drive_account_primary_badge
import noteelus.composeapp.generated.resources.drive_secondary_add
import noteelus.composeapp.generated.resources.drive_secondary_delete_on_drive
import noteelus.composeapp.generated.resources.drive_secondary_delete_on_drive_detail
import noteelus.composeapp.generated.resources.drive_secondary_disconnect
import noteelus.composeapp.generated.resources.drive_secondary_disconnect_message
import noteelus.composeapp.generated.resources.drive_secondary_disconnect_title
import noteelus.composeapp.generated.resources.drive_secondary_keep_on_drive
import noteelus.composeapp.generated.resources.drive_secondary_keep_on_drive_detail
import noteelus.composeapp.generated.resources.drive_spaces_count
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.drive_merge_button
import noteelus.composeapp.generated.resources.drive_quota_noteelus
import noteelus.composeapp.generated.resources.drive_quota_other
import noteelus.composeapp.generated.resources.drive_quota_title
import noteelus.composeapp.generated.resources.drive_quota_used_no_limit
import noteelus.composeapp.generated.resources.drive_quota_used_of_limit
import noteelus.composeapp.generated.resources.drive_size_tb
import noteelus.composeapp.generated.resources.gallery_decimal_separator
import noteelus.composeapp.generated.resources.gallery_size_bytes
import noteelus.composeapp.generated.resources.gallery_size_gb
import noteelus.composeapp.generated.resources.gallery_size_kb
import noteelus.composeapp.generated.resources.gallery_size_mb
import kotlin.math.roundToLong
import noteelus.composeapp.generated.resources.drive_taken_out_button
import noteelus.composeapp.generated.resources.drive_taken_out_description
import noteelus.composeapp.generated.resources.drive_taken_out_title
import noteelus.composeapp.generated.resources.drive_unsealed_button
import noteelus.composeapp.generated.resources.drive_unsealed_description
import noteelus.composeapp.generated.resources.drive_unsealed_title
import org.jetbrains.compose.resources.pluralStringResource
import com.melanoxy.noteelus.data.services.localOffsetAt
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_settings_add_calendar_account
import noteelus.composeapp.generated.resources.agenda_settings_disconnect_calendar
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.drive_conflict_changed_both
import noteelus.composeapp.generated.resources.drive_conflict_choose
import noteelus.composeapp.generated.resources.drive_conflict_choose_for_all
import noteelus.composeapp.generated.resources.drive_conflict_merging_by_hand
import noteelus.composeapp.generated.resources.drive_conflicts_count
import noteelus.composeapp.generated.resources.drive_encrypted_twice_description
import noteelus.composeapp.generated.resources.drive_encrypted_twice_title
import noteelus.composeapp.generated.resources.drive_error_drive
import noteelus.composeapp.generated.resources.drive_error_must_reconnect
import noteelus.composeapp.generated.resources.drive_error_rate_limited
import noteelus.composeapp.generated.resources.drive_error_unexpected
import noteelus.composeapp.generated.resources.drive_not_set_up
import noteelus.composeapp.generated.resources.drive_open_folder
import noteelus.composeapp.generated.resources.drive_reconnect
import noteelus.composeapp.generated.resources.drive_sign_in
import noteelus.composeapp.generated.resources.drive_sign_out
import noteelus.composeapp.generated.resources.drive_sign_out_confirm_message
import noteelus.composeapp.generated.resources.drive_sign_out_confirm_title
import noteelus.composeapp.generated.resources.drive_sign_out_delete_local_detail
import noteelus.composeapp.generated.resources.drive_sign_out_delete_local_title
import noteelus.composeapp.generated.resources.drive_signed_out_description
import noteelus.composeapp.generated.resources.drive_state_off
import noteelus.composeapp.generated.resources.drive_state_offline
import noteelus.composeapp.generated.resources.drive_state_synced
import noteelus.composeapp.generated.resources.drive_state_syncing
import noteelus.composeapp.generated.resources.drive_sync_now
import noteelus.composeapp.generated.resources.drive_title
import noteelus.composeapp.generated.resources.drive_untitled
import noteelus.composeapp.generated.resources.settings_section_google
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.ui.components.fileTree.explorerDateLabel
import kotlin.time.Instant

// Formats an instant in the language's own way, as the explorer's dates are: « 12 nov. 08:36 »
// or « Nov 12, 08:36 », not an ISO date. Also what the Corbeille shows.
internal fun formatDriveDateTime(instant: Instant): String {
    return try {
        explorerDateLabel(instant)
    } catch (_: Throwable) {
        instant.toString()
    }
}

private const val KIB = 1024.0
private const val MIB = KIB * 1024.0
private const val GIB = MIB * 1024.0
private const val TIB = GIB * 1024.0

// Binary units (1024) as Google Drive measures quotas: 15 GiB = « 15 Go », 20 TiB = « 20 To »
@Composable
internal fun driveSizeText(bytes: Long): String {
    val separator = stringResource(Res.string.gallery_decimal_separator)
    fun number(value: Double): String {
        if (value >= 100.0) return value.roundToLong().toString()
        val tenths = (value * 10.0).roundToLong()
        return if (tenths % 10 == 0L) (tenths / 10).toString() else "${tenths / 10}$separator${tenths % 10}"
    }
    return when {
        bytes < 1_024L -> stringResource(Res.string.gallery_size_bytes, bytes.toString())
        bytes < 1_048_576L -> stringResource(Res.string.gallery_size_kb, number(bytes / KIB))
        bytes < 1_073_741_824L -> stringResource(Res.string.gallery_size_mb, number(bytes / MIB))
        bytes < 1_099_511_627_776L -> stringResource(Res.string.gallery_size_gb, number(bytes / GIB))
        else -> stringResource(Res.string.drive_size_tb, number(bytes / TIB))
    }
}

// Compact, frameless storage bar + legend for a connected Drive account.
// Wide panels place legend on the left and total usage on the right on a single line below the bar;
// narrow panels place total usage cleanly above the bar and the two-dot legend below it.
@Composable
private fun DriveQuotaBar(quota: DriveQuota) {
    val limit = quota.limitBytes?.takeIf { it > 0L }
    val otherBytes = (quota.usageBytes - quota.noteelusBytes).coerceAtLeast(0L)
    val isNearFull = limit != null && quota.usageBytes.toDouble() / limit.toDouble() >= 0.9
    val primaryDotColor = if (isNearFull) Notee.colors.error else Notee.colors.accent
    val secondaryBarColor = if (isNearFull) {
        Notee.colors.error.copy(alpha = 0.55f)
    } else {
        Notee.colors.textMuted.copy(alpha = if (Notee.colors.isDark) 0.45f else 0.35f)
    }
    val totalLabel = if (limit != null) {
        stringResource(Res.string.drive_quota_used_of_limit, driveSizeText(quota.usageBytes), driveSizeText(limit))
    } else {
        stringResource(Res.string.drive_quota_used_no_limit, driveSizeText(quota.usageBytes))
    }

    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            if (limit != null) {
                val noteelusFraction = (quota.noteelusBytes.toDouble() / limit.toDouble()).toFloat().coerceIn(0f, 1f)
                val otherFraction = (otherBytes.toDouble() / limit.toDouble()).toFloat().coerceIn(0f, 1f)
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.border.copy(alpha = 0.65f), CircleShape),
                    content = {
                        Box(Modifier.background(primaryDotColor))
                        Box(Modifier.background(secondaryBarColor))
                    },
                ) { segs, barConstraints ->
                    val w = barConstraints.maxWidth
                    val h = 5.dp.roundToPx()
                    val minSeg = 5.dp.roundToPx().coerceAtMost(w)
                    val nW = if (quota.noteelusBytes > 0L) {
                        maxOf(minSeg, (w * noteelusFraction).roundToLong().toInt()).coerceAtMost(w)
                    } else 0
                    val rem = (w - nW).coerceAtLeast(0)
                    val oW = if (otherBytes > 0L) {
                        maxOf(minSeg.coerceAtMost(rem), (w * otherFraction).roundToLong().toInt()).coerceAtMost(rem)
                    } else 0
                    val p0 = segs[0].measure(Constraints.fixed(nW, h))
                    val p1 = segs[1].measure(Constraints.fixed(oW, h))
                    layout(w, h) {
                        if (nW > 0) p0.placeRelative(0, 0)
                        if (oW > 0) p1.placeRelative(nW, 0)
                    }
                }
            } else {
                Spacer(Modifier.height(0.dp))
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                DriveQuotaLegendItem(
                    color = primaryDotColor,
                    label = stringResource(Res.string.drive_quota_noteelus, driveSizeText(quota.noteelusBytes)),
                )
                DriveQuotaLegendItem(
                    color = secondaryBarColor,
                    label = stringResource(Res.string.drive_quota_other, driveSizeText(otherBytes)),
                )
            }
            Text(
                text = totalLabel,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
        },
    ) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bar = measurables[0].measure(Constraints(minWidth = maxW, maxWidth = maxW, minHeight = 0, maxHeight = constraints.maxHeight))
        val total = measurables[2].measure(loose)
        val legend = measurables[1].measure(loose)
        val gap = 5.dp.roundToPx()
        val hSpacer = 10.dp.roundToPx()
        val hasBar = bar.height > 0
        val fitsOneLine = maxW != Constraints.Infinity && legend.width + hSpacer + total.width <= maxW

        if (fitsOneLine) {
            val rowH = maxOf(legend.height, total.height)
            val barOffset = if (hasBar) bar.height + gap else 0
            layout(maxW, barOffset + rowH) {
                if (hasBar) bar.placeRelative(0, 0)
                legend.placeRelative(0, barOffset + (rowH - legend.height) / 2)
                total.placeRelative(maxW - total.width, barOffset + (rowH - total.height) / 2)
            }
        } else {
            val topGap = 4.dp.roundToPx()
            val yBar = total.height + (if (hasBar) topGap else 0)
            val yLegend = yBar + (if (hasBar) bar.height + gap else topGap)
            val width = if (maxW != Constraints.Infinity) maxW else maxOf(bar.width, legend.width, total.width)
            layout(width, yLegend + legend.height) {
                total.placeRelative(0, 0)
                if (hasBar) bar.placeRelative(0, yBar)
                legend.placeRelative(0, yLegend)
            }
        }
    }
}

@Composable
private fun DriveQuotaLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
        )
    }
}

// State text shown under the user's email when signed in.
@Composable
internal fun driveStateText(state: DriveSyncState): String = when (state) {
    is DriveSyncState.Syncing -> stringResource(Res.string.drive_state_syncing)
    is DriveSyncState.Synced -> stringResource(Res.string.drive_state_synced, formatDriveDateTime(state.at))
    is DriveSyncState.Offline -> stringResource(Res.string.drive_state_offline)
    is DriveSyncState.Off -> stringResource(Res.string.drive_state_off)
    is DriveSyncState.Error -> when (state.error) {
        DriveSyncError.MustReconnect -> stringResource(Res.string.drive_error_must_reconnect)
        DriveSyncError.RateLimited -> stringResource(Res.string.drive_error_rate_limited)
        DriveSyncError.Drive -> stringResource(Res.string.drive_error_drive)
        DriveSyncError.Unexpected -> stringResource(Res.string.drive_error_unexpected)
    }
}

// Primary account sign-out confirmation dialog.
// Only signs out this device; defaults to keeping the local workspace intact (`deleteLocalWorkspace = false`),
// with an explicit toggle to wipe local Spaces, notes, encrypted containers, and attachments for this account.
@Composable
private fun PrimarySignOutConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: (deleteLocalWorkspace: Boolean) -> Unit,
) {
    var deleteLocalWorkspace by remember { mutableStateOf(false) }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Logout,
        dialogTitleResourceId = Res.string.drive_sign_out_confirm_title,
        dialogTextResourceId = Res.string.drive_sign_out_confirm_message,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.drive_sign_out,
        isConfirmDestructive = true,
        onConfirmation = { onConfirm(deleteLocalWorkspace) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 440.dp,
        additionalContent = {
            val borderColor = if (deleteLocalWorkspace) Notee.colors.error else Notee.colors.border
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .border(
                        width = if (deleteLocalWorkspace) 1.5.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(8.dp),
                    )
                    .pointerHoverIcon(PointerIcon.Hand)
                    .toggleable(
                        value = deleteLocalWorkspace,
                        role = Role.Switch,
                        onValueChange = { deleteLocalWorkspace = it },
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.drive_sign_out_delete_local_title),
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (deleteLocalWorkspace) Notee.colors.error else Notee.colors.text,
                        ),
                    )
                    Text(
                        text = stringResource(Res.string.drive_sign_out_delete_local_detail),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                }
                Spacer(Modifier.width(10.dp))
                SettingsSwitch(checked = deleteLocalWorkspace)
            }
        },
    )
}

// Minimal, complete visual block for a connected Google Drive account (primary or secondary):
// - Header row: email (+ « Principal » badge when multi-account) on the left, 1-click Sync icon (or « Reconnecter ») + « ••• » menu on the right.
// - Subtitle: space count + sync timestamp/status.
// - Optional compact frameless storage bar + legend when synced.
@Composable
private fun DriveAccountBlock(
    email: String,
    statusText: String,
    spaceCount: Int? = null,
    showPrimaryBadge: Boolean = false,
    mustReconnect: Boolean = false,
    isErrorState: Boolean = mustReconnect,
    onReconnect: () -> Unit = {},
    quota: DriveQuota? = null,
    onSyncNow: (() -> Unit)? = null,
    onOpenFolder: (() -> Unit)? = null,
    onDisconnectCalendar: (() -> Unit)? = null,
    onDisconnect: () -> Unit,
    belowContent: (@Composable () -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val syncLabel = stringResource(Res.string.drive_sync_now)
    val openFolderLabel = stringResource(Res.string.drive_open_folder)
    val disconnectCalendarLabel = stringResource(Res.string.agenda_settings_disconnect_calendar)
    val signOutLabel = stringResource(Res.string.drive_sign_out)

    val menuEntries = buildList<NoteeMenuEntry> {
        if (onSyncNow != null) {
            add(
                NoteeMenuEntry.Action(
                    label = syncLabel,
                    icon = ActionbarIconPack.Refresh,
                    onClick = onSyncNow,
                )
            )
        }
        if (onOpenFolder != null) {
            add(
                NoteeMenuEntry.Action(
                    label = openFolderLabel,
                    icon = ActionbarIconPack.ExternalLink,
                    onClick = onOpenFolder,
                )
            )
        }
        if (isNotEmpty()) {
            add(NoteeMenuEntry.Divider)
        }
        if (onDisconnectCalendar != null) {
            add(
                NoteeMenuEntry.Action(
                    label = disconnectCalendarLabel,
                    icon = ActionbarIconPack.Logout,
                    isDestructive = true,
                    onClick = onDisconnectCalendar,
                )
            )
        }
        add(
            NoteeMenuEntry.Action(
                label = signOutLabel,
                icon = ActionbarIconPack.Logout,
                isDestructive = true,
                onClick = onDisconnect,
            )
        )
    }

    Column(Modifier.fillMaxWidth().padding(top = 9.dp, bottom = if (belowContent != null) 2.dp else 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = email,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
                if (showPrimaryBadge) {
                    Text(
                        text = stringResource(Res.string.drive_account_primary_badge),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                        modifier = Modifier
                            .background(Notee.colors.insetBg, RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.5.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.width(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (mustReconnect) {
                    SettingsAction(
                        text = stringResource(Res.string.drive_reconnect),
                        onClick = onReconnect,
                    )
                } else if (onSyncNow != null) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Refresh,
                        onClick = onSyncNow,
                        tooltip = Res.string.drive_sync_now,
                        size = 22.dp,
                        iconSize = 14.dp,
                        tint = Notee.colors.icon.copy(alpha = 0.72f),
                    )
                }
                Box {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Dots,
                        onClick = { menuOpen = true },
                        tooltip = Res.string.a11y_drive_account_menu,
                        size = 22.dp,
                        iconSize = 14.dp,
                        tint = Notee.colors.icon.copy(alpha = 0.72f),
                    )
                    NoteeMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        entries = menuEntries,
                    )
                }
            }
        }

        val subtitle = if (spaceCount != null) {
            "${pluralStringResource(Res.plurals.drive_spaces_count, spaceCount, spaceCount)} · $statusText"
        } else {
            statusText
        }
        Text(
            text = subtitle,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                color = if (isErrorState) Notee.colors.error else Notee.colors.textMuted,
            ),
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 1.dp),
        )

        if (quota != null) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 12.dp)) {
                DriveQuotaBar(quota)
            }
        }
        belowContent?.invoke()
    }
}

// Compact « + » action button (used for Sign in / Add Google Drive account).
@Composable
private fun DrivePlusActionRow(
    text: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(
                    color = Notee.colors.accent.copy(alpha = if (Notee.colors.isDark) 0.18f else 0.12f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.Plus,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(11.dp),
            )
        }
        Text(
            text = text,
            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
        )
    }
}

// Builds the unified rows of the Google Drive settings card (primary + secondary accounts + conflicts + add account).
fun driveSettingsRows(
    account: DriveAccount,
    state: DriveSyncState,
    conflicts: List<DriveConflict>,
    onSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: (deleteLocalWorkspace: Boolean) -> Unit,
    onOpenConflict: (DriveConflict) -> Unit,
    // The « Noteelus » folder's id once Drive has it; the row opens it in the browser or the Drive app
    folderId: String? = null,
    onOpenFolder: (String) -> Unit = {},
    // The encrypted containers this device keeps out of Drive: another device encrypted them first
    keptOutOfDrive: List<String> = emptyList(),
    // Its « Fusionner… », by the container's name: the merge under the first device's key
    onMerge: ((String) -> Unit)? = null,
    // The encrypted containers open here of which another device took notes out: they wait for the
    // password here (the owner's decision of 14 November), and « Sortir aussi ici… » asks it
    takenOutElsewhere: List<TakenOutElsewhere> = emptyList(),
    onFollowOut: (TakenOutElsewhere) -> Unit = {},
    onOpenAllConflicts: ((List<DriveConflict>) -> Unit)? = null,
    quota: DriveQuota? = null,
    primarySpaceCount: Int? = null,
    secondaryAccounts: List<SecondaryDriveStatus> = emptyList(),
    onSyncSecondaryNow: (String) -> Unit = {},
    onReconnectSecondary: (String) -> Unit = {},
    onRequestDisconnectSecondary: (SecondaryDriveStatus) -> Unit = {},
    onAddSecondaryAccount: (() -> Unit)? = null,
    defaultMediaStorage: NoteMediaStorage = NoteMediaStorage.ONLINE_ONLY_LARGE,
    onDefaultMediaStorageChange: ((NoteMediaStorage) -> Unit)? = null,
    calendarSettings: AgendaCalendarSettingsState? = null,
): Array<(@Composable () -> Unit)?> {
    val rows = mutableListOf<(@Composable () -> Unit)?>()

    when (account) {
        is DriveAccount.NotSetUp -> {
            rows.add {
                SettingsRow(label = stringResource(Res.string.drive_not_set_up))
            }
        }
        is DriveAccount.SignedOut -> {
            rows.add {
                SettingsRow(
                    label = stringResource(if (calendarSettings != null) Res.string.settings_section_google else Res.string.drive_title),
                    description = stringResource(Res.string.drive_signed_out_description),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onSignIn)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Plus,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(Res.string.drive_sign_in),
                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                            )
                        }
                    },
                )
            }
        }
        is DriveAccount.SignedIn -> {
            // Drive can refuse the sign-in while the account still reads signed in: Reconnecter then
            val mustReconnect = state == DriveSyncState.Error(DriveSyncError.MustReconnect)
            val showQuota = state is DriveSyncState.Synced && quota != null
            rows.add {
                var showConfirmDialog by remember { mutableStateOf(false) }
                val calState = calendarSettings?.stateFor(account.email)
                val calConnected = calState is CalendarAccountState.Connected
                val calCanDisconnect = calConnected || calState is CalendarAccountState.MustReconnect
                DriveAccountBlock(
                    email = account.email,
                    statusText = driveStateText(state),
                    spaceCount = primarySpaceCount,
                    showPrimaryBadge = secondaryAccounts.isNotEmpty(),
                    mustReconnect = mustReconnect,
                    isErrorState = state is DriveSyncState.Error,
                    onReconnect = onSignIn,
                    quota = if (showQuota) quota else null,
                    onSyncNow = if (state !is DriveSyncState.Syncing) {
                        {
                            onSyncNow()
                            if (calConnected) calendarSettings?.syncNow()
                        }
                    } else null,
                    onOpenFolder = folderId?.let { id -> { onOpenFolder(id) } },
                    onDisconnectCalendar = if (calCanDisconnect) {
                        { calendarSettings?.disconnect(account.email) }
                    } else null,
                    onDisconnect = { showConfirmDialog = true },
                    belowContent = calendarSettings?.let { cs -> { AccountCalendarSubSection(account.email, cs) } },
                )
                if (showConfirmDialog) {
                    PrimarySignOutConfirmDialog(
                        onDismiss = { showConfirmDialog = false },
                        onConfirm = { deleteLocalWorkspace ->
                            showConfirmDialog = false
                            if (calCanDisconnect) calendarSettings?.disconnect(account.email)
                            onSignOut(deleteLocalWorkspace)
                        },
                    )
                }
            }
            // Two encryptions of one container: said here, by its name, until the owner settles it
            keptOutOfDrive.forEach { name ->
                rows.add {
                    SettingsRow(
                        label = stringResource(Res.string.drive_encrypted_twice_title, name),
                        description = stringResource(Res.string.drive_encrypted_twice_description),
                        labelColor = Notee.colors.error,
                        trailingGoesUnderWhenNarrow = true,
                        trailing = onMerge?.let { merge -> { SettingsAction(text = stringResource(Res.string.drive_merge_button), onClick = { merge(name) }) } },
                    )
                }
            }
            // Taken out elsewhere: said by the container's name, with the question that follows it here
            takenOutElsewhere.forEach { taken ->
                rows.add {
                    SettingsRow(
                        label = if (taken.isWhole) stringResource(Res.string.drive_unsealed_title, taken.container.name)
                            else pluralStringResource(Res.plurals.drive_taken_out_title, taken.notes, taken.notes, taken.container.name),
                        description = if (taken.isWhole) stringResource(Res.string.drive_unsealed_description)
                            else stringResource(Res.string.drive_taken_out_description, taken.container.name),
                        labelColor = Notee.colors.error,
                        trailingGoesUnderWhenNarrow = true,
                        trailing = {
                            SettingsAction(
                                text = stringResource(if (taken.isWhole) Res.string.drive_unsealed_button else Res.string.drive_taken_out_button),
                                onClick = { onFollowOut(taken) },
                            )
                        },
                    )
                }
            }
        }
        is DriveAccount.MustReconnect -> {
            rows.add {
                var showConfirmDialog by remember { mutableStateOf(false) }
                val calState = calendarSettings?.stateFor(account.email)
                val calCanDisconnect = calState is CalendarAccountState.Connected || calState is CalendarAccountState.MustReconnect
                DriveAccountBlock(
                    email = account.email,
                    statusText = stringResource(Res.string.drive_error_must_reconnect),
                    spaceCount = primarySpaceCount,
                    showPrimaryBadge = secondaryAccounts.isNotEmpty(),
                    mustReconnect = true,
                    isErrorState = true,
                    onReconnect = onSignIn,
                    quota = null,
                    onSyncNow = null,
                    onOpenFolder = null,
                    onDisconnectCalendar = if (calCanDisconnect) {
                        { calendarSettings?.disconnect(account.email) }
                    } else null,
                    onDisconnect = { showConfirmDialog = true },
                    belowContent = calendarSettings?.let { cs -> { AccountCalendarSubSection(account.email, cs) } },
                )
                if (showConfirmDialog) {
                    PrimarySignOutConfirmDialog(
                        onDismiss = { showConfirmDialog = false },
                        onConfirm = { deleteLocalWorkspace ->
                            showConfirmDialog = false
                            if (calCanDisconnect) calendarSettings?.disconnect(account.email)
                            onSignOut(deleteLocalWorkspace)
                        },
                    )
                }
            }
        }
    }

    if (account !is DriveAccount.NotSetUp) {
        val nonMerging = conflicts.filter { !it.mergingByHand }
        val merging = conflicts.filter { it.mergingByHand }
        if (nonMerging.size > 1 && onOpenAllConflicts != null) {
            rows.add {
                SettingsRow(
                    label = pluralStringResource(Res.plurals.drive_conflicts_count, nonMerging.size, nonMerging.size),
                    trailingGoesUnderWhenNarrow = true,
                    trailing = {
                        SettingsAction(
                            text = stringResource(Res.string.drive_conflict_choose_for_all),
                            onClick = { onOpenAllConflicts(nonMerging) },
                        )
                    },
                )
            }
        }
        for (conflict in (nonMerging + merging)) {
            rows.add {
                val title = conflict.thisDevice.title.ifBlank { stringResource(Res.string.drive_untitled) }
                val description = if (conflict.mergingByHand) {
                    stringResource(Res.string.drive_conflict_merging_by_hand)
                } else {
                    stringResource(Res.string.drive_conflict_changed_both)
                }
                SettingsRow(
                    label = title,
                    description = description,
                    trailing = if (conflict.mergingByHand) null else {
                        {
                            SettingsAction(
                                text = stringResource(Res.string.drive_conflict_choose),
                                onClick = { onOpenConflict(conflict) },
                            )
                        }
                    },
                )
            }
        }

        for (status in secondaryAccounts) {
            rows.add {
                val mustReconnect = status.account is DriveAccount.MustReconnect ||
                    status.state == DriveSyncState.Error(DriveSyncError.MustReconnect)
                val statusText = when {
                    status.account is DriveAccount.MustReconnect -> stringResource(Res.string.drive_error_must_reconnect)
                    else -> driveStateText(status.state)
                }
                val secQuota = status.quota
                val showSecQuota = status.state is DriveSyncState.Synced && secQuota != null
                val secFolderId = status.folderId?.takeIf { it.isNotBlank() }
                val calState = calendarSettings?.stateFor(status.email)
                val calConnected = calState is CalendarAccountState.Connected
                val calCanDisconnect = calConnected || calState is CalendarAccountState.MustReconnect
                DriveAccountBlock(
                    email = status.email,
                    statusText = statusText,
                    spaceCount = status.spaceCount,
                    showPrimaryBadge = false,
                    mustReconnect = mustReconnect,
                    isErrorState = mustReconnect || status.state is DriveSyncState.Error,
                    onReconnect = { onReconnectSecondary(status.email) },
                    quota = if (showSecQuota) secQuota else null,
                    onSyncNow = if (status.state !is DriveSyncState.Syncing && status.account is DriveAccount.SignedIn) {
                        {
                            onSyncSecondaryNow(status.email)
                            if (calConnected) calendarSettings?.syncNow()
                        }
                    } else null,
                    onOpenFolder = if (secFolderId != null && status.account is DriveAccount.SignedIn) {
                        { onOpenFolder(secFolderId) }
                    } else null,
                    onDisconnectCalendar = if (calCanDisconnect) {
                        { calendarSettings?.disconnect(status.email) }
                    } else null,
                    onDisconnect = { onRequestDisconnectSecondary(status) },
                    belowContent = calendarSettings?.let { cs -> { AccountCalendarSubSection(status.email, cs) } },
                )
            }
        }

        if (onAddSecondaryAccount != null && (account is DriveAccount.SignedIn || account is DriveAccount.MustReconnect || secondaryAccounts.isNotEmpty())) {
            rows.add {
                DrivePlusActionRow(
                    text = stringResource(Res.string.drive_secondary_add),
                    onClick = onAddSecondaryAccount,
                )
            }
        }
    }

    if (calendarSettings != null) {
        val driveEmailsLower = buildSet<String> {
            when (account) {
                is DriveAccount.SignedIn -> add(account.email.lowercase())
                is DriveAccount.MustReconnect -> add(account.email.lowercase())
                else -> Unit
            }
            secondaryAccounts.forEach { add(it.email.lowercase()) }
        }
        calendarSettings.standaloneCalendarEmails(driveEmailsLower).forEach { calEmail ->
            rows.add {
                StandaloneCalendarAccountBlock(email = calEmail, state = calendarSettings)
            }
        }
        rows.add {
            DrivePlusActionRow(
                text = stringResource(Res.string.agenda_settings_add_calendar_account),
                onClick = calendarSettings::connectNewAccount,
            )
        }
    }

    if (account !is DriveAccount.NotSetUp) {

        if (onDefaultMediaStorageChange != null && (account is DriveAccount.SignedIn || account is DriveAccount.MustReconnect || secondaryAccounts.isNotEmpty())) {
            rows.add {
                SettingsRow(
                    label = stringResource(Res.string.drive_default_media_storage_title),
                    description = stringResource(
                        when (defaultMediaStorage) {
                            NoteMediaStorage.LOCAL -> Res.string.drive_default_media_storage_desc_local
                            NoteMediaStorage.ONLINE_ONLY_LARGE -> Res.string.drive_default_media_storage_desc_large
                            NoteMediaStorage.ONLINE_ONLY -> Res.string.drive_default_media_storage_desc_online
                        }
                    ),
                    below = {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.note_storage_local_short),
                                stringResource(Res.string.note_storage_online_only_large_short),
                                stringResource(Res.string.note_storage_online_only_short),
                            ),
                            selectedIndex = when (defaultMediaStorage) {
                                NoteMediaStorage.LOCAL -> 0
                                NoteMediaStorage.ONLINE_ONLY_LARGE -> 1
                                NoteMediaStorage.ONLINE_ONLY -> 2
                            },
                            onSelect = { index ->
                                onDefaultMediaStorageChange(
                                    when (index) {
                                        0 -> NoteMediaStorage.LOCAL
                                        1 -> NoteMediaStorage.ONLINE_ONLY_LARGE
                                        else -> NoteMediaStorage.ONLINE_ONLY
                                    }
                                )
                            },
                        )
                    },
                )
            }
        }
    }

    return rows.toTypedArray()
}

// Confirmation dialog for disconnecting a secondary Google Drive account.
// Defaults to keeping Drive files intact (`deleteOnDrive = false`), with an explicit opt-in to delete on Drive too.
@Composable
fun DisconnectSecondaryAccountDialog(
    status: SecondaryDriveStatus,
    onDismiss: () -> Unit,
    onConfirm: (deleteOnDrive: Boolean) -> Unit,
) {
    var deleteOnDrive by remember(status.email) { mutableStateOf(false) }
    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Logout,
        dialogTitleResourceId = Res.string.drive_secondary_disconnect_title,
        dialogTitleArgument = status.email,
        dialogTextResourceId = Res.string.drive_secondary_disconnect_message,
        dialogTextArgument = status.email,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.drive_secondary_disconnect,
        isConfirmDestructive = deleteOnDrive,
        onConfirmation = { onConfirm(deleteOnDrive) },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 440.dp,
        additionalContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryDisconnectOptionCard(
                    title = stringResource(Res.string.drive_secondary_keep_on_drive),
                    detail = stringResource(Res.string.drive_secondary_keep_on_drive_detail, status.email),
                    selected = !deleteOnDrive,
                    destructive = false,
                    onClick = { deleteOnDrive = false },
                )
                SecondaryDisconnectOptionCard(
                    title = stringResource(Res.string.drive_secondary_delete_on_drive),
                    detail = stringResource(Res.string.drive_secondary_delete_on_drive_detail, status.email),
                    selected = deleteOnDrive,
                    destructive = true,
                    onClick = { deleteOnDrive = true },
                )
            }
        },
    )
}

@Composable
private fun SecondaryDisconnectOptionCard(
    title: String,
    detail: String,
    selected: Boolean,
    destructive: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        selected && destructive -> Notee.colors.error
        selected -> Notee.colors.accent
        else -> Notee.colors.border
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Notee.colors.insetBg)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(8.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = Modifier.size(20.dp).padding(top = 2.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (destructive && selected) Notee.colors.error else Notee.colors.text,
                ),
            )
            Text(
                text = detail,
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
        }
    }
}
