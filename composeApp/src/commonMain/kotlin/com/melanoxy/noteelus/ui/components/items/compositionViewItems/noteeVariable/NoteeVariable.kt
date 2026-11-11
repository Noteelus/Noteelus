package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import noteelus.composeapp.generated.resources.composition_field_no
import noteelus.composeapp.generated.resources.composition_field_yes
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.BigTextSize
import com.melanoxy.noteelus.ui.theme.CompactPaneWidth
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeVariableTextFieldDefaults
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeVariable(
    modifier: Modifier = Modifier,
    uiState: NoteeVariableUiState,
) {

    // What is typed while the field has the focus. The field shows it rather than the value read
    // from the note, which comes back from a parse that can be behind, so no keystroke is lost
    var typed by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isCompact = maxWidth < CompactPaneWidth

        Column(modifier = Modifier.fillMaxWidth()) {

            if (isCompact) {
                // In a narrow pane, the name stands on its own line so the input underneath has the full width
                Text(
                    text = "${uiState.name.uppercase()} :",
                    style = NoteeStyle().copy(
                        fontSize = BigTextSize,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                NoteeVariableInput(
                    uiState = uiState,
                    typed = typed,
                    onTypedChange = { typed = it },
                    isCompact = true,
                )
            } else {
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

                    NoteeVariableInput(
                        uiState = uiState,
                        typed = typed,
                        onTypedChange = { typed = it },
                        isCompact = false,
                    )

                }
            }

            // What the field says of how it is written, as a word its value leaves out
            uiState.warnings.forEach { warning ->
                Text(
                    modifier = Modifier.padding(horizontal = BigPadding),
                    text = stringResource(warning.text, *warning.args.toTypedArray()),
                    style = NoteeStyle().copy(
                        color = Notee.colors.textFaded,
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }

        }
    }

}

@Composable
private fun NoteeVariableInput(
    uiState: NoteeVariableUiState,
    typed: String?,
    onTypedChange: (String?) -> Unit,
    isCompact: Boolean,
) {
    when (uiState.inputType) {
        "bool" -> {
            if (isCompact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoteeInlineText(
                        text = uiState.label,
                        style = NoteeStyle().copy(
                            fontWeight = FontWeight.Normal,
                            fontStyle = FontStyle.Italic,
                        ),
                        modifier = Modifier.weight(1f, fill = false).padding(start = BigPadding, end = BigPadding)
                    )

                    NoteeVariableSwitch(uiState = uiState)
                }
            } else {
                NoteeInlineText(
                    text = uiState.label,
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Normal,
                        fontStyle = FontStyle.Italic,
                    ),
                    modifier = Modifier.padding(start = BigPadding, end = BigPadding)
                )

                NoteeVariableSwitch(uiState = uiState)
            }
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
                    onTypedChange(it)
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
                    .onFocusChanged { if (!it.isFocused) onTypedChange(null) }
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

// A yes/no field: the box the lists of the note have, then the word. A box and « Oui » or « Non »
// read the same on a printed page, where a switch says nothing, and the box is the app's own
@Composable
private fun NoteeVariableSwitch(uiState: NoteeVariableUiState) {
    val isOn = uiState.value.equals("true", ignoreCase = true)
    val canEdit = uiState.editType == "edit"
    Row(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .alpha(if (canEdit) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundedCornerCheckbox(
            isChecked = isOn,
            size = 18f,
            onValueChange = { checked -> if (canEdit) uiState.onValueChange(if (checked) "true" else "false") }
        )
        Text(
            modifier = Modifier.padding(start = DefaultPadding),
            text = stringResource(if (isOn) Res.string.composition_field_yes else Res.string.composition_field_no),
            style = NoteeStyle().copy(color = Notee.colors.text, fontWeight = FontWeight.Normal)
        )
    }
}
