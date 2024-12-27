package com.melanoxy.noteelus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
object NoteeOutlinedTextFieldDefaults {

    @Composable
    fun colors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors().copy(
            focusedLabelColor = CoralOrangeColor,
            unfocusedLabelColor = CoralOrangeColor,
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