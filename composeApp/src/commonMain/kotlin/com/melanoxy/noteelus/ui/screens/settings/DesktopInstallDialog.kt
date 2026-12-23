package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.update.DOWNLOAD_PAGE_URL
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.desktop_install_copied
import com.melanoxy.noteelus.core.resources.desktop_install_copy
import com.melanoxy.noteelus.core.resources.desktop_install_highlights
import com.melanoxy.noteelus.core.resources.desktop_install_open_page
import com.melanoxy.noteelus.core.resources.desktop_install_platforms
import com.melanoxy.noteelus.core.resources.desktop_install_share
import com.melanoxy.noteelus.core.resources.desktop_install_share_subject
import com.melanoxy.noteelus.core.resources.desktop_install_step_drive
import com.melanoxy.noteelus.core.resources.desktop_install_step_install
import com.melanoxy.noteelus.core.resources.desktop_install_step_open
import com.melanoxy.noteelus.core.resources.desktop_install_title
import com.melanoxy.noteelus.core.resources.settings_close
import org.jetbrains.compose.resources.stringResource

// The guide of Settings > Install on my computer: mobile/web counterpart to PhoneInstallDialog.
// Provides the official download link with share, copy, and open actions plus Drive sync guidance
// when this device is already connected to Google Drive.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopInstallDialog(
    driveConnected: Boolean = false,
    noteSharer: NoteSharer? = null,
    noteeManager: NoteeManager? = null,
    onDismiss: () -> Unit,
) {
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }

    val copiedMessage = stringResource(Res.string.desktop_install_copied)
    val shareSubject = stringResource(Res.string.desktop_install_share_subject)
    val stepOpen = stringResource(Res.string.desktop_install_step_open)
    val stepInstall = stringResource(Res.string.desktop_install_step_install)
    val stepDrive = stringResource(Res.string.desktop_install_step_drive)

    val copyLink: () -> Unit = {
        clipboardManager.setText(AnnotatedString(DOWNLOAD_PAGE_URL))
        copied = true
        noteeManager?.triggerNoteeSnackBar(NativeText.StringText(copiedMessage))
    }

    val canShareDirectly = noteSharer != null && !noteSharer.copiesToClipboard

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.desktop_install_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = null,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.settings_close,
        onConfirmation = onDismiss,
        maxWidth = 440.dp,
        showCloseButton = true,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                Text(
                    text = stringResource(Res.string.desktop_install_platforms).uppercase(),
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                        color = Notee.colors.textMuted,
                    ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CornerShapeInSize))
                        .background(Notee.colors.insetBg)
                        .border(0.5.dp, Notee.colors.border, RoundedCornerShape(CornerShapeInSize))
                        .padding(MediumPadding),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MediumPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SelectionContainer {
                            Text(
                                text = DOWNLOAD_PAGE_URL,
                                style = EditorStyle().copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.text,
                                ),
                                textAlign = TextAlign.Center,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DefaultPadding, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(DefaultPadding),
                        ) {
                            if (canShareDirectly) {
                                GuideActionButton(
                                    label = stringResource(Res.string.desktop_install_share),
                                    emphasized = true,
                                    onClick = {
                                        coroutineScope.launch {
                                            runCatching {
                                                noteSharer.shareText(subject = shareSubject, text = DOWNLOAD_PAGE_URL)
                                            }.onFailure { copyLink() }
                                        }
                                    },
                                )
                            }
                            GuideActionButton(
                                label = stringResource(
                                    if (copied) Res.string.desktop_install_copied else Res.string.desktop_install_copy,
                                ),
                                emphasized = !canShareDirectly,
                                onClick = copyLink,
                            )
                            GuideActionButton(
                                label = stringResource(Res.string.desktop_install_open_page),
                                onClick = {
                                    val opened = runCatching { uriHandler.openUri(DOWNLOAD_PAGE_URL) }.isSuccess
                                    if (!opened) copyLink()
                                },
                            )
                        }
                    }
                }
                InstallGuideSteps(
                    listOfNotNull(
                        stepOpen,
                        stepInstall,
                        if (driveConnected) stepDrive else null,
                    ),
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Notee.colors.border,
                    modifier = Modifier.padding(vertical = DefaultPadding),
                )
                InstallGuideNote(stringResource(Res.string.desktop_install_highlights))
            }
        },
    )
}

@Composable
private fun GuideActionButton(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val bgColor = if (emphasized) Notee.colors.accent.copy(alpha = 0.12f) else Notee.colors.cardBg
    val borderColor = if (emphasized) Notee.colors.accent.copy(alpha = 0.35f) else Notee.colors.border
    val textColor = if (emphasized) Notee.colors.accent else Notee.colors.text
    Text(
        text = label,
        maxLines = 1,
        softWrap = false,
        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = textColor),
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(0.5.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
