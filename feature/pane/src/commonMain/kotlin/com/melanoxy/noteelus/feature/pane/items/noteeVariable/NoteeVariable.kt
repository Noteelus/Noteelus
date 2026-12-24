package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.melanoxy.noteelus.core.designsystem.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.resources.composition_field_no
import com.melanoxy.noteelus.core.resources.composition_field_yes
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBlocks
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneSelection
import com.melanoxy.noteelus.ui.screens.composition.suppressPaneBlockClick
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.BigTextSize
import com.melanoxy.noteelus.core.designsystem.theme.CompactPaneWidth
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumTextSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeVariableTextFieldDefaults
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import org.jetbrains.compose.resources.stringResource

// Touch panes stack a field's name above its input across portrait phone widths (up to 460 dp),
// and any pane stacks automatically whenever the remaining row width is too narrow for the input.
private val MobileStackedVariableWidth = 460.dp
private val MinSideBySideFieldWidth = 240.dp
private val MinBoolLabelWidth = 120.dp

@Composable
fun NoteeVariable(
    modifier: Modifier = Modifier,
    uiState: NoteeVariableUiState,
) {

    // What is typed while the field has the focus. The field shows it rather than the value read
    // from the note, which comes back from a parse that can be behind, so no keystroke is lost
    var typed by remember { mutableStateOf<String?>(null) }
    // A phone's pane gives a yes/no field the air of a text field, so that two of them in a row
    // stand as far apart as any two fields; LocalPaneIsTouch covers read-only notes where LocalPaneBlocks is null
    val isTouch = LocalPaneIsTouch.current ?: LocalPaneBlocks.current?.isTouch ?: !platformIsDesktop()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val nameText = "${uiState.name.uppercase()} :"
    val baseNameStyle = NoteeStyle().copy(fontSize = BigTextSize)
    val stackedNameStyle = baseNameStyle.copy(lineHeight = BigTextSize * 1.2)
    val yesText = stringResource(Res.string.composition_field_yes)
    val noText = stringResource(Res.string.composition_field_no)
    val segmentTextStyle = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val nameSingleLineWidth = with(density) {
            textMeasurer.measure(
                text = nameText,
                style = baseNameStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width.toDp()
        }
        val switchWidth = if (uiState.inputType == "bool") {
            with(density) {
                val yesW = textMeasurer.measure(yesText, segmentTextStyle, maxLines = 1, softWrap = false).size.width
                val noW = textMeasurer.measure(noText, segmentTextStyle, maxLines = 1, softWrap = false).size.width
                (yesW + noW).toDp() + 56.dp
            }
        } else {
            0.dp
        }
        val minSideBySideInputWidth = if (uiState.inputType == "bool") {
            if (uiState.label.isNotEmpty()) switchWidth + BigPadding * 2 + MinBoolLabelWidth
            else switchWidth + BigPadding
        } else {
            MinSideBySideFieldWidth
        }

        val isStacked = maxWidth < CompactPaneWidth ||
            (isTouch && maxWidth < MobileStackedVariableWidth) ||
            (maxWidth - nameSingleLineWidth < minSideBySideInputWidth)
        val stackBoolControl = isStacked && uiState.inputType == "bool" &&
            uiState.label.isNotEmpty() &&
            (maxWidth - switchWidth - BigPadding < MinBoolLabelWidth)

        Column(modifier = Modifier.fillMaxWidth()) {

            if (isStacked) {
                // On mobile or narrow widths, the name stands above the input and wraps cleanly instead of clipping
                Text(
                    text = nameText,
                    style = stackedNameStyle,
                )

                NoteeVariableInput(
                    uiState = uiState,
                    typed = typed,
                    onTypedChange = { typed = it },
                    isStacked = true,
                    isTouch = isTouch,
                    stackBoolControl = stackBoolControl,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically

                ) {

                    Text(
                        text = nameText,
                        style = baseNameStyle,
                        maxLines = 1,
                        softWrap = false,
                    )

                    NoteeVariableInput(
                        uiState = uiState,
                        typed = typed,
                        onTypedChange = { typed = it },
                        isStacked = false,
                        isTouch = isTouch,
                        stackBoolControl = false,
                        rowModifier = Modifier.weight(1f),
                    )

                }
            }

            // What the field says of how it is written, as a word its value leaves out
            uiState.warnings.forEach { warning ->
                Text(
                    modifier = Modifier.padding(horizontal = if (isStacked) 0.dp else BigPadding),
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
    isStacked: Boolean,
    isTouch: Boolean,
    stackBoolControl: Boolean,
    // Where the row gives the input its width: the rest of the row beside the name, or all of it
    rowModifier: Modifier = Modifier.fillMaxWidth(),
) {
    val paneSelection = LocalPaneSelection.current
    val fieldLabel: (@Composable () -> Unit)? = if (uiState.label.isNotEmpty()) {
        {
            NoteeInlineText(
                text = uiState.label,
                style = NoteeStyle().copy(
                    fontWeight = FontWeight.Normal,
                    fontStyle = FontStyle.Italic,
                )
            )
        }
    } else null

    when (uiState.inputType) {
        "bool" -> {
            val boolLabelStyle = NoteeStyle().copy(
                fontWeight = FontWeight.Normal,
                fontStyle = FontStyle.Italic,
            )
            if (isStacked) {
                val verticalPad = if (isTouch) {
                    Modifier.padding(top = 12.dp, bottom = BigPadding)
                } else {
                    Modifier.padding(top = MediumPadding, bottom = MediumPadding)
                }
                if (uiState.label.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().then(verticalPad)) {
                        NoteeVariableSwitch(uiState = uiState)
                    }
                } else if (stackBoolControl) {
                    Column(
                        modifier = Modifier.fillMaxWidth().then(verticalPad),
                        verticalArrangement = Arrangement.spacedBy(MediumPadding),
                    ) {
                        NoteeInlineText(
                            text = uiState.label,
                            style = boolLabelStyle,
                        )
                        NoteeVariableSwitch(uiState = uiState)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().then(verticalPad),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NoteeInlineText(
                            text = uiState.label,
                            style = boolLabelStyle,
                            modifier = Modifier.weight(1f, fill = true).padding(end = BigPadding),
                        )
                        NoteeVariableSwitch(uiState = uiState)
                    }
                }
            } else {
                // On a phone, the same air round it as a text field has, so the gaps between fields are
                // even. The description wraps and the Oui | Non control keeps its width, so it is never cut
                Row(
                    modifier = if (isTouch) rowModifier.padding(vertical = BigPadding) else rowModifier,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.label.isNotEmpty()) {
                        NoteeInlineText(
                            text = uiState.label,
                            style = boolLabelStyle,
                            modifier = Modifier.weight(1f, fill = false).padding(start = BigPadding, end = BigPadding)
                        )
                    } else {
                        Spacer(modifier = Modifier.width(BigPadding))
                    }

                    NoteeVariableSwitch(uiState = uiState)
                }
            }
        }

        "choice" -> {
            var expanded by remember { mutableStateOf(false) }
            val isError = uiState.options.isNotEmpty() && uiState.value !in uiState.options

            Box(
                modifier = (if (isStacked) Modifier.fillMaxWidth() else rowModifier)
                    .padding(if (isStacked) PaddingValues(top = MediumPadding, bottom = BigPadding) else PaddingValues(BigPadding))
                    .suppressPaneBlockClick(paneSelection)
            ) {
                TextField(
                    value = uiState.value,
                    onValueChange = {},
                    textStyle = NoteeStyle().copy(
                        fontSize = MediumTextSize
                    ),
                    label = fieldLabel,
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

                NoteeDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    uiState.options.forEach { option ->
                        NoteeMenuItem(
                            label = option,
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
                label = fieldLabel,
                modifier = (if (isStacked) Modifier.fillMaxWidth() else rowModifier)
                    .suppressPaneBlockClick(paneSelection)
                    // Once the focus has gone, the field shows the note again
                    .onFocusChanged {
                        if (it.isFocused) paneSelection?.clearSingleBlock()
                        if (!it.isFocused) onTypedChange(null)
                    }
                    .padding(if (isStacked) PaddingValues(top = MediumPadding, bottom = BigPadding) else PaddingValues(BigPadding)),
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

// A yes/no field: « Oui » and « Non » side by side, the one in use raised, as the choices of
// Réglages are. Both words are on the page, so it reads on paper, and it cannot be taken for a box
// of a list, which a field is not: a field has a name that formulas read
@Composable
private fun NoteeVariableSwitch(uiState: NoteeVariableUiState) {
    val isOn = uiState.value.equals("true", ignoreCase = true)
    val canEdit = uiState.editType == "edit"
    val paneSelection = LocalPaneSelection.current
    Box(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .suppressPaneBlockClick(paneSelection)
            .alpha(if (canEdit) 1f else 0.6f)
    ) {
        SettingsSegmented(
            options = listOf(stringResource(Res.string.composition_field_yes), stringResource(Res.string.composition_field_no)),
            selectedIndex = if (isOn) 0 else 1,
            onSelect = { index -> if (canEdit) uiState.onValueChange(if (index == 0) "true" else "false") },
            fillsWidth = false,
        )
    }
}
