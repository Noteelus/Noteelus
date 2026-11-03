package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.HoverAccentIcon
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.VerticalGrid
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.IslandWhiteColor
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor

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
        shape = CardDefaults.elevatedShape,
        colors = CardDefaults.cardColors(
            containerColor = SnowWhiteColor
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer),
        elevation = CardDefaults.cardElevation(
            defaultElevation = DefaultElevation
        ),
    ){

        VerticalGrid(
            modifier = Modifier
                .height(IconSize * 3f),
            columns = 4,
        ) {
            actionStateItems.forEach { actionItem ->

                if (actionItem.imageVector != ActionbarIconPack.Dots) {

                    NoteeTooltip(
                        labelResourceId = actionItem.labelResourceId,
                        backgroundColor = RavenBlackColor,
                        textColor = IslandWhiteColor
                    ) {
                        HoverAccentIcon(
                            modifier = Modifier.size(IconSize),
                            imageVector = actionItem.imageVector,
                            tint = actionItem.iconTint
                                ?: MaterialTheme.colorScheme.onPrimaryContainer,
                            accentColor = MaterialTheme.colorScheme.outline,
                            onClick = actionItem.onClick
                        )

                    }
                }

            }

        }

    }

}
