package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeDialogTextField
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Key
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_keys_close
import com.melanoxy.noteelus.core.resources.composition_keys_delete
import com.melanoxy.noteelus.core.resources.composition_keys_host
import com.melanoxy.noteelus.core.resources.composition_keys_key
import com.melanoxy.noteelus.core.resources.composition_keys_name
import com.melanoxy.noteelus.core.resources.composition_keys_none
import com.melanoxy.noteelus.core.resources.composition_keys_only_to
import com.melanoxy.noteelus.core.resources.composition_keys_save
import com.melanoxy.noteelus.core.resources.composition_keys_save_failed
import com.melanoxy.noteelus.core.resources.composition_keys_sent_to
import com.melanoxy.noteelus.core.resources.composition_keys_title
import com.melanoxy.noteelus.core.resources.composition_keys_unavailable
import org.jetbrains.compose.resources.stringResource

// The keys of this device: each name and the host it is sent to, which a tap deletes, then a form
// that keeps a new one. The secret is typed hidden, never shown again, and goes only to the store of
// the device. The form says the one host the key will be sent to
@Composable
fun NoteeKeysDialog(uiState: NoteeKeysUiState) {

    var name by remember(uiState.name) { mutableStateOf(uiState.name) }
    var host by remember(uiState.host) { mutableStateOf(uiState.host) }
    var secret by remember { mutableStateOf("") }
    val canSave = isNoteeKeyName(name) && isNoteeKeyHost(host) && secret.isNotEmpty()

    fun save() {
        if (!canSave) return
        uiState.onSave(name, host, secret)
        secret = ""
    }

    NoteeDialogBox(
        topCenterImageVector = ActionbarIconPack.Key,
        dialogTitleResourceId = Res.string.composition_keys_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.composition_keys_close,
        onDismissRequest = uiState.onDismiss,
        confirmTextResourceId = if (uiState.canKeepKeys) Res.string.composition_keys_save else null,
        onConfirmation = ::save,
        isConfirmEnabled = canSave,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        maxWidth = 440.dp,
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!uiState.canKeepKeys) {
                    Text(text = stringResource(Res.string.composition_keys_unavailable), style = hintStyle())
                    return@Column
                }
                if (uiState.keys.isEmpty()) {
                    Text(text = stringResource(Res.string.composition_keys_none), style = hintStyle())
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        uiState.keys.forEach { key ->
                            val rowShape = RoundedCornerShape(CornerShapeInSize)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(Notee.colors.insetBg)
                                    .border(1.dp, Notee.colors.border, rowShape)
                                    .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    modifier = Modifier.weight(1f),
                                    text = stringResource(Res.string.composition_keys_sent_to, key.name, key.host),
                                    style = NoteeStyle().copy(
                                        fontSize = 12.5.sp,
                                        color = Notee.colors.text,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                )
                                TextButton(
                                    onClick = { uiState.onDelete(key.name) },
                                    colors = ButtonDefaults.textButtonColors(contentColor = Notee.colors.error),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.composition_keys_delete),
                                        style = NoteeStyle().copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Notee.colors.error,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                NoteeDialogTextField(
                    value = name,
                    onValueChange = { name = it.trim() },
                    label = stringResource(Res.string.composition_keys_name),
                )
                NoteeDialogTextField(
                    value = host,
                    onValueChange = { host = it.trim().lowercase() },
                    label = stringResource(Res.string.composition_keys_host),
                )
                NoteeDialogTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = stringResource(Res.string.composition_keys_key),
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    onEnter = ::save,
                )
                if (isNoteeKeyHost(host)) {
                    Text(text = stringResource(Res.string.composition_keys_only_to, host), style = hintStyle())
                }
                if (uiState.saveFailed) {
                    Text(
                        text = stringResource(Res.string.composition_keys_save_failed),
                        style = hintStyle().copy(color = Notee.colors.error),
                    )
                }
            }
        },
    )
}

@Composable
private fun hintStyle() = NoteeStyle().copy(
    color = Notee.colors.textFaded, fontSize = SmallTextSize, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal
)

// A key's name as {{name}} writes it: a letter or a _, then letters, digits and _
fun isNoteeKeyName(name: String) = name.isNotEmpty() && (name[0].isLetter() || name[0] == '_') && name.all { it.isLetterOrDigit() || it == '_' }

// A host as an api writes it: ASCII letters, digits, - and ., as api.github.com
fun isNoteeKeyHost(host: String) = host.isNotEmpty() && host.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '.' }
