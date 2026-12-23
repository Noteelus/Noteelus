package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.LocalDialogConfirm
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
    selectAllOnStart: Boolean = false,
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

    if (selectAllOnStart) {
        var fieldValue by remember(textFieldValueMutableStateFlow) {
            val initial = textFieldValueMutableStateFlow.value
            mutableStateOf(
                TextFieldValue(
                    text = initial,
                    selection = TextRange(0, initial.length),
                )
            )
        }
        val syncedValue = if (fieldValue.text == text) {
            fieldValue
        } else {
            TextFieldValue(text = text, selection = TextRange(text.length))
        }
        SideEffect {
            if (fieldValue != syncedValue) {
                fieldValue = syncedValue
            }
        }
        NoteeDialogTextField(
            value = syncedValue,
            onValueChange = { updated ->
                fieldValue = updated
                if (textFieldValueMutableStateFlow.value != updated.text) {
                    textFieldValueMutableStateFlow.value = updated.text
                }
            },
            label = stringResource(labelResourceId),
            modifier = modifier.focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            onEnter = onDone,
        )
    } else {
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
}
