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
            focusedLabelColor = Notee.colors.accent,
            unfocusedLabelColor = Notee.colors.accent,
        )

}

@Immutable
object NoteeVariableTextFieldDefaults {

    @Composable
    fun colors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors().copy(
            focusedIndicatorColor = Notee.colors.accent,
            unfocusedIndicatorColor = Notee.colors.borderSoft,
            focusedLabelColor = Notee.colors.textMuted,
            unfocusedLabelColor = Notee.colors.textMuted,
        )

}