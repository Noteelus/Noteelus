package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding

// A setting with a few named choices, drawn as the explorer's « Nom | Date »: the lit side white,
// its text in the accent
@Composable
fun SettingsChoiceRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = SmallPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = DefaultTextSize, fontWeight = FontWeight.Normal, color = Notee.colors.text),
            modifier = Modifier.weight(1f),
        )
        Row {
            options.forEachIndexed { index, option ->
                val shape = when (index) {
                    0 -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)
                    options.lastIndex -> RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                val isLit = index == selectedIndex
                Box(
                    Modifier
                        .clip(shape)
                        .border(1.dp, MaterialTheme.colorScheme.surfaceTint, shape)
                        .background(if (isLit) Notee.colors.selectedBg else Notee.colors.controlRestBg)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { selected = isLit }
                        .clickable(showRipple = true, role = Role.Button) { onSelect(index) }
                        .padding(horizontal = DefaultPadding, vertical = SmallPadding),
                ) {
                    Text(
                        text = option,
                        style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                        color = if (isLit) Notee.colors.accent else MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            }
        }
    }
}

// The accent colours as dots; the one in use is ringed with the text colour
@Composable
fun SettingsSwatchRow(
    label: String,
    swatches: List<Pair<Color, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = SmallPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = DefaultTextSize, fontWeight = FontWeight.Normal, color = Notee.colors.text),
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(DefaultPadding)) {
            swatches.forEachIndexed { index, (color, name) ->
                val isLit = index == selectedIndex
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (isLit) Notee.colors.text else Color.Transparent, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(color)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { selected = isLit; contentDescription = name }
                        .clickable(showRipple = true, role = Role.Button) { onSelect(index) }
                )
            }
        }
    }
}
