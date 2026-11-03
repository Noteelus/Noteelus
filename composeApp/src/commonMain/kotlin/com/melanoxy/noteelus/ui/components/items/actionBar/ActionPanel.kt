package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.items.VerticalGrid
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import org.jetbrains.compose.resources.stringResource

private val ActionCellHeight = 56.dp
private val ActionIconSize = 24.dp
private val ActionLabelTextSize = 11.sp

// The action items of the phone drawer in a grid, one place for Android and iOS
@Composable
fun ActionPanel(
    modifier: Modifier = Modifier,
    actionStateItems: List<ActionStateItem>,
) {

    Card(
        modifier = modifier
            .padding(horizontal = DefaultPadding)
            .fillMaxWidth(),
        shape = CardDefaults.shape,
        colors = CardDefaults.cardColors(
            containerColor = SnowWhiteColor
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceTint),
    ){

        VerticalGrid(
            // Two rows of cells, the grid's padding around them and its line between them
            modifier = Modifier
                .height(ActionCellHeight * 2 + DefaultPadding * 2 + 1.dp),
            columns = 4,
            gridLineColor = Color.Transparent,
            gridPadding = DefaultPadding,
        ) {
            actionStateItems.forEach { actionItem ->

                if (actionItem.imageVector != ActionbarIconPack.Dots) {
                    ActionCell(actionItem)
                }

            }

        }

    }

}

// The whole cell is the button: the icon, the short label under it, and the full label for
// TalkBack and VoiceOver
@Composable
private fun ActionCell(actionItem: ActionStateItem) {

    val label = actionItem.labelResourceId?.let { stringResource(it) } ?: ""
    val shortLabel = actionItem.shortLabelResourceId?.let { stringResource(it) } ?: label

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .semantics { contentDescription = label }
            .clickable(
                showRipple = true,
                role = Role.Button
            ) { actionItem.onClick?.invoke() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Icon(
            imageVector = actionItem.imageVector,
            contentDescription = null,
            modifier = Modifier.size(ActionIconSize),
            tint = actionItem.iconTint ?: MaterialTheme.colorScheme.onPrimaryContainer
        )

        Spacer(modifier = Modifier.height(DefaultPadding))

        Text(
            text = shortLabel,
            color = DustyGrayColor,
            style = NoteeStyle().copy(
                fontSize = ActionLabelTextSize,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

    }

}
