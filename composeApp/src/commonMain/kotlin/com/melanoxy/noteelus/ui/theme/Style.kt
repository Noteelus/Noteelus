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

// On the keys dialog's cardBg, the labels and typed text use text so they reach readable contrast in both themes
@Immutable
object NoteeKeysTextFieldDefaults {

    @Composable
    fun colors(): TextFieldColors =
        OutlinedTextFieldDefaults.colors().copy(
            focusedTextColor = Notee.colors.text,
            unfocusedTextColor = Notee.colors.text,
            focusedLabelColor = Notee.colors.text,
            unfocusedLabelColor = Notee.colors.text,
            focusedPlaceholderColor = Notee.colors.textMuted,
            unfocusedPlaceholderColor = Notee.colors.textMuted,
        )

}