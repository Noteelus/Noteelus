package com.melanoxy.noteelus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

@Immutable
object NoteeOutlinedTextFieldDefaults {

    @Composable
    fun colors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors().copy(
            unfocusedLabelColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        )

}

@Immutable
object NoteeVariableTextFieldDefaults {

    @Composable
    fun colors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors().copy(
            focusedIndicatorColor = CoralOrangeColor,
            unfocusedIndicatorColor = SteamyGrayColor,
            focusedLabelColor = AshGrayColor,
            unfocusedLabelColor = AshGrayColor,
        )

}