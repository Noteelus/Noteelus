package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.notee.NoteeFieldSettings
import com.melanoxy.noteelus.notee.isNoteeFieldName
import com.melanoxy.noteelus.notee.noteeValueFitsType
import com.melanoxy.noteelus.ui.components.items.HoverAccentIcon
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.screens.settings.SettingsSectionHeader
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeVariableTextFieldDefaults
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.yield
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_field_settings
import noteelus.composeapp.generated.resources.composition_field_settings_add_choice
import noteelus.composeapp.generated.resources.composition_field_settings_apply
import noteelus.composeapp.generated.resources.composition_field_settings_choices
import noteelus.composeapp.generated.resources.composition_field_settings_label
import noteelus.composeapp.generated.resources.composition_field_settings_name
import noteelus.composeapp.generated.resources.composition_field_settings_type
import noteelus.composeapp.generated.resources.composition_field_settings_type_bool
import noteelus.composeapp.generated.resources.composition_field_settings_type_choice
import noteelus.composeapp.generated.resources.composition_field_settings_type_int
import noteelus.composeapp.generated.resources.composition_field_settings_type_num
import noteelus.composeapp.generated.resources.composition_field_settings_type_str
import noteelus.composeapp.generated.resources.composition_field_settings_value_unfit_hint
import noteelus.composeapp.generated.resources.composition_warning_formulas_read
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private data class FieldTypeDescriptor(
    val type: String,
    val labelRes: StringResource,
)

private val FIELD_TYPE_DESCRIPTORS = listOf(
    FieldTypeDescriptor("str", Res.string.composition_field_settings_type_str),
    FieldTypeDescriptor("num", Res.string.composition_field_settings_type_num),
    FieldTypeDescriptor("int", Res.string.composition_field_settings_type_int),
    FieldTypeDescriptor("bool", Res.string.composition_field_settings_type_bool),
    FieldTypeDescriptor("choice", Res.string.composition_field_settings_type_choice),
)

// The settings dialog of a field in the rendered pane: changes its name, label, type, and choices.
@Composable
fun NoteeFieldSettingsDialog(
    state: NoteeFieldSettingsUiState,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(state.initial.name) }
    var label by remember { mutableStateOf(state.initial.label) }
    var currentType by remember { mutableStateOf(state.initial.type) }
    var options by remember { mutableStateOf(state.initial.options) }
    val readersCount = remember { state.readers() }

    val current = NoteeFieldSettings(
        name = name,
        label = label,
        type = currentType,
        options = options,
    )

    // Used to request focus on a newly appended choice row
    var focusNewRow by remember { mutableStateOf(false) }
    val newRowFocusRequester = remember { FocusRequester() }

    LaunchedEffect(options.size, focusNewRow) {
        if (focusNewRow) {
            yield()
            runCatching { newRowFocusRequester.requestFocus() }
            focusNewRow = false
        }
    }

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.composition_field_settings,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.composition_field_settings_apply,
        onConfirmation = {
            state.onValidate(current)
            onDismiss()
        },
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        isConfirmEnabled = state.accepts(current),
        additionalContent = {
            // The form scrolls on its own, so that Valider and Annuler stay in sight under it
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = LocalAppConfiguration.current.screenHeightInDp * 0.5f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
                horizontalAlignment = Alignment.Start,
            ) {
                // Name field
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DefaultPadding),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = !isNoteeFieldName(name),
                        label = { Text(text = stringResource(Res.string.composition_field_settings_name)) },
                        textStyle = NoteeStyle().copy(fontSize = MediumTextSize),
                        colors = NoteeVariableTextFieldDefaults.colors(),
                    )

                    // Rename warning when readers read the old name and the name changed
                    val showRenameWarning = readersCount > 0 && !name.equals(state.initial.name, ignoreCase = true)
                    if (showRenameWarning) {
                        Text(
                            text = pluralStringResource(
                                Res.plurals.composition_warning_formulas_read,
                                readersCount,
                                readersCount,
                                state.initial.name,
                            ),
                            style = NoteeStyle().copy(
                                color = Notee.colors.textFaded,
                                fontSize = SmallTextSize,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                            ),
                            modifier = Modifier.padding(horizontal = DefaultPadding),
                        )
                    }
                }

                // Label field
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(Res.string.composition_field_settings_label)) },
                    textStyle = NoteeStyle().copy(fontSize = MediumTextSize),
                    colors = NoteeVariableTextFieldDefaults.colors(),
                )

                // Type dropdown
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DefaultPadding),
                ) {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedDescriptor = FIELD_TYPE_DESCRIPTORS.firstOrNull { it.type == currentType }
                        ?: FIELD_TYPE_DESCRIPTORS.first()

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = stringResource(selectedDescriptor.labelRes),
                            onValueChange = {},
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            readOnly = true,
                            label = { Text(text = stringResource(Res.string.composition_field_settings_type)) },
                            textStyle = NoteeStyle().copy(fontSize = MediumTextSize),
                            colors = NoteeVariableTextFieldDefaults.colors(),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { expanded = true }
                        )
                        NoteeDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            FIELD_TYPE_DESCRIPTORS.forEach { descriptor ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(descriptor.labelRes),
                                            style = NoteeStyle().copy(fontSize = MediumTextSize),
                                        )
                                    },
                                    onClick = {
                                        expanded = false
                                        currentType = descriptor.type
                                    }
                                )
                            }
                        }
                    }

                    // Hint when the note's existing value does not fit the selected type
                    if (!noteeValueFitsType(state.value, currentType)) {
                        Text(
                            text = stringResource(Res.string.composition_field_settings_value_unfit_hint, state.value),
                            style = NoteeStyle().copy(
                                color = Notee.colors.textFaded,
                                fontSize = SmallTextSize,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                            ),
                            modifier = Modifier.padding(horizontal = DefaultPadding),
                        )
                    }
                }

                // Choices list for choice type
                if (currentType == "choice") {
                    SettingsSectionHeader(stringResource(Res.string.composition_field_settings_choices))

                    options.forEachIndexed { index, option ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DefaultPadding),
                        ) {
                            val isLastRow = index == options.lastIndex
                            OutlinedTextField(
                                value = option,
                                onValueChange = { newValue ->
                                    val updated = options.toMutableList()
                                    updated[index] = newValue
                                    options = updated
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .then(if (isLastRow && focusNewRow) Modifier.focusRequester(newRowFocusRequester) else Modifier),
                                singleLine = true,
                                textStyle = NoteeStyle().copy(fontSize = MediumTextSize),
                                colors = NoteeVariableTextFieldDefaults.colors(),
                            )

                            // Move up button
                            val canMoveUp = index > 0
                            HoverAccentIcon(
                                modifier = Modifier
                                    .sizeIn(minWidth = DefaultBarSize, minHeight = DefaultBarSize)
                                    .wrapContentSize(Alignment.Center)
                                    .then(if (!canMoveUp) Modifier.alpha(0.35f) else Modifier),
                                imageVector = ActionbarIconPack.ArrowMoveUp,
                                tint = Notee.colors.icon,
                                accentColor = Notee.colors.accent,
                                onClick = if (canMoveUp) {
                                    {
                                        val updated = options.toMutableList()
                                        val temp = updated[index]
                                        updated[index] = updated[index - 1]
                                        updated[index - 1] = temp
                                        options = updated
                                    }
                                } else null,
                            )

                            // Move down button
                            val canMoveDown = index < options.lastIndex
                            HoverAccentIcon(
                                modifier = Modifier
                                    .sizeIn(minWidth = DefaultBarSize, minHeight = DefaultBarSize)
                                    .wrapContentSize(Alignment.Center)
                                    .then(if (!canMoveDown) Modifier.alpha(0.35f) else Modifier),
                                imageVector = ActionbarIconPack.ArrowMoveDown,
                                tint = Notee.colors.icon,
                                accentColor = Notee.colors.accent,
                                onClick = if (canMoveDown) {
                                    {
                                        val updated = options.toMutableList()
                                        val temp = updated[index]
                                        updated[index] = updated[index + 1]
                                        updated[index + 1] = temp
                                        options = updated
                                    }
                                } else null,
                            )

                            // Remove button
                            HoverAccentIcon(
                                modifier = Modifier
                                    .sizeIn(minWidth = DefaultBarSize, minHeight = DefaultBarSize)
                                    .wrapContentSize(Alignment.Center),
                                imageVector = ActionbarIconPack.Trash,
                                tint = Notee.colors.icon,
                                accentColor = Notee.colors.accent,
                                onClick = {
                                    val updated = options.toMutableList()
                                    updated.removeAt(index)
                                    options = updated
                                },
                            )
                        }
                    }

                    // Append choice button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DefaultBarSize)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                options = options + ""
                                focusNewRow = true
                            }
                            .padding(vertical = DefaultPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(SmallIconSize),
                            tint = Notee.colors.accent,
                        )
                        Spacer(modifier = Modifier.width(DefaultPadding))
                        Text(
                            text = stringResource(Res.string.composition_field_settings_add_choice),
                            style = NoteeStyle().copy(
                                color = Notee.colors.accent,
                                fontSize = SmallTextSize,
                            ),
                        )
                    }
                }
            }
        }
    )
}
