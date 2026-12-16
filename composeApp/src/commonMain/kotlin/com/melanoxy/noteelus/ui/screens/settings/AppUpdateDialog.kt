package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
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
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.data.update.isReadyToInstallManual
import com.melanoxy.noteelus.data.update.isReadyToRestart
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.CircleArrowUp
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.settings_close
import noteelus.composeapp.generated.resources.update_banner_action
import noteelus.composeapp.generated.resources.update_banner_install
import noteelus.composeapp.generated.resources.update_banner_ready
import noteelus.composeapp.generated.resources.update_banner_ready_manual
import noteelus.composeapp.generated.resources.update_banner_restart
import noteelus.composeapp.generated.resources.update_banner_title
import noteelus.composeapp.generated.resources.update_dialog_android_permission
import noteelus.composeapp.generated.resources.update_dialog_applying_silent
import noteelus.composeapp.generated.resources.update_dialog_cancel
import noteelus.composeapp.generated.resources.update_dialog_download_install
import noteelus.composeapp.generated.resources.update_dialog_download_website
import noteelus.composeapp.generated.resources.update_dialog_downloading
import noteelus.composeapp.generated.resources.update_dialog_downloading_indeterminate
import noteelus.composeapp.generated.resources.update_dialog_hint_android
import noteelus.composeapp.generated.resources.update_dialog_hint_ios
import noteelus.composeapp.generated.resources.update_dialog_hint_mac
import noteelus.composeapp.generated.resources.update_dialog_hint_windows
import noteelus.composeapp.generated.resources.update_dialog_install_now
import noteelus.composeapp.generated.resources.update_dialog_installing
import noteelus.composeapp.generated.resources.update_dialog_later
import noteelus.composeapp.generated.resources.update_dialog_ready
import noteelus.composeapp.generated.resources.update_dialog_ready_silent
import noteelus.composeapp.generated.resources.update_dialog_release_notes
import noteelus.composeapp.generated.resources.update_dialog_restart_to_update
import noteelus.composeapp.generated.resources.update_dialog_retry
import noteelus.composeapp.generated.resources.update_dialog_title
import noteelus.composeapp.generated.resources.update_dialog_version_transition
import noteelus.composeapp.generated.resources.update_drawer_action
import noteelus.composeapp.generated.resources.update_drawer_ready
import noteelus.composeapp.generated.resources.update_drawer_title
import noteelus.composeapp.generated.resources.update_error_check
import noteelus.composeapp.generated.resources.update_error_download
import noteelus.composeapp.generated.resources.update_error_install
import noteelus.composeapp.generated.resources.update_error_integrity
import noteelus.composeapp.generated.resources.update_error_untrusted
import noteelus.composeapp.generated.resources.update_pill_available
import noteelus.composeapp.generated.resources.update_pill_downloading
import noteelus.composeapp.generated.resources.update_pill_downloading_indeterminate
import noteelus.composeapp.generated.resources.update_pill_install
import noteelus.composeapp.generated.resources.update_pill_ready
import noteelus.composeapp.generated.resources.update_pill_tooltip
import noteelus.composeapp.generated.resources.update_settings_card_title_available
import noteelus.composeapp.generated.resources.update_settings_card_title_ready
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

val LocalAppUpdater = compositionLocalOf<AppUpdater?> { null }

/**
 * Tracks active inline update surfaces (such as Settings or the mobile navigation drawer) so the
 * global floating [AppUpdateBanner] hides whenever another update callout is already on screen.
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
                        Text(
                            text = stringResource(Res.string.update_dialog_version_transition, updater.currentVersion, activeUpdate.version),
                            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        )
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

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.update_dialog_release_notes),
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
            Text(
                text = stringResource(titleRes, version),
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
fun AppUpdateTitleBarPill(
    modifier: Modifier = Modifier,
    appUpdater: AppUpdater? = LocalAppUpdater.current,
) {
    if (appUpdater == null) return
    val state by appUpdater.state.collectAsState()
    AppUpdateTitleBarPillContent(
        state = state,
        onClick = { appUpdater.requestOpenDialog() },
        modifier = modifier,
    )
}

@Composable
fun AppUpdateTitleBarPillContent(
    state: AppUpdateState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val update = state.advertisedUpdate ?: return
    val label = when {
        state.isReadyToRestart -> stringResource(Res.string.update_pill_ready, update.version)
        state.isReadyToInstallManual -> stringResource(Res.string.update_pill_install, update.version)
        state is AppUpdateState.Downloading -> {
            val total = state.totalBytes
            if (total != null && total > 0L) {
                val pct = ((state.downloadedBytes.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
                stringResource(Res.string.update_pill_downloading, pct)
            } else {
                stringResource(Res.string.update_pill_downloading_indeterminate)
            }
        }
        else -> stringResource(Res.string.update_pill_available, update.version)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val baseAlpha = if (Notee.colors.isDark) 0.24f else 0.14f
    val bgAlpha = if (isHovered) baseAlpha + 0.10f else baseAlpha
    val borderAlpha = if (isHovered) 0.72f else 0.48f
    val shape = RoundedCornerShape(11.dp)

    NoteeTooltip(labelResourceId = Res.string.update_pill_tooltip) {
        Row(
            modifier = modifier
                .height(22.dp)
                .clip(shape)
                .background(Notee.colors.accent.copy(alpha = bgAlpha))
                .border(1.dp, Notee.colors.accent.copy(alpha = borderAlpha), shape)
                .hoverable(interactionSource)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = ActionbarIconPack.CircleArrowUp,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                maxLines = 1,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.accent,
                ),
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
fun AppUpdateDrawerCard(
    modifier: Modifier = Modifier,
    appUpdater: AppUpdater? = LocalAppUpdater.current,
    onBeforeOpen: () -> Unit = {},
) {
    if (appUpdater == null) return
    val state by appUpdater.state.collectAsState()
    AppUpdateDrawerCardContent(
        state = state,
        currentVersion = appUpdater.currentVersion,
        onOpenUpdate = {
            onBeforeOpen()
            appUpdater.requestOpenDialog()
        },
        modifier = modifier,
    )
}

@Composable
fun AppUpdateDrawerCardContent(
    state: AppUpdateState,
    currentVersion: String?,
    onOpenUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val update = state.advertisedUpdate ?: return
    val shape = RoundedCornerShape(10.dp)
    val tintAlpha = if (Notee.colors.isDark) 0.14f else 0.08f
    val title = if (state is AppUpdateState.ReadyToInstall) {
        stringResource(Res.string.update_drawer_ready, update.version)
    } else {
        stringResource(Res.string.update_drawer_title, update.version)
    }
    val subtitle = when (state) {
        is AppUpdateState.Downloading -> downloadingLabel(state)
        else -> currentVersion?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.update_dialog_version_transition, it, update.version)
        } ?: update.summary
    }
    val actionRes = when {
        state.isReadyToRestart -> Res.string.update_banner_restart
        state.isReadyToInstallManual -> Res.string.update_banner_install
        else -> Res.string.update_drawer_action
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.cardBg)
            .background(Notee.colors.accent.copy(alpha = tintAlpha))
            .border(1.dp, Notee.colors.accent.copy(alpha = 0.50f), shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onOpenUpdate)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Notee.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.CircleArrowUp,
                contentDescription = null,
                tint = Notee.colors.onAccent,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        UpdateSolidActionButton(
            text = stringResource(actionRes),
            onClick = onOpenUpdate,
        )
    }
}

@Composable
fun SettingsUpdateCalloutCard(
    appUpdater: AppUpdater,
    onOpenUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by appUpdater.state.collectAsState()
    SettingsUpdateCalloutCardContent(
        currentVersion = appUpdater.currentVersion,
        state = state,
        onOpenUpdate = onOpenUpdate,
        onPrimaryAction = {
            if (state.isReadyToRestart || state.isReadyToInstallManual) {
                appUpdater.installDownloaded()
            } else {
                onOpenUpdate()
            }
        },
        modifier = modifier,
    )
}

@Composable
fun SettingsUpdateCalloutCardContent(
    currentVersion: String,
    state: AppUpdateState,
    onOpenUpdate: () -> Unit,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val update = state.advertisedUpdate ?: return
    val shape = RoundedCornerShape(10.dp)
    val tintAlpha = if (Notee.colors.isDark) 0.14f else 0.08f
    val titleRes = if (state is AppUpdateState.ReadyToInstall) {
        Res.string.update_settings_card_title_ready
    } else {
        Res.string.update_settings_card_title_available
    }
    val actionRes = when {
        state.isReadyToRestart -> Res.string.update_banner_restart
        state.isReadyToInstallManual -> Res.string.update_banner_install
        else -> Res.string.update_banner_action
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.cardBg)
            .background(Notee.colors.accent.copy(alpha = tintAlpha))
            .border(1.25.dp, Notee.colors.accent.copy(alpha = 0.55f), shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onOpenUpdate)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Notee.colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.CircleArrowUp,
                    contentDescription = null,
                    tint = Notee.colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(Res.string.update_dialog_version_transition, currentVersion, update.version),
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        update.summary?.let { summary ->
            Text(
                text = summary,
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (state is AppUpdateState.Downloading) {
            val total = state.totalBytes
            Text(
                text = downloadingLabel(state),
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
            )
            if (total != null && total > 0L) {
                LinearProgressIndicator(
                    progress = { (state.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = Notee.colors.accent,
                    trackColor = Notee.colors.border,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = Notee.colors.accent,
                    trackColor = Notee.colors.border,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            UpdateSolidActionButton(
                text = stringResource(actionRes),
                onClick = onPrimaryAction,
            )
        }
    }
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

@Composable
private fun downloadingLabel(state: AppUpdateState.Downloading): String {
    val total = state.totalBytes
    return if (total != null && total > 0L) {
        val pct = ((state.downloadedBytes.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val detail = "${formatMegabytes(state.downloadedBytes)} / ${formatMegabytes(total)} ($pct%)"
        stringResource(Res.string.update_dialog_downloading, detail)
    } else {
        stringResource(Res.string.update_dialog_downloading_indeterminate)
    }
}

private fun platformUpdateHint(platformKey: UpdatePlatformKey): StringResource? = when (platformKey) {
    UpdatePlatformKey.MAC_APPLE_SILICON, UpdatePlatformKey.MAC_INTEL -> Res.string.update_dialog_hint_mac
    UpdatePlatformKey.WINDOWS -> Res.string.update_dialog_hint_windows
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
