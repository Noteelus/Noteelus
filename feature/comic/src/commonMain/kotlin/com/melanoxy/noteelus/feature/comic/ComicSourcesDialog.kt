package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitch
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Eye
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_backup_export
import com.melanoxy.noteelus.core.resources.comic_backup_export_ok
import com.melanoxy.noteelus.core.resources.comic_backup_import
import com.melanoxy.noteelus.core.resources.comic_backup_import_invalid
import com.melanoxy.noteelus.core.resources.comic_backup_import_ok
import com.melanoxy.noteelus.core.resources.comic_backup_section_hint
import com.melanoxy.noteelus.core.resources.comic_backup_section_title
import com.melanoxy.noteelus.core.resources.comic_continue_ignored_count
import com.melanoxy.noteelus.core.resources.comic_continue_ignored_restore_all
import com.melanoxy.noteelus.core.resources.comic_continue_restore_ignored
import com.melanoxy.noteelus.core.resources.comic_duplicates_none
import com.melanoxy.noteelus.core.resources.comic_duplicates_review
import com.melanoxy.noteelus.core.resources.comic_duplicates_section_title
import com.melanoxy.noteelus.core.resources.comic_duplicates_summary
import com.melanoxy.noteelus.core.resources.comic_library_done
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_auto_toggle
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_complete
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_done
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_missing
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_progress
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_reset
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_section_title
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_start
import com.melanoxy.noteelus.core.resources.comic_metadata_batch_stop
import com.melanoxy.noteelus.core.resources.comic_semantic_auto_index_toggle
import com.melanoxy.noteelus.core.resources.comic_semantic_index_progress
import com.melanoxy.noteelus.core.resources.comic_semantic_index_reindex
import com.melanoxy.noteelus.core.resources.comic_semantic_index_start
import com.melanoxy.noteelus.core.resources.comic_semantic_index_stop
import com.melanoxy.noteelus.core.resources.comic_semantic_interior_pages_toggle
import com.melanoxy.noteelus.core.resources.comic_semantic_mobile_hint
import com.melanoxy.noteelus.core.resources.comic_semantic_model_not_ready
import com.melanoxy.noteelus.core.resources.comic_semantic_section_hint
import com.melanoxy.noteelus.core.resources.comic_semantic_section_title
import com.melanoxy.noteelus.core.resources.comic_semantic_status_counts
import com.melanoxy.noteelus.core.resources.comic_semantic_status_empty
import com.melanoxy.noteelus.core.resources.comic_semantic_status_synced
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticIndexProgress
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticStats
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.core.resources.comic_sources_add_folder
import com.melanoxy.noteelus.core.resources.comic_sources_cloud_catalog_subtitle
import com.melanoxy.noteelus.core.resources.comic_sources_lan_remote_subtitle
import com.melanoxy.noteelus.core.resources.comic_lan_client_code_hint
import com.melanoxy.noteelus.core.resources.comic_lan_client_connect
import com.melanoxy.noteelus.core.resources.comic_lan_client_connected
import com.melanoxy.noteelus.core.resources.comic_lan_client_connecting
import com.melanoxy.noteelus.core.resources.comic_lan_client_disconnect
import com.melanoxy.noteelus.core.resources.comic_lan_client_forget
import com.melanoxy.noteelus.core.resources.comic_lan_client_host_hint
import com.melanoxy.noteelus.core.resources.comic_lan_client_offline
import com.melanoxy.noteelus.core.resources.comic_lan_client_reconnect
import com.melanoxy.noteelus.core.resources.comic_lan_client_refresh
import com.melanoxy.noteelus.core.resources.comic_lan_client_title
import com.melanoxy.noteelus.core.resources.comic_lan_discovery_item_summary
import com.melanoxy.noteelus.core.resources.comic_lan_discovery_scanning
import com.melanoxy.noteelus.core.resources.comic_lan_discovery_select
import com.melanoxy.noteelus.core.resources.comic_lan_discovery_title
import com.melanoxy.noteelus.core.resources.comic_lan_err_invalid_address
import com.melanoxy.noteelus.core.resources.comic_lan_err_rate_limited
import com.melanoxy.noteelus.core.resources.comic_lan_err_unreachable
import com.melanoxy.noteelus.core.resources.comic_lan_err_wrong_code
import com.melanoxy.noteelus.core.resources.comic_lan_host_address
import com.melanoxy.noteelus.core.resources.comic_lan_host_code
import com.melanoxy.noteelus.core.resources.comic_lan_host_regenerate_code
import com.melanoxy.noteelus.core.resources.comic_lan_host_running
import com.melanoxy.noteelus.core.resources.comic_lan_host_toggle
import com.melanoxy.noteelus.core.resources.comic_lan_host_waiting_folder
import com.melanoxy.noteelus.core.resources.comic_lan_manual_entry_toggle
import com.melanoxy.noteelus.core.resources.comic_lan_section_hint
import com.melanoxy.noteelus.core.resources.comic_lan_section_title
import com.melanoxy.noteelus.data.lan.ComicLanEndpoint
import com.melanoxy.noteelus.data.lan.ComicLanServerState
import com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer
import com.melanoxy.noteelus.core.resources.comic_sources_empty
import com.melanoxy.noteelus.core.resources.comic_sources_folders_section_hint
import com.melanoxy.noteelus.core.resources.comic_sources_folders_section_title
import com.melanoxy.noteelus.core.resources.comic_sources_indexing
import com.melanoxy.noteelus.core.resources.comic_sources_scanning
import com.melanoxy.noteelus.core.resources.comic_sources_item_count
import com.melanoxy.noteelus.core.resources.comic_sources_refresh_manual
import com.melanoxy.noteelus.core.resources.comic_sources_refresh_mode_title
import com.melanoxy.noteelus.core.resources.comic_sources_refresh_on_close
import com.melanoxy.noteelus.core.resources.comic_sources_refresh_on_open
import com.melanoxy.noteelus.core.resources.comic_sources_refresh_open_and_close
import com.melanoxy.noteelus.core.resources.comic_sources_remove
import com.melanoxy.noteelus.core.resources.comic_sources_rescan_all
import com.melanoxy.noteelus.core.resources.comic_sources_subtitle
import com.melanoxy.noteelus.core.resources.comic_sources_title
import com.melanoxy.noteelus.core.resources.comic_sources_unavailable
import com.melanoxy.noteelus.core.resources.comic_sources_unsupported
import com.melanoxy.noteelus.core.resources.comic_drive_auto_back_toggle
import com.melanoxy.noteelus.core.resources.comic_drive_badge_available
import com.melanoxy.noteelus.core.resources.comic_drive_badge_uploading
import com.melanoxy.noteelus.core.resources.comic_drive_cancel_request
import com.melanoxy.noteelus.core.resources.comic_hidden_empty_rules
import com.melanoxy.noteelus.core.resources.comic_hidden_kind_collection
import com.melanoxy.noteelus.core.resources.comic_hidden_kind_comic
import com.melanoxy.noteelus.core.resources.comic_hidden_kind_series
import com.melanoxy.noteelus.core.resources.comic_hidden_lock_now
import com.melanoxy.noteelus.core.resources.comic_hidden_password_none_label
import com.melanoxy.noteelus.core.resources.comic_hidden_password_set_label
import com.melanoxy.noteelus.core.resources.comic_hidden_reveal_button
import com.melanoxy.noteelus.core.resources.comic_hidden_section_hint
import com.melanoxy.noteelus.core.resources.comic_hidden_section_title
import com.melanoxy.noteelus.core.resources.comic_hidden_unhide
import com.melanoxy.noteelus.core.resources.comic_hidden_unlocked_status
import com.melanoxy.noteelus.core.resources.lock_settings_change
import com.melanoxy.noteelus.core.resources.lock_settings_remove
import com.melanoxy.noteelus.core.resources.lock_settings_set
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicHiddenRuleDto
import com.melanoxy.noteelus.feature.shell.lock.switchLabel
import com.melanoxy.noteelus.core.resources.comic_drive_clear_all
import com.melanoxy.noteelus.core.resources.comic_drive_covers_heading
import com.melanoxy.noteelus.core.resources.comic_drive_covers_summary
import com.melanoxy.noteelus.core.resources.comic_drive_covers_sync_now
import com.melanoxy.noteelus.core.resources.comic_drive_covers_syncing
import com.melanoxy.noteelus.core.resources.comic_drive_section_hint
import com.melanoxy.noteelus.core.resources.comic_drive_section_title
import com.melanoxy.noteelus.core.resources.comic_drive_status_empty
import com.melanoxy.noteelus.core.resources.comic_drive_status_failed
import com.melanoxy.noteelus.core.resources.comic_drive_status_queued
import com.melanoxy.noteelus.core.resources.comic_drive_status_summary
import com.melanoxy.noteelus.core.resources.comic_drive_sync_now
import com.melanoxy.noteelus.core.resources.comic_drive_tag_ongoing
import com.melanoxy.noteelus.core.resources.comic_drive_tag_requested
import com.melanoxy.noteelus.core.resources.comic_drive_uploading_label
import com.melanoxy.noteelus.core.resources.comic_drive_waiting_disk
import com.melanoxy.noteelus.data.drive.ComicCoverSyncStatus
import org.jetbrains.compose.resources.stringResource

internal enum class DriveCloudItemStatus {
    UPLOADING,
    FAILED,
    QUEUED_LOCAL,
    WAITING_DISK,
    AVAILABLE,
}

internal data class DriveCloudItemRow(
    val comicKey: String,
    val title: String,
    val sizeBytes: Long?,
    val status: DriveCloudItemStatus,
    val isManualRequest: Boolean,
    val uploadProgress: Float? = null,
    val errorReason: String? = null,
)

internal sealed interface ComicBackupImportResult {
    data object Cancelled : ComicBackupImportResult
    data object Invalid : ComicBackupImportResult
    data class Imported(val count: Int) : ComicBackupImportResult
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSourcesDialog(
    sources: List<ComicExternalSource>,
    isSupported: Boolean,
    indexingProgress: Pair<Int, Int>?,
    formatDisplayPath: (ComicExternalSource) -> String,
    refreshMode: ComicExternalRefreshMode = ComicExternalRefreshMode.ON_OPEN,
    onRefreshModeChange: ((ComicExternalRefreshMode) -> Unit)? = null,
    onAddFolder: () -> Unit,
    onRescanSource: (sourceId: String) -> Unit,
    onRescanAll: () -> Unit,
    onRemoveSource: (sourceId: String) -> Unit,
    onExportBackup: (suspend () -> Boolean)? = null,
    onImportBackup: (suspend () -> ComicBackupImportResult)? = null,
    duplicateSummary: ComicDuplicateScanSummary = ComicDuplicateScanSummary(),
    onOpenDuplicates: (() -> Unit)? = null,
    ignoredContinueEntries: List<IgnoredContinueDisplayEntry> = emptyList(),
    onUnignoreContinue: ((String) -> Unit)? = null,
    onRestoreIgnoredContinue: (() -> Unit)? = null,
    missingMetadataSeriesCount: Int = 0,
    checkedMetadataSeriesCount: Int = 0,
    metadataBatchProgress: ComicMetadataBatchProgress? = null,
    autoMetadataEnrich: Boolean = false,
    onToggleAutoMetadataEnrich: ((Boolean) -> Unit)? = null,
    onStartMetadataEnrich: (() -> Unit)? = null,
    onStopMetadataEnrich: (() -> Unit)? = null,
    onResetCheckedMetadata: (() -> Unit)? = null,
    semanticSettings: SemanticSettingsSnapshot = SemanticSettingsSnapshot(),
    comicSemanticStats: ComicSemanticStats = ComicSemanticStats(),
    comicSemanticProgress: ComicSemanticIndexProgress = ComicSemanticIndexProgress(),
    semanticIncludeInteriorPages: Boolean = false,
    onToggleSemanticInteriorPages: ((Boolean) -> Unit)? = null,
    autoSemanticIndex: Boolean = true,
    onToggleAutoSemanticIndex: ((Boolean) -> Unit)? = null,
    onStartSemanticIndex: (() -> Unit)? = null,
    onStopSemanticIndex: (() -> Unit)? = null,
    lanHostSupported: Boolean = false,
    lanClientSupported: Boolean = false,
    lanServerState: ComicLanServerState = ComicLanServerState(),
    lanClientState: ComicLanClientState = ComicLanClientState.Disconnected,
    lanSavedEndpoint: ComicLanEndpoint? = null,
    discoveredLanServers: List<DiscoveredComicLanServer> = emptyList(),
    onStartLanDiscovery: (() -> Unit)? = null,
    onStopLanDiscovery: (() -> Unit)? = null,
    onConnectDiscoveredLan: ((DiscoveredComicLanServer, String) -> Unit)? = null,
    onToggleLanServer: ((Boolean) -> Unit)? = null,
    onRegenerateLanCode: (() -> Unit)? = null,
    onConnectLan: ((String, String) -> Unit)? = null,
    onReconnectLan: (() -> Unit)? = null,
    onRefreshLan: (() -> Unit)? = null,
    onDisconnectLan: ((forget: Boolean) -> Unit)? = null,
    driveSignedIn: Boolean = false,
    driveBackedCount: Int = 0,
    driveBackedBytes: Long = 0L,
    driveRequestedCount: Int = 0,
    driveActiveUploadProgress: Float? = null,
    autoBackOngoingReading: Boolean = true,
    onToggleAutoBackOngoingReading: ((Boolean) -> Unit)? = null,
    onSyncDriveCloudNow: (() -> Unit)? = null,
    onClearDriveCloudFiles: (() -> Unit)? = null,
    driveCloudItems: List<DriveCloudItemRow> = emptyList(),
    onCancelDriveRequest: ((String) -> Unit)? = null,
    coverSyncStatus: ComicCoverSyncStatus = ComicCoverSyncStatus(),
    onSyncCoversNow: (() -> Unit)? = null,
    isHiddenUnlocked: Boolean = false,
    hiddenRules: List<ComicHiddenRuleDto> = emptyList(),
    hiddenHasPassword: Boolean = false,
    hiddenSystemUnlockEnabled: Boolean = true,
    hiddenSystemKind: SystemUnlockKind? = null,
    hiddenNeedsPasswordSetup: Boolean = false,
    onRequestRevealHidden: (() -> Unit)? = null,
    onLockHidden: (() -> Unit)? = null,
    onToggleHiddenSystemUnlock: ((Boolean) -> Unit)? = null,
    onOpenHiddenPasswordDialog: ((ComicHiddenPasswordDialogMode) -> Unit)? = null,
    onUnhideRule: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    val isIndexing = indexingProgress != null
    val scope = rememberCoroutineScope()
    var backupBusy by remember { mutableStateOf(false) }
    var backupStatusText by remember { mutableStateOf<String?>(null) }
    var backupStatusIsError by remember { mutableStateOf(false) }
    var backupImportedCount by remember { mutableStateOf<Int?>(null) }
    val exportOkMsg = stringResource(Res.string.comic_backup_export_ok)
    val importInvalidMsg = stringResource(Res.string.comic_backup_import_invalid)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.comic_sources_title),
                    color = colors.text,
                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(Res.string.comic_sources_subtitle),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = SmallTextSize),
                )
            }

            // Scrollable hub body combining all library management sections cleanly
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. External folders + auto-refresh card
                if (isSupported || sources.isNotEmpty()) {
                    val sectionShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(sectionShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, sectionShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(Res.string.comic_sources_folders_section_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = stringResource(Res.string.comic_sources_folders_section_hint),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.5.sp),
                            )
                        }

                        if (indexingProgress != null) {
                            val (done, total) = indexingProgress
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (total <= 0) {
                                    Text(
                                        text = stringResource(Res.string.comic_sources_scanning),
                                        color = colors.accent,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    )
                                    LinearProgressIndicator(
                                        color = colors.accent,
                                        trackColor = colors.cardBorder,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    val fraction = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    Text(
                                        text = stringResource(Res.string.comic_sources_indexing, done, total),
                                        color = colors.accent,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    )
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        color = colors.accent,
                                        trackColor = colors.cardBorder,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        when {
                            sources.isNotEmpty() -> {
                                val toggleRevealHidden: (() -> Unit)? = when {
                                    isHiddenUnlocked && onLockHidden != null -> onLockHidden
                                    !isHiddenUnlocked && hiddenNeedsPasswordSetup && onOpenHiddenPasswordDialog != null -> {
                                        { onOpenHiddenPasswordDialog(ComicHiddenPasswordDialogMode.Setup) }
                                    }
                                    !isHiddenUnlocked && onRequestRevealHidden != null -> onRequestRevealHidden
                                    else -> null
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (source in sources) {
                                        ComicSourceRow(
                                            source = source,
                                            displayPath = formatDisplayPath(source),
                                            enabled = !isIndexing,
                                            onRescan = { onRescanSource(source.id) },
                                            onRemove = { onRemoveSource(source.id) },
                                            isHiddenUnlocked = isHiddenUnlocked,
                                            onToggleRevealHidden = toggleRevealHidden,
                                        )
                                    }
                                }
                            }
                            !isSupported -> {
                                Text(
                                    text = stringResource(Res.string.comic_sources_unsupported),
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 12.sp),
                                )
                            }
                            else -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.cardBg)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.Folder,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.comic_sources_empty),
                                        color = colors.textMuted,
                                        style = NoteeStyle().copy(fontSize = 12.sp),
                                    )
                                }
                            }
                        }

                        if (isSupported) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onAddFolder,
                                    enabled = !isIndexing,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent,
                                    ),
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.FolderPlus,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(Res.string.comic_sources_add_folder),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                if (sources.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onRescanAll,
                                        enabled = !isIndexing,
                                        shape = RoundedCornerShape(CornerShapeInSize),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_sources_rescan_all),
                                            color = colors.text,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        )
                                    }
                                }
                            }
                        }

                        if (isSupported && onRefreshModeChange != null) {
                            HorizontalDivider(color = colors.dividerSoft)
                            Text(
                                text = stringResource(Res.string.comic_sources_refresh_mode_title),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val options = listOf(
                                    ComicExternalRefreshMode.MANUAL to Res.string.comic_sources_refresh_manual,
                                    ComicExternalRefreshMode.ON_OPEN to Res.string.comic_sources_refresh_on_open,
                                    ComicExternalRefreshMode.ON_CLOSE to Res.string.comic_sources_refresh_on_close,
                                    ComicExternalRefreshMode.ON_OPEN_AND_CLOSE to Res.string.comic_sources_refresh_open_and_close,
                                )
                                for ((mode, labelRes) in options) {
                                    val selected = refreshMode == mode
                                    val pillShape = RoundedCornerShape(999.dp)
                                    val pillBg = if (selected) {
                                        colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                    } else {
                                        colors.cardBg
                                    }
                                    val pillBorder = if (selected) {
                                        colors.accent.copy(alpha = 0.55f)
                                    } else {
                                        colors.cardBorder
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(pillShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, pillShape)
                                            .clickable(role = Role.RadioButton) { onRefreshModeChange(mode) }
                                            .padding(horizontal = 11.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            color = if (selected) colors.accent else colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 1b. Local Network (LAN) Comic Library distribution (Host + Client)
                if (lanHostSupported || lanClientSupported) {
                    val lanShape = RoundedCornerShape(12.dp)
                    val lanTextFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                        cursorColor = colors.accent,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedPlaceholderColor = colors.textMuted,
                        unfocusedPlaceholderColor = colors.textMuted,
                        focusedContainerColor = colors.insetBg,
                        unfocusedContainerColor = colors.insetBg,
                    )
                    val lanConnectButtonColors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                        disabledContainerColor = colors.cardBorder.copy(alpha = 0.80f),
                        disabledContentColor = colors.textMuted,
                    )
                    var hostInput by remember(lanSavedEndpoint?.host, lanSavedEndpoint?.port) {
                        mutableStateOf(
                            lanSavedEndpoint?.let { "${it.host}:${it.port}" }.orEmpty(),
                        )
                    }
                    var codeInput by remember(lanSavedEndpoint?.accessCode) {
                        mutableStateOf(lanSavedEndpoint?.accessCode.orEmpty())
                    }
                    var selectedServerId by remember { mutableStateOf<String?>(null) }
                    var manualEntryExpanded by remember { mutableStateOf(false) }
                    DisposableEffect(lanClientSupported, onStartLanDiscovery, onStopLanDiscovery) {
                        if (lanClientSupported) onStartLanDiscovery?.invoke()
                        onDispose {
                            onStopLanDiscovery?.invoke()
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(lanShape)
                            .background(colors.insetBg)
                            .border(
                                1.dp,
                                if (lanServerState.isRunning || lanClientState is ComicLanClientState.Connected) {
                                    colors.accent.copy(alpha = 0.45f)
                                } else {
                                    colors.cardBorder
                                },
                                lanShape,
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(Res.string.comic_lan_section_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = stringResource(Res.string.comic_lan_section_hint),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.5.sp),
                            )
                        }

                        if (lanHostSupported && onToggleLanServer != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .toggleable(
                                        value = lanServerState.isRunning,
                                        role = Role.Switch,
                                        onValueChange = onToggleLanServer,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_lan_host_toggle),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.weight(1f),
                                )
                                SettingsSwitch(checked = lanServerState.isRunning)
                            }
                            if (lanServerState.isRunning) {
                                val hostBoxShape = RoundedCornerShape(8.dp)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(hostBoxShape)
                                        .background(colors.cardBg)
                                        .border(1.dp, colors.cardBorder, hostBoxShape)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (lanServerState.itemCount > 0) {
                                            stringResource(
                                                Res.string.comic_lan_host_running,
                                                lanServerState.itemCount,
                                                lanServerState.sourceCount,
                                            )
                                        } else {
                                            stringResource(Res.string.comic_lan_host_waiting_folder)
                                        },
                                        color = colors.accent,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    )
                                    val addr = "${lanServerState.host ?: "127.0.0.1"}:${lanServerState.port}"
                                    Text(
                                        text = stringResource(Res.string.comic_lan_host_address, addr),
                                        color = colors.text,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_lan_host_code, lanServerState.accessCode),
                                            color = colors.text,
                                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                        )
                                        if (onRegenerateLanCode != null) {
                                            TextButton(onClick = onRegenerateLanCode) {
                                                Text(
                                                    text = stringResource(Res.string.comic_lan_host_regenerate_code),
                                                    color = colors.accent,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (lanClientSupported && onConnectLan != null) {
                            if (lanHostSupported && onToggleLanServer != null) {
                                HorizontalDivider(color = colors.dividerSoft)
                            }
                            Text(
                                text = stringResource(Res.string.comic_lan_client_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            )
                            when (val st = lanClientState) {
                                is ComicLanClientState.Connected -> {
                                    val name = st.serverName.ifBlank { "${st.endpoint.host}:${st.endpoint.port}" }
                                    Text(
                                        text = stringResource(Res.string.comic_lan_client_connected, name, st.itemCount),
                                        color = colors.accent,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (onRefreshLan != null) {
                                            OutlinedButton(
                                                onClick = onRefreshLan,
                                                shape = RoundedCornerShape(CornerShapeInSize),
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.comic_lan_client_refresh),
                                                    color = colors.text,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                        if (onDisconnectLan != null) {
                                            OutlinedButton(
                                                onClick = { onDisconnectLan(false) },
                                                shape = RoundedCornerShape(CornerShapeInSize),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.comic_lan_client_disconnect),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                    }
                                }
                                is ComicLanClientState.Connecting -> {
                                    Text(
                                        text = stringResource(Res.string.comic_lan_client_connecting),
                                        color = colors.accent,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    )
                                    LinearProgressIndicator(
                                        color = colors.accent,
                                        trackColor = colors.cardBorder,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                else -> {
                                    val saved = lanSavedEndpoint
                                    if (saved != null) {
                                        Text(
                                            text = stringResource(
                                                Res.string.comic_lan_client_offline,
                                                saved.serverName.ifBlank { "${saved.host}:${saved.port}" },
                                            ),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (onReconnectLan != null) {
                                                OutlinedButton(
                                                    onClick = onReconnectLan,
                                                    shape = RoundedCornerShape(CornerShapeInSize),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                                ) {
                                                    Text(
                                                        text = stringResource(Res.string.comic_lan_client_reconnect),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                    )
                                                }
                                            }
                                            if (onDisconnectLan != null) {
                                                TextButton(onClick = { onDisconnectLan(true) }) {
                                                    Text(
                                                        text = stringResource(Res.string.comic_lan_client_forget),
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        style = NoteeStyle().copy(fontSize = 12.sp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    // Automatic Wi-Fi discovery (zero IP entry)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_lan_discovery_title),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                        if (discoveredLanServers.isEmpty()) {
                                            Text(
                                                text = stringResource(Res.string.comic_lan_discovery_scanning),
                                                color = colors.textMuted,
                                                style = NoteeStyle().copy(fontSize = 11.5.sp),
                                            )
                                        } else {
                                            val wrongCodeError = st is ComicLanClientState.Error && st.reason == ComicLanConnectError.WRONG_CODE
                                            for (server in discoveredLanServers) {
                                                val matchesSaved = saved != null &&
                                                    saved.accessCode.length == 6 &&
                                                    ((saved.serverName.isNotBlank() && saved.serverName.equals(server.serverName, ignoreCase = true)) ||
                                                        saved.host == server.host)
                                                val isSelected = selectedServerId == server.serverId
                                                val peerShape = RoundedCornerShape(8.dp)
                                                val connectDiscovered: () -> Unit = {
                                                    if (onConnectDiscoveredLan != null) {
                                                        onConnectDiscoveredLan(server, codeInput)
                                                    } else {
                                                        onConnectLan("${server.host}:${server.port}", codeInput)
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(peerShape)
                                                        .background(colors.cardBg)
                                                        .border(
                                                            1.dp,
                                                            if (isSelected) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                                                            peerShape,
                                                        )
                                                        .clickable(role = Role.Button) {
                                                            if (matchesSaved && !wrongCodeError && saved != null) {
                                                                if (onConnectDiscoveredLan != null) {
                                                                    onConnectDiscoveredLan(server, saved.accessCode)
                                                                } else {
                                                                    onConnectLan("${server.host}:${server.port}", saved.accessCode)
                                                                }
                                                            } else {
                                                                if (matchesSaved && saved != null && codeInput.isEmpty()) {
                                                                    codeInput = saved.accessCode
                                                                }
                                                                selectedServerId = if (isSelected) null else server.serverId
                                                            }
                                                        }
                                                        .pointerHoverIcon(PointerIcon.Hand)
                                                        .padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(
                                                                text = server.serverName,
                                                                color = colors.text,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                                            )
                                                            Text(
                                                                text = stringResource(
                                                                    Res.string.comic_lan_discovery_item_summary,
                                                                    server.itemCount,
                                                                    "${server.host}:${server.port}",
                                                                ),
                                                                color = colors.textMuted,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                                            )
                                                        }
                                                        if (!isSelected) {
                                                            Text(
                                                                text = stringResource(
                                                                    if (matchesSaved && !wrongCodeError) {
                                                                        Res.string.comic_lan_client_reconnect
                                                                    } else {
                                                                        Res.string.comic_lan_discovery_select
                                                                    },
                                                                ),
                                                                color = colors.accent,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                                            )
                                                        }
                                                    }
                                                    if (isSelected) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            OutlinedTextField(
                                                                value = codeInput,
                                                                onValueChange = { next ->
                                                                    codeInput = next.filter { it in '0'..'9' }.take(6)
                                                                },
                                                                singleLine = true,
                                                                colors = lanTextFieldColors,
                                                                keyboardOptions = KeyboardOptions(
                                                                    keyboardType = KeyboardType.Number,
                                                                    imeAction = ImeAction.Done,
                                                                ),
                                                                keyboardActions = KeyboardActions(
                                                                    onDone = {
                                                                        if (codeInput.length == 6) connectDiscovered()
                                                                    },
                                                                ),
                                                                placeholder = {
                                                                    Text(
                                                                        text = stringResource(Res.string.comic_lan_client_code_hint),
                                                                        color = colors.textMuted,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                        style = NoteeStyle().copy(fontSize = 11.5.sp),
                                                                    )
                                                                },
                                                                textStyle = NoteeStyle().copy(fontSize = 12.sp, color = colors.text, fontFeatureSettings = "tnum"),
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                            Button(
                                                                onClick = connectDiscovered,
                                                                enabled = codeInput.length == 6,
                                                                colors = lanConnectButtonColors,
                                                                shape = RoundedCornerShape(CornerShapeInSize),
                                                            ) {
                                                                Text(
                                                                    text = stringResource(Res.string.comic_lan_client_connect),
                                                                    maxLines = 1,
                                                                    softWrap = false,
                                                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    TextButton(onClick = { manualEntryExpanded = !manualEntryExpanded }) {
                                        Text(
                                            text = stringResource(Res.string.comic_lan_manual_entry_toggle),
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                        )
                                    }

                                    AnimatedVisibility(visible = manualEntryExpanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                OutlinedTextField(
                                                    value = hostInput,
                                                    onValueChange = { hostInput = it },
                                                    singleLine = true,
                                                    colors = lanTextFieldColors,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Uri,
                                                        imeAction = ImeAction.Next,
                                                    ),
                                                    placeholder = {
                                                        Text(
                                                            text = stringResource(Res.string.comic_lan_client_host_hint),
                                                            color = colors.textMuted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                                                        )
                                                    },
                                                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = colors.text, fontFeatureSettings = "tnum"),
                                                    modifier = Modifier.weight(1.5f),
                                                )
                                                OutlinedTextField(
                                                    value = codeInput,
                                                    onValueChange = { next ->
                                                        codeInput = next.filter { it in '0'..'9' }.take(6)
                                                    },
                                                    singleLine = true,
                                                    colors = lanTextFieldColors,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done,
                                                    ),
                                                    keyboardActions = KeyboardActions(
                                                        onDone = {
                                                            if (hostInput.isNotBlank() && codeInput.length == 6) {
                                                                onConnectLan(hostInput, codeInput)
                                                            }
                                                        },
                                                    ),
                                                    placeholder = {
                                                        Text(
                                                            text = stringResource(Res.string.comic_lan_client_code_hint),
                                                            color = colors.textMuted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                                                        )
                                                    },
                                                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = colors.text, fontFeatureSettings = "tnum"),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            Button(
                                                onClick = { onConnectLan(hostInput, codeInput) },
                                                enabled = hostInput.isNotBlank() && codeInput.length == 6,
                                                colors = lanConnectButtonColors,
                                                shape = RoundedCornerShape(CornerShapeInSize),
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.comic_lan_client_connect),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                    }
                                    if (st is ComicLanClientState.Error) {
                                        val errRes = when (st.reason) {
                                            ComicLanConnectError.WRONG_CODE -> Res.string.comic_lan_err_wrong_code
                                            ComicLanConnectError.RATE_LIMITED -> Res.string.comic_lan_err_rate_limited
                                            ComicLanConnectError.INVALID_ADDRESS -> Res.string.comic_lan_err_invalid_address
                                            ComicLanConnectError.UNREACHABLE -> Res.string.comic_lan_err_unreachable
                                        }
                                        Text(
                                            text = stringResource(errRes),
                                            color = colors.error,
                                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Online metadata batch enrichment card
                if (onStartMetadataEnrich != null) {
                    val metaShape = RoundedCornerShape(12.dp)
                    val batch = metadataBatchProgress
                    val isRunning = batch?.isRunning == true
                    val hasMissing = missingMetadataSeriesCount > 0
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(metaShape)
                            .background(colors.insetBg)
                            .border(
                                1.dp,
                                if (isRunning) colors.accent.copy(alpha = 0.45f) else colors.cardBorder,
                                metaShape,
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_metadata_batch_section_title),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                )
                                val statusText = when {
                                    isRunning -> stringResource(
                                        Res.string.comic_metadata_batch_progress,
                                        batch.processed,
                                        batch.total,
                                        batch.enriched,
                                    )
                                    batch?.isFinished == true -> stringResource(
                                        Res.string.comic_metadata_batch_done,
                                        batch.enriched,
                                        batch.processed,
                                    )
                                    hasMissing -> stringResource(
                                        Res.string.comic_metadata_batch_missing,
                                        missingMetadataSeriesCount,
                                    )
                                    else -> stringResource(Res.string.comic_metadata_batch_complete)
                                }
                                Text(
                                    text = statusText,
                                    color = if (isRunning || batch?.isFinished == true) colors.accent else colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                )
                            }
                            if (isRunning && onStopMetadataEnrich != null) {
                                OutlinedButton(
                                    onClick = onStopMetadataEnrich,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_metadata_batch_stop),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            } else if (hasMissing) {
                                OutlinedButton(
                                    onClick = onStartMetadataEnrich,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_metadata_batch_start),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                        if (isRunning) {
                            val frac = if (batch.total > 0) (batch.processed.toFloat() / batch.total.toFloat()).coerceIn(0f, 1f) else 0f
                            LinearProgressIndicator(
                                progress = { frac },
                                color = colors.accent,
                                trackColor = colors.cardBorder,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (checkedMetadataSeriesCount > 0 && onResetCheckedMetadata != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = onResetCheckedMetadata,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_metadata_batch_reset),
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                        }
                        if (onToggleAutoMetadataEnrich != null) {
                            HorizontalDivider(color = colors.dividerSoft)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .toggleable(
                                        value = autoMetadataEnrich,
                                        role = Role.Switch,
                                        onValueChange = onToggleAutoMetadataEnrich,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_metadata_batch_auto_toggle),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.weight(1f),
                                )
                                SettingsSwitch(checked = autoMetadataEnrich)
                            }
                        }
                    }
                }

                // 2b. Comic semantic search card (Story / Art Style / Drive Sync)
                run {
                    val semShape = RoundedCornerShape(12.dp)
                    val semRunning = comicSemanticProgress.isRunning
                    val isDesktop = semanticSettings.isDesktopEngineSupported
                    val textReady = semanticSettings.isTextReady
                    val visionReady = semanticSettings.visionEnabled && semanticSettings.isVisionReady
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(semShape)
                            .background(colors.insetBg)
                            .border(
                                1.dp,
                                if (semRunning) colors.accent.copy(alpha = 0.45f) else colors.cardBorder,
                                semShape,
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_semantic_section_title),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                )
                                val statusMsg = when {
                                    semRunning -> stringResource(
                                        Res.string.comic_semantic_index_progress,
                                        comicSemanticProgress.processed,
                                        comicSemanticProgress.total,
                                    )
                                    !isDesktop && comicSemanticStats.hasAnyVectors -> stringResource(
                                        Res.string.comic_semantic_status_synced,
                                        comicSemanticStats.textSeriesCount,
                                        comicSemanticStats.visualSeriesCount,
                                    )
                                    !isDesktop -> stringResource(Res.string.comic_semantic_mobile_hint)
                                    !textReady -> stringResource(Res.string.comic_semantic_model_not_ready)
                                    comicSemanticStats.hasAnyVectors -> stringResource(
                                        Res.string.comic_semantic_status_counts,
                                        comicSemanticStats.textSeriesCount,
                                        comicSemanticStats.visualSeriesCount,
                                    )
                                    else -> stringResource(Res.string.comic_semantic_status_empty)
                                }
                                Text(
                                    text = statusMsg,
                                    color = if (semRunning) colors.accent else colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                )
                            }
                            if (isDesktop && textReady) {
                                if (semRunning && onStopSemanticIndex != null) {
                                    OutlinedButton(
                                        onClick = onStopSemanticIndex,
                                        shape = RoundedCornerShape(CornerShapeInSize),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_semantic_index_stop),
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                } else if (onStartSemanticIndex != null) {
                                    OutlinedButton(
                                        onClick = onStartSemanticIndex,
                                        shape = RoundedCornerShape(CornerShapeInSize),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (comicSemanticStats.hasAnyVectors) {
                                                    Res.string.comic_semantic_index_reindex
                                                } else {
                                                    Res.string.comic_semantic_index_start
                                                },
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                            }
                        }
                        if (semRunning) {
                            val frac = if (comicSemanticProgress.total > 0) {
                                (comicSemanticProgress.processed.toFloat() / comicSemanticProgress.total.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(
                                progress = { frac },
                                color = colors.accent,
                                trackColor = colors.cardBorder,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            comicSemanticProgress.currentLabel?.let { label ->
                                Text(
                                    text = label,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 11.sp),
                                )
                            }
                        }
                        if (isDesktop && textReady) {
                            val showAuto = onToggleAutoSemanticIndex != null
                            val showInterior = visionReady && onToggleSemanticInteriorPages != null
                            if (showAuto || showInterior) {
                                HorizontalDivider(color = colors.dividerSoft)
                            }
                            if (showAuto) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .toggleable(
                                            value = autoSemanticIndex,
                                            role = Role.Switch,
                                            onValueChange = onToggleAutoSemanticIndex,
                                        )
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_semantic_auto_index_toggle),
                                        color = colors.text,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                    )
                                    SettingsSwitch(checked = autoSemanticIndex)
                                }
                            }
                            if (showInterior) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .toggleable(
                                            value = semanticIncludeInteriorPages,
                                            role = Role.Switch,
                                            onValueChange = onToggleSemanticInteriorPages,
                                        )
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_semantic_interior_pages_toggle),
                                        color = colors.text,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                    )
                                    SettingsSwitch(checked = semanticIncludeInteriorPages)
                                }
                            }
                        } else if (!semRunning) {
                            Text(
                                text = stringResource(Res.string.comic_semantic_section_hint),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.sp),
                            )
                        }
                    }
                }

                // 3. Duplicates card
                if (onOpenDuplicates != null) {
                    val dupShape = RoundedCornerShape(12.dp)
                    val hasDups = duplicateSummary.groups.isNotEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(dupShape)
                            .background(colors.insetBg)
                            .border(1.dp, if (hasDups) colors.accent.copy(alpha = 0.40f) else colors.cardBorder, dupShape)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_duplicates_section_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (hasDups) {
                                    stringResource(
                                        Res.string.comic_duplicates_summary,
                                        duplicateSummary.groups.size,
                                        formatComicBytes(duplicateSummary.totalReclaimableBytes),
                                    )
                                } else {
                                    stringResource(Res.string.comic_duplicates_none)
                                },
                                color = if (hasDups) colors.accent else colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                            )
                        }
                        if (hasDups) {
                            OutlinedButton(
                                onClick = onOpenDuplicates,
                                shape = RoundedCornerShape(CornerShapeInSize),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_duplicates_review),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }

                // 4. Ignored continue-reading entries
                if (ignoredContinueEntries.isNotEmpty() && (onRestoreIgnoredContinue != null || onUnignoreContinue != null)) {
                    var ignoredExpanded by remember { mutableStateOf(false) }
                    val ignShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ignShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, ignShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { ignoredExpanded = !ignoredExpanded }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (ignoredExpanded) ActionbarIconPack.ChevronDown else ActionbarIconPack.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_continue_ignored_count, ignoredContinueEntries.size),
                                    color = colors.text,
                                    style = NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                            if (onRestoreIgnoredContinue != null && ignoredContinueEntries.size > 1) {
                                TextButton(
                                    onClick = onRestoreIgnoredContinue,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_continue_ignored_restore_all),
                                        color = colors.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            } else if (onRestoreIgnoredContinue != null && onUnignoreContinue == null) {
                                OutlinedButton(
                                    onClick = onRestoreIgnoredContinue,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_continue_restore_ignored),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(visible = ignoredExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HorizontalDivider(color = colors.dividerSoft)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (entry in ignoredContinueEntries) {
                                        val rowShape = RoundedCornerShape(8.dp)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(rowShape)
                                                .background(colors.cardBg)
                                                .border(1.dp, colors.cardBorder, rowShape)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            val thumbShape = RoundedCornerShape(4.dp)
                                            Box(
                                                modifier = Modifier
                                                    .width(28.dp)
                                                    .aspectRatio(2f / 3f)
                                                    .clip(thumbShape)
                                                    .background(colors.insetBg)
                                                    .border(0.75.dp, colors.cardBorder, thumbShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (!entry.coverPosterPath.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = entry.coverPosterPath,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                                                    )
                                                } else {
                                                    Text(
                                                        text = entry.title.take(1).uppercase(),
                                                        color = colors.textMuted,
                                                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                            ) {
                                                Text(
                                                    text = entry.title,
                                                    color = if (entry.isMissing) colors.textMuted else colors.text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                                )
                                                val sub = entry.subtitle
                                                if (!sub.isNullOrBlank()) {
                                                    Text(
                                                        text = sub,
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                                    )
                                                }
                                            }
                                            if (onUnignoreContinue != null) {
                                                OutlinedButton(
                                                    onClick = { onUnignoreContinue(entry.ignoreKey) },
                                                    shape = RoundedCornerShape(CornerShapeInSize),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.height(30.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(Res.string.comic_continue_restore_ignored),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4b. Google Drive cloud backing card
                if (driveSignedIn && onToggleAutoBackOngoingReading != null) {
                    val driveCardShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(driveCardShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, driveCardShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Cloud,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(Res.string.comic_drive_section_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                        Text(
                            text = stringResource(Res.string.comic_drive_section_hint),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .toggleable(
                                    value = autoBackOngoingReading,
                                    role = Role.Switch,
                                    onValueChange = onToggleAutoBackOngoingReading,
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_drive_auto_back_toggle),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            SettingsSwitch(checked = autoBackOngoingReading)
                        }
                        if (driveActiveUploadProgress != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(Res.string.comic_drive_uploading_label),
                                    color = colors.accent,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                )
                                LinearProgressIndicator(
                                    progress = { driveActiveUploadProgress.coerceIn(0f, 1f) },
                                    color = colors.accent,
                                    trackColor = colors.cardBorder,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Text(
                            text = if (driveBackedCount == 0 && driveRequestedCount == 0) {
                                stringResource(Res.string.comic_drive_status_empty)
                            } else {
                                stringResource(
                                    Res.string.comic_drive_status_summary,
                                    driveBackedCount,
                                    formatComicByteSize(driveBackedBytes),
                                    driveRequestedCount,
                                )
                            },
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                        )
                        if (driveCloudItems.isNotEmpty()) {
                            val readGreen = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF4CC38A) else androidx.compose.ui.graphics.Color(0xFF1E7E4B)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.cardBg)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (row in driveCloudItems.take(12)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val statusColor = when (row.status) {
                                            DriveCloudItemStatus.AVAILABLE -> readGreen
                                            DriveCloudItemStatus.UPLOADING, DriveCloudItemStatus.WAITING_DISK -> colors.accent
                                            DriveCloudItemStatus.FAILED -> colors.error
                                            DriveCloudItemStatus.QUEUED_LOCAL -> colors.textMuted
                                        }
                                        val statusLabel = when (row.status) {
                                            DriveCloudItemStatus.AVAILABLE -> stringResource(Res.string.comic_drive_badge_available)
                                            DriveCloudItemStatus.UPLOADING -> stringResource(
                                                Res.string.comic_drive_badge_uploading,
                                                ((row.uploadProgress ?: 0f) * 100f).toInt().coerceIn(0, 99),
                                            )
                                            DriveCloudItemStatus.QUEUED_LOCAL -> stringResource(Res.string.comic_drive_status_queued)
                                            DriveCloudItemStatus.WAITING_DISK -> stringResource(Res.string.comic_drive_waiting_disk)
                                            DriveCloudItemStatus.FAILED -> stringResource(Res.string.comic_drive_status_failed)
                                        }
                                        val originTag = stringResource(
                                            if (row.isManualRequest) Res.string.comic_drive_tag_requested
                                            else Res.string.comic_drive_tag_ongoing,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.title,
                                                color = colors.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                            )
                                            val meta = buildList {
                                                add(originTag)
                                                row.sizeBytes?.takeIf { it > 0L }?.let { add(formatComicByteSize(it)) }
                                                row.errorReason?.takeIf { it.isNotBlank() && row.status == DriveCloudItemStatus.FAILED }?.let(::add)
                                            }.joinToString(" · ")
                                            Text(
                                                text = meta,
                                                color = if (row.status == DriveCloudItemStatus.FAILED) colors.error else colors.textHint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(statusColor.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = statusLabel,
                                                color = statusColor,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                            )
                                        }
                                        if (row.isManualRequest && onCancelDriveRequest != null) {
                                            NoteeIconButton(
                                                icon = NoteeIconPack.X,
                                                onClick = { onCancelDriveRequest(row.comicKey) },
                                                tooltip = Res.string.comic_drive_cancel_request,
                                                size = 22.dp,
                                                iconSize = 12.dp,
                                                tint = colors.textMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onSyncDriveCloudNow != null) {
                                OutlinedButton(
                                    onClick = onSyncDriveCloudNow,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_drive_sync_now),
                                        color = colors.text,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                            if (onClearDriveCloudFiles != null && (driveBackedCount > 0 || driveRequestedCount > 0)) {
                                TextButton(onClick = onClearDriveCloudFiles) {
                                    Text(
                                        text = stringResource(Res.string.comic_drive_clear_all),
                                        color = colors.error,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = colors.dividerSoft)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(Res.string.comic_drive_covers_heading),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (coverSyncStatus.isRunning) {
                                    stringResource(Res.string.comic_drive_covers_syncing)
                                } else {
                                    stringResource(
                                        Res.string.comic_drive_covers_summary,
                                        coverSyncStatus.remoteCoverCount,
                                        coverSyncStatus.remotePackCount,
                                        coverSyncStatus.localCoverCount,
                                    )
                                },
                                color = if (coverSyncStatus.isRunning) colors.accent else colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                            )
                            if (coverSyncStatus.isRunning) {
                                LinearProgressIndicator(
                                    color = colors.accent,
                                    trackColor = colors.cardBorder,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val coverError = coverSyncStatus.lastError
                            if (!coverError.isNullOrBlank()) {
                                Text(
                                    text = coverError,
                                    color = colors.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 10.5.sp),
                                )
                            }
                            if (onSyncCoversNow != null) {
                                OutlinedButton(
                                    onClick = onSyncCoversNow,
                                    enabled = !coverSyncStatus.isRunning,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_drive_covers_sync_now),
                                        color = if (coverSyncStatus.isRunning) colors.textHint else colors.text,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                        }
                    }
                }

                // 4b. Hidden titles (« Masqués ») card — shows zero counts/titles when locked
                if (onRequestRevealHidden != null || onLockHidden != null) {
                    val hiddenShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(hiddenShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, hiddenShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = ComicEyeOffIcon,
                                contentDescription = null,
                                tint = if (isHiddenUnlocked) colors.accent else colors.textMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(Res.string.comic_hidden_section_title),
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f),
                            )
                            if (isHiddenUnlocked && onLockHidden != null) {
                                OutlinedButton(
                                    onClick = onLockHidden,
                                    shape = RoundedCornerShape(CornerShapeInSize),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_hidden_lock_now),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(
                                if (isHiddenUnlocked) Res.string.comic_hidden_unlocked_status
                                else Res.string.comic_hidden_section_hint,
                            ),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                        )
                        if (!isHiddenUnlocked) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (hiddenNeedsPasswordSetup && onOpenHiddenPasswordDialog != null) {
                                    OutlinedButton(
                                        onClick = { onOpenHiddenPasswordDialog(ComicHiddenPasswordDialogMode.Setup) },
                                        shape = RoundedCornerShape(CornerShapeInSize),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.lock_settings_set),
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                } else if (onRequestRevealHidden != null) {
                                    OutlinedButton(
                                        onClick = onRequestRevealHidden,
                                        shape = RoundedCornerShape(CornerShapeInSize),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_hidden_reveal_button),
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                            }
                        } else {
                            if (hiddenSystemKind != null && onToggleHiddenSystemUnlock != null) {
                                val canToggleOff = hiddenHasPassword
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .let { mod ->
                                            if (hiddenSystemUnlockEnabled && !canToggleOff) mod
                                            else mod.toggleable(
                                                value = hiddenSystemUnlockEnabled,
                                                role = Role.Switch,
                                                onValueChange = onToggleHiddenSystemUnlock,
                                            ).pointerHoverIcon(PointerIcon.Hand)
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(hiddenSystemKind.switchLabel),
                                        color = colors.text,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                    )
                                    SettingsSwitch(checked = hiddenSystemUnlockEnabled)
                                }
                            }
                            if (onOpenHiddenPasswordDialog != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (hiddenHasPassword) Res.string.comic_hidden_password_set_label
                                            else Res.string.comic_hidden_password_none_label,
                                        ),
                                        color = colors.textMuted,
                                        style = NoteeStyle().copy(fontSize = 12.sp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!hiddenHasPassword) {
                                        TextButton(onClick = { onOpenHiddenPasswordDialog(ComicHiddenPasswordDialogMode.Setup) }) {
                                            Text(
                                                text = stringResource(Res.string.lock_settings_set),
                                                color = colors.accent,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                    } else {
                                        TextButton(onClick = { onOpenHiddenPasswordDialog(ComicHiddenPasswordDialogMode.Change) }) {
                                            Text(
                                                text = stringResource(Res.string.lock_settings_change),
                                                color = colors.accent,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                        if (hiddenSystemKind != null) {
                                            TextButton(onClick = { onOpenHiddenPasswordDialog(ComicHiddenPasswordDialogMode.Remove) }) {
                                                Text(
                                                    text = stringResource(Res.string.lock_settings_remove),
                                                    color = colors.error,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.dividerSoft)
                            if (hiddenRules.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.comic_hidden_empty_rules),
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp),
                                )
                            } else if (hiddenRules.size <= 8) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (rule in hiddenRules) {
                                        ComicHiddenRuleRow(
                                            rule = rule,
                                            onUnhide = onUnhideRule?.let { fn -> { fn(rule.key) } },
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(hiddenRules, key = { it.key }) { rule ->
                                        ComicHiddenRuleRow(
                                            rule = rule,
                                            onUnhide = onUnhideRule?.let { fn -> { fn(rule.key) } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. JSON backup card
                if (onExportBackup != null || onImportBackup != null) {
                    val backupShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(backupShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, backupShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_backup_section_title),
                            color = colors.text,
                            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = stringResource(Res.string.comic_backup_section_hint),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onExportBackup != null) {
                                TextButton(
                                    enabled = !backupBusy,
                                    onClick = {
                                        backupBusy = true
                                        backupStatusText = null
                                        backupImportedCount = null
                                        scope.launch {
                                            val ok = runCatching { onExportBackup() }.getOrDefault(false)
                                            if (ok) {
                                                backupStatusText = exportOkMsg
                                                backupStatusIsError = false
                                            }
                                            backupBusy = false
                                        }
                                    },
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_backup_export),
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            if (onImportBackup != null) {
                                TextButton(
                                    enabled = !backupBusy,
                                    onClick = {
                                        backupBusy = true
                                        backupStatusText = null
                                        backupImportedCount = null
                                        scope.launch {
                                            when (val result = runCatching { onImportBackup() }.getOrElse { ComicBackupImportResult.Invalid }) {
                                                ComicBackupImportResult.Cancelled -> Unit
                                                ComicBackupImportResult.Invalid -> {
                                                    backupStatusText = importInvalidMsg
                                                    backupStatusIsError = true
                                                }
                                                is ComicBackupImportResult.Imported -> {
                                                    backupImportedCount = result.count
                                                    backupStatusIsError = false
                                                }
                                            }
                                            backupBusy = false
                                        }
                                    },
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_backup_import),
                                        color = colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        val importedCount = backupImportedCount
                        if (backupStatusText != null || importedCount != null) {
                            Text(
                                text = if (importedCount != null) {
                                    stringResource(Res.string.comic_backup_import_ok, importedCount)
                                } else {
                                    backupStatusText.orEmpty()
                                },
                                color = if (backupStatusIsError) colors.error else colors.accent,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.dividerSoft)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.comic_library_done),
                        color = colors.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicHiddenRuleRow(
    rule: ComicHiddenRuleDto,
    onUnhide: (() -> Unit)?,
) {
    val colors = Notee.colors
    val kindLabel = stringResource(
        when (hiddenRuleKindOf(rule.key)) {
            ComicHiddenRuleKind.SOURCE, ComicHiddenRuleKind.FOLDER ->
                Res.string.comic_hidden_kind_collection
            ComicHiddenRuleKind.SERIES ->
                Res.string.comic_hidden_kind_series
            ComicHiddenRuleKind.COMIC ->
                Res.string.comic_hidden_kind_comic
        },
    )
    val rowShape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, rowShape)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rule.label.ifBlank { rule.key },
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            )
            Text(
                text = kindLabel,
                color = colors.textMuted,
                maxLines = 1,
                style = NoteeStyle().copy(fontSize = 10.5.sp),
            )
        }
        if (onUnhide != null) {
            TextButton(onClick = onUnhide) {
                Text(
                    text = stringResource(Res.string.comic_hidden_unhide),
                    color = colors.accent,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun ComicSourceRow(
    source: ComicExternalSource,
    displayPath: String,
    enabled: Boolean,
    onRescan: () -> Unit,
    onRemove: () -> Unit,
    isHiddenUnlocked: Boolean = false,
    onToggleRevealHidden: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(10.dp)
    val isCloud = source.isCloudSynced
    val isLan = source.isLanRemote
    val isRemote = isCloud || isLan
    val borderColor = if (isRemote || source.isAccessible) colors.cardBorder else colors.error.copy(alpha = 0.5f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.insetBg)
            .border(1.dp, borderColor, shape)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when {
                    isLan -> ActionbarIconPack.Link
                    isCloud -> ActionbarIconPack.Cloud
                    source.isAccessible -> ActionbarIconPack.Folder
                    else -> ActionbarIconPack.AlertTriangle
                },
                contentDescription = null,
                tint = if (isRemote || source.isAccessible) colors.accent else colors.error,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = source.displayName,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = when {
                        isLan -> stringResource(Res.string.comic_sources_lan_remote_subtitle)
                        isCloud -> stringResource(Res.string.comic_sources_cloud_catalog_subtitle)
                        else -> displayPath
                    },
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
            val isInitialScanning = !isRemote && source.itemCount == 0 && source.lastScannedAtMillis == 0L && !enabled
            Text(
                text = if (isInitialScanning) "…" else stringResource(Res.string.comic_sources_item_count, source.itemCount),
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            )
            if (!isRemote) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Refresh,
                    onClick = { if (enabled) onRescan() },
                    tooltip = Res.string.comic_sources_rescan_all,
                    size = 32.dp,
                    iconSize = 16.dp,
                    tint = if (enabled) colors.icon else colors.textHint,
                )
            }
            if (onToggleRevealHidden != null) {
                NoteeIconButton(
                    icon = if (isHiddenUnlocked) ActionbarIconPack.Eye else ComicEyeOffIcon,
                    onClick = onToggleRevealHidden,
                    tooltip = if (isHiddenUnlocked) Res.string.comic_hidden_lock_now else Res.string.comic_hidden_reveal_button,
                    size = 32.dp,
                    iconSize = 15.dp,
                    tint = if (isHiddenUnlocked) colors.accent else colors.textMuted,
                )
            }
            if (!isLan) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Trash,
                    onClick = onRemove,
                    tooltip = Res.string.comic_sources_remove,
                    size = 32.dp,
                    iconSize = 16.dp,
                    tint = colors.error,
                )
            }
        }

        if (!isRemote && !source.isAccessible) {
            Text(
                text = stringResource(Res.string.comic_sources_unavailable),
                color = colors.error,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                modifier = Modifier.padding(start = 26.dp),
            )
        }
    }
}
