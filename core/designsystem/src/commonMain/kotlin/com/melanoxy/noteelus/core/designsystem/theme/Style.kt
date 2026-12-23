package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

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
