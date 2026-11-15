package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.LocalDialogConfirm
import com.melanoxy.noteelus.ui.theme.NoteeOutlinedTextFieldDefaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeOutlinedTextField(
    modifier: Modifier = Modifier,
    textFieldValueMutableStateFlow: MutableStateFlow<String>,
    labelResourceId: StringResource,
    autoFocus: Boolean = true,
    onDone: (() -> Unit)? = LocalDialogConfirm.current,
) {

    val text by textFieldValueMutableStateFlow.collectAsState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) repeat(10) {
            try {
                focusRequester.requestFocus()
                return@LaunchedEffect
            } catch (_: IllegalStateException) {
                delay(16)
            }
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { textFieldValueMutableStateFlow.value = it },
        label = {
            Text(
                text = stringResource(labelResourceId)
            )
        },
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                if (onDone != null && isEnter && !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
                    if (event.type == KeyEventType.KeyDown) onDone()
                    true
                } else {
                    false
                }
            },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = NoteeOutlinedTextFieldDefaults.colors()
    )

}