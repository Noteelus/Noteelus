package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeVariableTextFieldDefaults
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeVariable(
    modifier: Modifier = Modifier,
    uiState: NoteeVariableUiState,
) {

    // What is typed while the field has the focus. The field shows it rather than the value read
    // from the note, which comes back from a parse that can be behind, so no keystroke is lost
    var typed by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically

        ) {

            Text(
                text = "${uiState.name.uppercase()} :",
                style = NoteeStyle().copy(
                    fontSize = BigTextSize,
                ),
            )

            when (uiState.inputType) {
                "bool" -> {
                    NoteeInlineText(
                        text = uiState.label,
                        style = NoteeStyle().copy(
                            fontWeight = FontWeight.Normal,
                            fontStyle = FontStyle.Italic,
                        ),
                        modifier = Modifier.padding(start = BigPadding, end = BigPadding)
                    )

                    Switch(
                        checked = uiState.value.equals("true", ignoreCase = true),
                        onCheckedChange = { checked ->
                            if (uiState.editType == "edit") {
                                uiState.onValueChange(if (checked) "true" else "false")
                            }
                        },
                        enabled = uiState.editType == "edit",
                        modifier = Modifier.focusProperties { canFocus = false },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary,
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = MaterialTheme.colorScheme.surfaceTint,
                            uncheckedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                            uncheckedBorderColor = MaterialTheme.colorScheme.surfaceTint,
                            disabledCheckedThumbColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            disabledCheckedTrackColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f),
                            disabledCheckedBorderColor = Color.Transparent,
                            disabledUncheckedThumbColor = MaterialTheme.colorScheme.surfaceTint.copy(alpha = 0.38f),
                            disabledUncheckedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                            disabledUncheckedBorderColor = MaterialTheme.colorScheme.surfaceTint.copy(alpha = 0.38f),
                        )
                    )
                }

                "choice" -> {
                    var expanded by remember { mutableStateOf(false) }
                    val isError = uiState.options.isNotEmpty() && uiState.value !in uiState.options

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(BigPadding)
                    ) {
                        TextField(
                            value = uiState.value,
                            onValueChange = {},
                            textStyle = NoteeStyle().copy(
                                fontSize = MediumTextSize
                            ),
                            label = {
                                NoteeInlineText(
                                    text = uiState.label,
                                    style = NoteeStyle().copy(
                                        fontWeight = FontWeight.Normal,
                                        fontStyle = FontStyle.Italic,
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            readOnly = true,
                            isError = isError,
                            colors = NoteeVariableTextFieldDefaults.colors()
                        )

                        if (uiState.editType == "edit") {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { expanded = true }
                            )
                        }

                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            uiState.options.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option,
                                            style = NoteeStyle().copy(
                                                fontSize = MediumTextSize
                                            )
                                        )
                                    },
                                    onClick = {
                                        expanded = false
                                        uiState.onValueChange(option)
                                    }
                                )
                            }
                        }
                    }
                }

                else -> {
                    TextField(
                        value = typed ?: uiState.value,
                        textStyle = NoteeStyle().copy(
                            fontSize = MediumTextSize
                        ),
                        onValueChange = {
                            typed = it
                            uiState.onValueChange(it)
                        },
                        label = {
                            NoteeInlineText(
                                text = uiState.label,
                                style = NoteeStyle().copy(
                                    fontWeight = FontWeight.Normal,
                                    fontStyle = FontStyle.Italic,
                                )
                            )
                        },
                        modifier = Modifier
                            // Once the focus has gone, the field shows the note again
                            .onFocusChanged { if (!it.isFocused) typed = null }
                            .fillMaxWidth()
                            .padding(BigPadding),
                        singleLine = true,
                        // A read-only field, or a computed value, writes nothing into the note
                        readOnly = uiState.editType != "edit",
                        // Neither does a text its type cannot take: it stays in the field, outlined in red
                        isError = typed?.let { !uiState.accepts(it) } == true,
                        colors = NoteeVariableTextFieldDefaults.colors()
                    )
                }
            }

        }

        // What the field says of how it is written, as a word its value leaves out
        uiState.warnings.forEach { warning ->
            Text(
                modifier = Modifier.padding(horizontal = BigPadding),
                text = stringResource(warning.text, *warning.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = RavenBlackColor.copy(alpha = 0.6f),
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

    }

}