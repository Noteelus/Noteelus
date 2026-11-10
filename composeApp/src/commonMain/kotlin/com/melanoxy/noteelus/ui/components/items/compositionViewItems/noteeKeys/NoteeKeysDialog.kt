package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeKeysTextFieldDefaults
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_keys_close
import noteelus.composeapp.generated.resources.composition_keys_delete
import noteelus.composeapp.generated.resources.composition_keys_host
import noteelus.composeapp.generated.resources.composition_keys_key
import noteelus.composeapp.generated.resources.composition_keys_name
import noteelus.composeapp.generated.resources.composition_keys_none
import noteelus.composeapp.generated.resources.composition_keys_only_to
import noteelus.composeapp.generated.resources.composition_keys_save
import noteelus.composeapp.generated.resources.composition_keys_save_failed
import noteelus.composeapp.generated.resources.composition_keys_sent_to
import noteelus.composeapp.generated.resources.composition_keys_title
import noteelus.composeapp.generated.resources.composition_keys_unavailable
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

    AlertDialog(
        onDismissRequest = uiState.onDismiss,
        containerColor = Notee.colors.cardBg,
        title = { Text(text = stringResource(Res.string.composition_keys_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!uiState.canKeepKeys) {
                    Text(text = stringResource(Res.string.composition_keys_unavailable), style = hintStyle())
                    return@Column
                }
                if (uiState.keys.isEmpty()) Text(text = stringResource(Res.string.composition_keys_none), style = hintStyle())
                uiState.keys.forEach { key ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = stringResource(Res.string.composition_keys_sent_to, key.name, key.host),
                            style = NoteeStyle().copy(color = Notee.colors.text, fontWeight = FontWeight.Normal)
                        )
                        TextButton(onClick = { uiState.onDelete(key.name) }) { Text(text = stringResource(Res.string.composition_keys_delete)) }
                    }
                }
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().padding(top = MediumPadding),
                    value = name, onValueChange = { name = it.trim() }, singleLine = true,
                    label = { Text(text = stringResource(Res.string.composition_keys_name)) },
                    colors = NoteeKeysTextFieldDefaults.colors()
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = host, onValueChange = { host = it.trim().lowercase() }, singleLine = true,
                    label = { Text(text = stringResource(Res.string.composition_keys_host)) },
                    colors = NoteeKeysTextFieldDefaults.colors()
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = secret, onValueChange = { secret = it }, singleLine = true,
                    label = { Text(text = stringResource(Res.string.composition_keys_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    colors = NoteeKeysTextFieldDefaults.colors()
                )
                if (isNoteeKeyHost(host)) Text(text = stringResource(Res.string.composition_keys_only_to, host), style = hintStyle())
                if (uiState.saveFailed) Text(text = stringResource(Res.string.composition_keys_save_failed), style = hintStyle().copy(color = Notee.colors.error))
            }
        },
        confirmButton = {
            if (uiState.canKeepKeys) TextButton(
                enabled = canSave,
                onClick = {
                    uiState.onSave(name, host, secret)
                    secret = ""
                }
            ) { Text(text = stringResource(Res.string.composition_keys_save)) }
        },
        dismissButton = {
            TextButton(onClick = uiState.onDismiss) { Text(text = stringResource(Res.string.composition_keys_close)) }
        }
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
