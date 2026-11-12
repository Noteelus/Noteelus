package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.translate
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.HorizontalScrollbar
import com.melanoxy.noteelus.ui.components.scroller.ScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.utils.platformIsDesktop
import org.jetbrains.compose.resources.stringResource

private const val DISABLED_ICON_ALPHA = 0.38f // what Material gives a disabled icon

@Composable
fun ResponsiveToolbar(
    modifier: Modifier = Modifier,
    items: List<ToolbarItem>,
    contentAlignment: Alignment = Alignment.Center,
    responsiveToolbarStyle: ResponsiveToolbarStyle,
    // False leaves the focus where it is on a click, the menus included: a text field that loses it
    // drops its selection, and the keyboard of a phone would close
    isFocusable: Boolean = true,
) {

    // State for dropdown menus
    var toolbarExpandedMenuIndex by remember { mutableStateOf<Int?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    // A menu that leaves the focus where it is does not get Back either: Back closes it here, or
    // it would take the app away with the menu still open
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = toolbarExpandedMenuIndex != null || showOverflowMenu,
        onBackCompleted = {
            toolbarExpandedMenuIndex = null
            showOverflowMenu = false
        }
    )


    BoxWithConstraints(
        modifier = modifier.background(responsiveToolbarStyle.backgroundToolbarColor),
        contentAlignment = contentAlignment
    ) {

        val availableWidth = maxWidth
        // How many of the items show before the « ⋮ »: by their real widths, a spacer's dot being
        // much narrower than a button. Counting each as a button left room unused at the bar's
        // side while tools sat in the menu (the owner, 12 November)
        val visibleCount = remember(items, availableWidth, responsiveToolbarStyle.iconSize, responsiveToolbarStyle.toolbarPadding) {
            toolbarVisibleCount(
                isSpacer = items.map { it.isSpacer },
                room = availableWidth - responsiveToolbarStyle.toolbarPadding * 2,
                iconSize = responsiveToolbarStyle.iconSize,
                overflowSize = IconSize,
            )
        }

        if (platformIsDesktop()) {

            Row(
                modifier = Modifier
                    .padding(responsiveToolbarStyle.toolbarPadding)
                    .requiredHeight(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {

                // ---- VISIBLE TOOLBAR ITEMS FOR ACTIONS ----
                val visibleItems = items.take(visibleCount)


                visibleItems.forEachIndexed { index, item ->
                    ToolbarIcon(
                        item = item,
                        dotShift = remember(visibleItems, index, responsiveToolbarStyle.iconSize) {
                            if (item.isSpacer) spacerDotShift(visibleItems, index, responsiveToolbarStyle.iconSize) else 0.dp
                        },
                        responsiveToolbarStyle = responsiveToolbarStyle,
                        isFocusable = isFocusable,
                        isExpanded = toolbarExpandedMenuIndex == index,
                        onExpandChange = { expanded ->
                            toolbarExpandedMenuIndex = if (expanded) index else null
                        })
                }

                // --- OVERFLOW MENU ----
                if (items.size > visibleCount) {

                    Box(
                        modifier = Modifier.size(IconSize)
                    ) {

                        IconButton(
                            modifier = Modifier.focusProperties { canFocus = isFocusable },
                            onClick = { showOverflowMenu = true }
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                "More options",
                                tint = responsiveToolbarStyle.iconTint,
                            )
                        }

                        ToolbarDropDownMenu(
                            isExpanded = showOverflowMenu,
                            onExpandChange = { showOverflowMenu = it },
                            isFocusable = isFocusable,
                            // What does not show; a dot that would open the menu parts nothing there
                            toolbarItems = items.drop(visibleCount).dropWhile { it.isSpacer },
                        )

                    }
                }
            }

        } else {

            val scrollState = rememberScrollState()

            Column(){

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = DefaultPadding)
                        .background(responsiveToolbarStyle.backgroundToolbarColor)
                        .horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        ToolbarIcon(item = item,
                            dotShift = remember(items, index, responsiveToolbarStyle.iconSize) {
                                if (item.isSpacer) spacerDotShift(items, index, responsiveToolbarStyle.iconSize) else 0.dp
                            },
                            responsiveToolbarStyle = responsiveToolbarStyle,
                            isFocusable = isFocusable,
                            isExpanded = toolbarExpandedMenuIndex == index,
                            onExpandChange = { expanded ->
                                toolbarExpandedMenuIndex = if (expanded) index else null
                            })
                    }
                }

                HorizontalScrollbar(
                    modifier = Modifier,//.align(Alignment.BottomCenter),
                    adapter = rememberScrollbarAdapter(
                        scrollState = scrollState
                    ),
                    style = responsiveToolbarStyle.scrollbarStyle
                )

            }





        }
    }
}



@Composable
private fun ToolbarIcon(
    item: ToolbarItem,
    dotShift: Dp = 0.dp,
    responsiveToolbarStyle: ResponsiveToolbarStyle,
    isFocusable: Boolean,
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
) {

    // State to track hover
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    if(item.labelResourceId == null){
        BoxedIcon(
            item,
            responsiveToolbarStyle,
            interactionSource,
            isHovered,
            isFocusable,
            isExpanded,
            onExpandChange,
            dotShift,
        )

    }else {

        // Only a desktop names the keys: a phone has its keyboard on the screen
        NoteeTooltip(
            labelResourceId = item.labelResourceId,
            shortcut = item.shortcut?.takeIf { platformIsDesktop() }?.keysName(getPlatform().platformOs),
        ) {

            BoxedIcon(
                item,
                responsiveToolbarStyle,
                interactionSource,
                isHovered,
                isFocusable,
                isExpanded,
                onExpandChange,
                dotShift,
            )

        }


    }



}

@Composable
fun BoxedIcon(
    item: ToolbarItem,
    responsiveToolbarStyle: ResponsiveToolbarStyle,
    interactionSource: MutableInteractionSource,
    isHovered: Boolean,
    isFocusable: Boolean,
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    dotShift: Dp = 0.dp,
) {

    // A button that cannot be clicked now, like Undo with nothing to undo, is faded and does not
    // light up under the mouse
    val isLit = item.isEnabled && (isHovered || isExpanded)

    Box(
        modifier = Modifier.size(if (item.isSpacer) responsiveToolbarStyle.iconSize * 0.4f else responsiveToolbarStyle.iconSize)
            .pointerHoverIcon(if (item.isEnabled && !item.isSpacer) PointerIcon.Hand else PointerIcon.Default)
            .hoverable(interactionSource = interactionSource).padding(SmallPadding).then(
                // The spacer's dot is drawn shifted, its box stays where the row put it
                if (item.isSpacer) Modifier.drawBehind {
                    translate(left = dotShift.toPx()) {
                        drawRoundRect(color = responsiveToolbarStyle.spacerTint, cornerRadius = CornerRadius(4.dp.toPx()))
                    }
                } else Modifier.background(
                    color = if (isLit) responsiveToolbarStyle.backgroundIconAccentColor else responsiveToolbarStyle.backgroundIconColor,
                    shape = RoundedCornerShape(4.dp)
                )
            ).focusProperties { canFocus = isFocusable }.clickable(enabled = item.isEnabled) {
                if (item.dropdownItems != null) {
                    onExpandChange(!isExpanded)
                } else item.action?.invoke()
            }) {

        if (!item.isSpacer) {

            Icon(
                item.icon!!,
                modifier = Modifier.size(responsiveToolbarStyle.iconSize),
                contentDescription = if(item.labelResourceId == null) item.icon.name else stringResource(item.labelResourceId),
                tint = when {
                    !item.isEnabled -> responsiveToolbarStyle.iconTint.copy(alpha = DISABLED_ICON_ALPHA)
                    isLit -> responsiveToolbarStyle.iconTintAccent
                    else -> responsiveToolbarStyle.iconTint
                },
            )

            ToolbarDropDownMenu(
                isExpanded = isExpanded,
                onExpandChange = onExpandChange,
                directAccessToSubMenu = true,
                isFocusable = isFocusable,
                toolbarItems = listOf(item),
            )

        }
    }
}

// The number of a toolbar's first items that fit in room, each a button of iconSize or a spacer's
// dot (0.4 of it, as ToolbarIcon draws it). All of them when they fit; otherwise as many as leave
// room for the « ⋮ » button, at least one, and never ending on a dot
internal fun toolbarVisibleCount(isSpacer: List<Boolean>, room: Dp, iconSize: Dp, overflowSize: Dp): Int {
    fun widthOf(spacer: Boolean) = if (spacer) iconSize * 0.4f else iconSize
    val whole = isSpacer.fold(0.dp) { sum, spacer -> sum + widthOf(spacer) }
    if (whole <= room) return isSpacer.size
    var width = 0.dp
    var count = 0
    for (spacer in isSpacer) {
        if (width + widthOf(spacer) > room - overflowSize) break
        width += widthOf(spacer)
        count++
    }
    while (count > 1 && isSpacer[count - 1]) count--
    return count.coerceAtLeast(1)
}
