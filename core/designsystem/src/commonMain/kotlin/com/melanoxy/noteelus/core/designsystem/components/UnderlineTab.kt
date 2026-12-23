package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle

/** A text tab with its count, underlined in the accent colour when selected. */
@Composable
fun UnderlineTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    verticalPadding: Dp,
    spacing: Dp,
    labelSize: TextUnit,
    countSize: TextUnit,
    testTag: String? = null,
) {
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(vertical = verticalPadding),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = labelSize,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Notee.colors.text else Notee.colors.textMuted,
                ),
            )
            Text(
                text = count.toString(),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = countSize,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        selected -> Notee.colors.accent
                        count > 0 -> Notee.colors.textMuted
                        else -> Notee.colors.textHint
                    },
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (selected) Notee.colors.accent else Color.Transparent),
        )
    }
}
