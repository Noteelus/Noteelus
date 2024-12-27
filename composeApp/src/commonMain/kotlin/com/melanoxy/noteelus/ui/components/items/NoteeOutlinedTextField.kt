package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.NoteeOutlinedTextFieldDefaults
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeOutlinedTextField(
    modifier: Modifier = Modifier,
    textFieldValueMutableStateFlow: MutableStateFlow<String>,
    labelResourceId: StringResource
) {

    val text by textFieldValueMutableStateFlow.collectAsState()

    OutlinedTextField(
        value = text,
        onValueChange = { textFieldValueMutableStateFlow.value = it },
        label = {
            Text(
                text = stringResource(labelResourceId)
            )
        },
        modifier = Modifier
            .fillMaxWidth(),
            //.padding(BigPadding),
        singleLine = true,
        colors = NoteeOutlinedTextFieldDefaults.colors()
    )

}