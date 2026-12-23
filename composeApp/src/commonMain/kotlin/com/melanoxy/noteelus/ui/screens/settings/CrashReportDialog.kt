package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.crash_dialog_auto_sent_notice
import com.melanoxy.noteelus.core.resources.crash_dialog_body
import com.melanoxy.noteelus.core.resources.crash_dialog_copied
import com.melanoxy.noteelus.core.resources.crash_dialog_copy
import com.melanoxy.noteelus.core.resources.crash_dialog_dismiss
import com.melanoxy.noteelus.core.resources.crash_dialog_report_github
import com.melanoxy.noteelus.core.resources.crash_dialog_title
import org.jetbrains.compose.resources.stringResource

private const val MAX_DIALOG_PREVIEW_CHARS = 4_000

@Composable
fun CrashReportDialog(
    report: String,
    onReportGitHub: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
    autoSent: Boolean = false,
) {
    var copied by remember(report) { mutableStateOf(false) }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.crash_dialog_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.crash_dialog_dismiss,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.crash_dialog_report_github,
        onConfirmation = onReportGitHub,
        additionalButtonTextResourceId = if (copied) Res.string.crash_dialog_copied else Res.string.crash_dialog_copy,
        onAdditionalButtonClicked = {
            copied = true
            onCopy()
        },
        maxWidth = 480.dp,
        showCloseButton = true,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                Text(
                    text = stringResource(Res.string.crash_dialog_body),
                    style = NoteeStyle().copy(
                        fontSize = DefaultTextSize,
                        color = Notee.colors.textMuted,
                    ),
                )
                if (autoSent) {
                    Text(
                        text = stringResource(Res.string.crash_dialog_auto_sent_notice),
                        style = NoteeStyle().copy(
                            fontSize = SmallTextSize,
                            color = Notee.colors.accent,
                        ),
                    )
                }
                SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = report.take(MAX_DIALOG_PREVIEW_CHARS),
                        style = EditorStyle().copy(color = Notee.colors.text),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(Notee.colors.insetBg, RoundedCornerShape(CornerShapeInSize))
                            .padding(MediumPadding),
                    )
                }
            }
        },
    )
}
