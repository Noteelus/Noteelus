package com.melanoxy.noteelus.ui.screens.keychain

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.keychain.CsvSourceFormat
import com.melanoxy.noteelus.data.keychain.KeychainCsvCodec
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.keychain_import_button
import com.melanoxy.noteelus.core.resources.keychain_import_choose_file
import com.melanoxy.noteelus.core.resources.keychain_import_csv_hint
import com.melanoxy.noteelus.core.resources.keychain_import_detected
import com.melanoxy.noteelus.core.resources.keychain_import_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
internal fun KeychainImportDialog(
    onImportCsv: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val filePicker = currentKoinScope().getOrNull<FilePicker>()
    val scope = rememberCoroutineScope()
    var csvText by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    val preview = remember(csvText) {
        if (csvText.isBlank()) null else KeychainCsvCodec.parse(csvText)
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.FileSymlink,
        dialogTitleResourceId = Res.string.keychain_import_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.keychain_import_button,
        isConfirmEnabled = !isImporting && (preview?.entries?.isNotEmpty() == true),
        onConfirmation = {
            if (isImporting || preview == null || preview.entries.isEmpty()) return@NoteeDialogBox
            isImporting = true
            scope.launch {
                try {
                    onImportCsv(csvText)
                    onDismiss()
                } finally {
                    isImporting = false
                }
            }
        },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (filePicker != null) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val picked = filePicker.pickFiles(extensions = listOf("csv", "txt")).firstOrNull()
                                    if (picked != null) {
                                        val bytes = picked.readBytes()
                                        csvText = bytes.decodeToString()
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(Res.string.keychain_import_choose_file),
                                style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.text),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (preview != null) {
                        val fmtName = when (preview.format) {
                            CsvSourceFormat.BITWARDEN -> "Bitwarden"
                            CsvSourceFormat.CHROME_OR_EDGE -> "Chrome / Edge"
                            CsvSourceFormat.FIREFOX -> "Firefox"
                            CsvSourceFormat.KEEPASSXC -> "KeePassXC"
                            CsvSourceFormat.ONEPASSWORD -> "1Password"
                            CsvSourceFormat.GENERIC -> "CSV"
                        }
                        Text(
                            text = stringResource(Res.string.keychain_import_detected, fmtName, preview.entries.size),
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                        )
                    }
                }
                OutlinedTextField(
                    value = csvText,
                    onValueChange = { csvText = it },
                    label = { Text(stringResource(Res.string.keychain_import_csv_hint), style = NoteeStyle().copy(fontSize = 12.sp)) },
                    minLines = 4,
                    maxLines = 8,
                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                )
            }
        },
    )
}
