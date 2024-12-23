package com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeVariable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.NoteeOutlinedTextFieldDefaults
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeVariableTextFieldDefaults

@Composable
fun NoteeVariable(
    modifier: Modifier = Modifier,
    uiState: NoteeVariableUiState,
) {

    //var text by remember { mutableStateOf(uiState.value) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically

    ) {

        Text(
            text = "${uiState.name.uppercase()} :",
            style = NoteeStyle().copy(
                fontSize = BigTextSize,
            ),
        )

        TextField(
            value = uiState.value,
            textStyle = NoteeStyle().copy(
                fontSize = MediumTextSize
            ),
            onValueChange = {
                //text = it
                uiState.onValueChange(it)
            },
            label = {
                Text(
                    text = uiState.label,
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Normal,
                        fontStyle = FontStyle.Italic,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(BigPadding),
            singleLine = true,
            colors = NoteeVariableTextFieldDefaults.colors()
        )


    }


}