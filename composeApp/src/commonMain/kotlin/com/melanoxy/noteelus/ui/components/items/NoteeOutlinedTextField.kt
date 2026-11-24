package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.LocalDialogConfirm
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

    NoteeDialogTextField(
        value = text,
        onValueChange = { textFieldValueMutableStateFlow.value = it },
        label = stringResource(labelResourceId),
        modifier = modifier.focusRequester(focusRequester),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        onEnter = onDone,
    )
}
