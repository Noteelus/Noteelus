package com.melanoxy.noteelus.feature.shell.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.update.AppUpdateState
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.AvailableUpdate
import com.melanoxy.noteelus.data.update.DOWNLOAD_PAGE_URL
import com.melanoxy.noteelus.data.update.UpdateErrorKind
import com.melanoxy.noteelus.data.update.UpdatePlatformKey
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CircleArrowUp
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.core.resources.update_badge_beta
import com.melanoxy.noteelus.core.resources.update_banner_action
import com.melanoxy.noteelus.core.resources.update_banner_install
import com.melanoxy.noteelus.core.resources.update_banner_ready
import com.melanoxy.noteelus.core.resources.update_banner_ready_manual
import com.melanoxy.noteelus.core.resources.update_banner_restart
import com.melanoxy.noteelus.core.resources.update_banner_title
import com.melanoxy.noteelus.core.resources.update_dialog_android_permission
import com.melanoxy.noteelus.core.resources.update_dialog_applying_silent
import com.melanoxy.noteelus.core.resources.update_dialog_cancel
import com.melanoxy.noteelus.core.resources.update_dialog_download_install
import com.melanoxy.noteelus.core.resources.update_dialog_download_website
import com.melanoxy.noteelus.core.resources.update_dialog_downloading
import com.melanoxy.noteelus.core.resources.update_dialog_downloading_indeterminate
import com.melanoxy.noteelus.core.resources.update_dialog_hint_android
import com.melanoxy.noteelus.core.resources.update_dialog_hint_ios
import com.melanoxy.noteelus.core.resources.update_dialog_hint_linux
import com.melanoxy.noteelus.core.resources.update_dialog_hint_mac
import com.melanoxy.noteelus.core.resources.update_dialog_hint_windows
import com.melanoxy.noteelus.core.resources.update_dialog_install_now
import com.melanoxy.noteelus.core.resources.update_dialog_installing
import com.melanoxy.noteelus.core.resources.update_dialog_later
import com.melanoxy.noteelus.core.resources.update_dialog_ready
import com.melanoxy.noteelus.core.resources.update_dialog_ready_silent
import com.melanoxy.noteelus.core.resources.update_dialog_release_notes
import com.melanoxy.noteelus.core.resources.update_dialog_restart_to_update
import com.melanoxy.noteelus.core.resources.update_dialog_retry
import com.melanoxy.noteelus.core.resources.update_dialog_title
import com.melanoxy.noteelus.core.resources.update_dialog_version_transition
import com.melanoxy.noteelus.core.resources.update_error_check
import com.melanoxy.noteelus.core.resources.update_error_download
import com.melanoxy.noteelus.core.resources.update_error_install
import com.melanoxy.noteelus.core.resources.update_error_integrity
import com.melanoxy.noteelus.core.resources.update_error_untrusted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

val LocalAppUpdater = compositionLocalOf<AppUpdater?> { null }

/**
 * Tracks active overlays (such as full-screen mobile Settings, the mobile navigation drawer, or
 * [AppUpdateDialog]) where the global floating [AppUpdateBanner] should hide so it never overlaps
 * top-bar controls or the update dialog itself.
 */
@Stable
class AppUpdateBannerHostState {
    private val suppressors = mutableStateListOf<Any>()

    val isSuppressed: Boolean
        get() = suppressors.isNotEmpty()

    internal fun addSuppressor(token: Any) {
        if (token !in suppressors) suppressors.add(token)
    }

    internal fun removeSuppressor(token: Any) {
        suppressors.remove(token)
    }
}

val LocalAppUpdateBannerHost = compositionLocalOf<AppUpdateBannerHostState?> { null }

@Composable
fun SuppressAppUpdateBanner(active: Boolean = true) {
    val host = LocalAppUpdateBannerHost.current ?: return
    if (!active) return
    val token = remember { Any() }
    DisposableEffect(host, token) {
        host.addSuppressor(token)
        onDispose { host.removeSuppressor(token) }
    }
}

@Composable
fun AppUpdateDialog(updater: AppUpdater, onDismiss: () -> Unit) {
    SuppressAppUpdateBanner()
    val state by updater.state.collectAsState()
    val uriHandler = LocalUriHandler.current

    val activeUpdate: AvailableUpdate? = when (val s = state) {
        is AppUpdateState.Available -> s.update
        is AppUpdateState.Downloading -> s.update
        is AppUpdateState.ReadyToInstall -> s.update
        is AppUpdateState.Installing -> s.update
        is AppUpdateState.Error -> s.update
        else -> null
    }

    val confirmRes: StringResource?
    val dismissRes: StringResource?
    val additionalRes: StringResource?
    val onConfirm: () -> Unit
    val onDismissAction: () -> Unit
    val onAdditional: () -> Unit

    when (val s = state) {
        is AppUpdateState.Available -> {
            if (s.update.canInstallInApp) {
                confirmRes = Res.string.update_dialog_download_install
                onConfirm = { updater.downloadAndInstall() }
            } else {
                confirmRes = Res.string.update_dialog_download_website
                onConfirm = {
                    runCatching { uriHandler.openUri(DOWNLOAD_PAGE_URL) }
                    onDismiss()
                }
            }
            dismissRes = Res.string.update_dialog_later
            onDismissAction = {
                updater.dismissBanner()
                onDismiss()
            }
            additionalRes = null
            onAdditional = {}
        }
        is AppUpdateState.Downloading -> {
            confirmRes = null
            onConfirm = {}
            dismissRes = Res.string.update_dialog_cancel
            onDismissAction = {
                updater.cancelDownload()
                onDismiss()
            }
            additionalRes = null
            onAdditional = {}
        }
        is AppUpdateState.Installing -> {
            confirmRes = null
            onConfirm = {}
            dismissRes = Res.string.settings_close
            onDismissAction = onDismiss
            additionalRes = null
            onAdditional = {}
        }
        is AppUpdateState.ReadyToInstall -> {
            if (s.isSilentInstallReady) {
                confirmRes = Res.string.update_dialog_restart_to_update
                onConfirm = { updater.installDownloaded() }
                dismissRes = Res.string.update_dialog_later
                onDismissAction = {
                    updater.dismissBanner()
                    onDismiss()
                }
            } else {
                confirmRes = Res.string.update_dialog_install_now
                onConfirm = { updater.installDownloaded() }
                dismissRes = Res.string.settings_close
                onDismissAction = onDismiss
            }
            additionalRes = null
            onAdditional = {}
        }
        is AppUpdateState.Error -> {
            val u = s.update
            if (u != null && u.canInstallInApp && s.kind != UpdateErrorKind.UntrustedUrl) {
                confirmRes = Res.string.update_dialog_retry
                onConfirm = { updater.downloadAndInstall() }
                additionalRes = Res.string.update_dialog_download_website
                onAdditional = { runCatching { uriHandler.openUri(DOWNLOAD_PAGE_URL) } }
            } else if (u != null) {
                confirmRes = Res.string.update_dialog_download_website
                onConfirm = {
                    runCatching { uriHandler.openUri(DOWNLOAD_PAGE_URL) }
                    onDismiss()
                }
                additionalRes = null
                onAdditional = {}
            } else {
                confirmRes = Res.string.update_dialog_retry
                onConfirm = { updater.checkNow() }
                additionalRes = null
                onAdditional = {}
            }
            dismissRes = Res.string.settings_close
            onDismissAction = onDismiss
        }
        else -> {
            confirmRes = Res.string.settings_close
            onConfirm = onDismiss
            dismissRes = null
            onDismissAction = onDismiss
            additionalRes = null
            onAdditional = {}
        }
    }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.update_dialog_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = dismissRes,
        onDismissRequest = onDismissAction,
        confirmTextResourceId = confirmRes,
        onConfirmation = onConfirm,
        additionalButtonTextResourceId = additionalRes,
        onAdditionalButtonClicked = onAdditional,
        maxWidth = 440.dp,
        showCloseButton = true,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                if (activeUpdate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.update_dialog_version_transition, updater.currentVersion, activeUpdate.version),
                                style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                            )
                            if (activeUpdate.isBeta) UpdateBetaBadge()
                        }
                        activeUpdate.publishedAt?.let { date ->
                            Text(
                                text = date,
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                            )
                        }
                    }

                    activeUpdate.summary?.let { summary ->
                        Text(
                            text = summary,
                            style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                        )
                    }

                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.update_dialog_release_notes),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Notee.colors.accent,
                                textDecoration = TextDecoration.Underline,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { runCatching { uriHandler.openUri(activeUpdate.releaseNotesUrl) } }
                                .padding(vertical = 2.dp),
                        )
                        if (activeUpdate.canInstallInApp) {
                            Text(
                                text = stringResource(Res.string.update_dialog_download_website),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.accent,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { runCatching { uriHandler.openUri(DOWNLOAD_PAGE_URL) } }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                when (val s = state) {
                    is AppUpdateState.Downloading -> {
                        val total = s.totalBytes
                        val progressText = if (total != null && total > 0L) {
                            val pct = ((s.downloadedBytes.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
                            val detail = "${formatMegabytes(s.downloadedBytes)} / ${formatMegabytes(total)} ($pct%)"
                            stringResource(Res.string.update_dialog_downloading, detail)
                        } else {
                            stringResource(Res.string.update_dialog_downloading_indeterminate)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerShapeInSize))
                                .background(Notee.colors.insetBg)
                                .padding(MediumPadding),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = progressText,
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                            )
                            if (total != null && total > 0L) {
                                LinearProgressIndicator(
                                    progress = { (s.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                    color = Notee.colors.accent,
                                    trackColor = Notee.colors.border,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                    color = Notee.colors.accent,
                                    trackColor = Notee.colors.border,
                                )
                            }
                        }
                    }
                    is AppUpdateState.Installing -> {
                        val installingRes = if (updater.platform.supportsSilentUpdate) {
                            Res.string.update_dialog_applying_silent
                        } else {
                            Res.string.update_dialog_installing
                        }
                        Text(
                            text = stringResource(installingRes),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.textMuted),
                        )
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        val messageRes = when {
                            s.needsInstallPermission -> Res.string.update_dialog_android_permission
                            s.isSilentInstallReady -> Res.string.update_dialog_ready_silent
                            else -> Res.string.update_dialog_ready
                        }
                        Text(
                            text = stringResource(messageRes),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.text),
                        )
                    }
                    is AppUpdateState.Error -> {
                        val errRes = when (s.kind) {
                            UpdateErrorKind.CheckFailed -> Res.string.update_error_check
                            UpdateErrorKind.DownloadFailed -> Res.string.update_error_download
                            UpdateErrorKind.IntegrityFailed -> Res.string.update_error_integrity
                            UpdateErrorKind.InstallFailed -> Res.string.update_error_install
                            UpdateErrorKind.UntrustedUrl -> Res.string.update_error_untrusted
                        }
                        Text(
                            text = stringResource(errRes),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error),
                        )
                    }
                    else -> Unit
                }

                platformUpdateHint(updater.platform.platformKey)?.let { hintRes ->
                    Text(
                        text = stringResource(hintRes),
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    )
                }
            }
        },
    )
}

@Composable
private fun UpdateBetaBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Notee.colors.accent.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.update_badge_beta),
            style = NoteeStyle().copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Notee.colors.accent,
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun AppUpdateBanner(
    version: String,
    onOpenUpdate: () -> Unit,
    onDismiss: () -> Unit,
    isReadyToRestart: Boolean = false,
    onRestartNow: (() -> Unit)? = null,
    isReadyToInstallManual: Boolean = false,
    onInstallNow: (() -> Unit)? = null,
    summary: String? = null,
    currentVersion: String? = null,
    isBeta: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val tintAlpha = if (Notee.colors.isDark) 0.14f else 0.08f
    val titleRes = when {
        isReadyToRestart -> Res.string.update_banner_ready
        isReadyToInstallManual -> Res.string.update_banner_ready_manual
        else -> Res.string.update_banner_title
    }
    val actionRes = when {
        isReadyToRestart -> Res.string.update_banner_restart
        isReadyToInstallManual -> Res.string.update_banner_install
        else -> Res.string.update_banner_action
    }
    val onAction: () -> Unit = when {
        isReadyToRestart -> (onRestartNow ?: onOpenUpdate)
        isReadyToInstallManual -> (onInstallNow ?: onOpenUpdate)
        else -> onOpenUpdate
    }
    val subtitleText = summary?.trim()?.takeIf { it.isNotEmpty() }
        ?: currentVersion?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.update_dialog_version_transition, it, version)
        }

    Row(
        modifier = modifier
            .shadow(8.dp, shape)
            .clip(shape)
            .background(Notee.colors.cardBg)
            .background(Notee.colors.accent.copy(alpha = tintAlpha))
            .border(1.25.dp, Notee.colors.accent.copy(alpha = 0.55f), shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onOpenUpdate)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Notee.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.CircleArrowUp,
                contentDescription = null,
                tint = Notee.colors.onAccent,
                modifier = Modifier.size(17.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(titleRes, version),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isBeta) UpdateBetaBadge()
            }
            if (subtitleText != null) {
                Text(
                    text = subtitleText,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        UpdateSolidActionButton(
            text = stringResource(actionRes),
            onClick = onAction,
        )

        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = stringResource(Res.string.settings_close),
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
fun AppUpdateBadgeDot(
    modifier: Modifier = Modifier,
    ringColor: Color = Notee.colors.cardBg,
) {
    Box(
        modifier = modifier
            .size(8.dp)
            .background(Notee.colors.accent, CircleShape)
            .border(1.5.dp, ringColor, CircleShape),
    )
}

@Composable
private fun UpdateSolidActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.accent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            maxLines = 1,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Notee.colors.onAccent,
            ),
        )
    }
}

private fun platformUpdateHint(platformKey: UpdatePlatformKey): StringResource? = when (platformKey) {
    UpdatePlatformKey.MAC_APPLE_SILICON, UpdatePlatformKey.MAC_INTEL -> Res.string.update_dialog_hint_mac
    UpdatePlatformKey.WINDOWS -> Res.string.update_dialog_hint_windows
    UpdatePlatformKey.LINUX_X64 -> Res.string.update_dialog_hint_linux
    UpdatePlatformKey.ANDROID -> Res.string.update_dialog_hint_android
    UpdatePlatformKey.IOS -> Res.string.update_dialog_hint_ios
    UpdatePlatformKey.UNSUPPORTED -> null
}

private fun formatMegabytes(bytes: Long): String {
    val tenths = ((bytes * 10.0) / (1024.0 * 1024.0)).roundToInt()
    val whole = tenths / 10
    val frac = tenths % 10
    return "$whole.$frac MB"
}
