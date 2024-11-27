package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.utils.platformIsDesktop
import org.jetbrains.compose.resources.stringResource

@Composable
fun ResponsiveToolbar(
    modifier: Modifier = Modifier,
    items: List<ToolbarItem>,
) {

    // State for dropdown menus
    var toolbarExpandedMenuIndex by remember { mutableStateOf<Int?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }


    BoxWithConstraints(
        modifier = modifier
    ) {

        val availableWidth = maxWidth
        val maxItems = (availableWidth.value / IconSize.value).toInt().coerceAtLeast(1)

        if (platformIsDesktop()) {

            Row(
                modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxWidth()
                    .padding(DefaultPadding).requiredHeight(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {

                // ---- VISIBLE TOOLBAR ITEMS FOR ACTIONS ----
                val visibleItems = if (items.size > maxItems) {
                    items.take((maxItems - 1).coerceAtLeast(1))
                } else {
                    items
                }


                visibleItems.forEachIndexed { index, item ->
                    ToolbarIcon(item = item,
                        isExpanded = toolbarExpandedMenuIndex == index,
                        onExpandChange = { expanded ->
                            toolbarExpandedMenuIndex = if (expanded) index else null
                        })
                }

                // --- OVERFLOW MENU ----
                if (items.size > maxItems) {

                    Box(
                        modifier = Modifier.size(IconSize)
                    ) {

                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                "More options",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }

                        ToolbarDropDownMenu(
                            isExpanded = showOverflowMenu,
                            onExpandChange = { showOverflowMenu = it },
                            toolbarItems = items.drop((maxItems - 1).coerceAtLeast(1)), // overflow items from the toolbar
                        )

                    }
                }
            }

        } else {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    ToolbarIcon(item = item,
                        isExpanded = toolbarExpandedMenuIndex == index,
                        onExpandChange = { expanded ->
                            toolbarExpandedMenuIndex = if (expanded) index else null
                        })
                }
            }

        }
    }
}



@Composable
private fun ToolbarIcon(
    item: ToolbarItem,
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
) {

    // State to track hover
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()


    NoteeTooltip(
        labelResourceId = item.labelResourceId,
    ) {


        Box(
            modifier = Modifier.size(if (item.isSpacer) IconSize * 0.4f else IconSize)
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interactionSource = interactionSource).padding(SmallPadding).background(
                    color = if (item.isSpacer) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else if (isHovered || isExpanded) MaterialTheme.colorScheme.primary else Color.LightGray.copy(
                        alpha = 0.2f
                    ), shape = RoundedCornerShape(4.dp)
                ).clickable {
                    if (item.dropdownItems != null) {
                        onExpandChange(!isExpanded)
                    } else item.action?.invoke()
                }) {

            if (!item.isSpacer) {

                Icon(
                    item.icon!!,
                    contentDescription = stringResource(item.labelResourceId!!),
                    tint = if (isHovered || isExpanded) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                )

                ToolbarDropDownMenu(
                    isExpanded = isExpanded,
                    onExpandChange = onExpandChange,
                    directAccessToSubMenu = true,
                    toolbarItems = listOf(item),
                )

            }
        }
    }
}