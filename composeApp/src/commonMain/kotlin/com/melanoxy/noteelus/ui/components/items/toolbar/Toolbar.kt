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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.translate
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.database.model.keysName
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarDropDownMenu
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarItem
import com.melanoxy.noteelus.core.designsystem.toolbar.spacerDotShift
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.fadedAtTheCutEdges
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultSpaceExploreScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.HorizontalScrollbar
import com.melanoxy.noteelus.core.designsystem.scroller.ScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.rememberScrollbarAdapter
import com.melanoxy.noteelus.core.designsystem.utils.clickable
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.IconSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_toolbar_more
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
    // A finger's toolbar, which scrolls sideways with its scrollbar under it (the phone's), as against
    // a pointer's, which keeps what does not fit behind « ⋮ ». A test draws either
    isTouch: Boolean = !platformIsDesktop(),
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

        if (!isTouch) {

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
                                stringResource(Res.string.a11y_toolbar_more),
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
            // When the items do not all fit, at rest the visible part ends on a whole item, the room
            // left over shared between them, never in the middle of one (the Pixel pass, 14 November)
            val density = LocalDensity.current
            val restGap = remember(items, availableWidth, responsiveToolbarStyle.iconSize, density) {
                with(density) {
                    toolbarRestGapPx(
                        items.map { it.isSpacer }, availableWidth.roundToPx(),
                        responsiveToolbarStyle.iconSize.roundToPx(), (responsiveToolbarStyle.iconSize * 0.4f).roundToPx(),
                    )?.arrangement()
                }
            }

            Column(){

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // A soft fade where the row is cut, on the side where more of it is hidden:
                        // that it scrolls shows by it, as a wide table's does
                        .fadedAtTheCutEdges(scrollState, TOOLBAR_FADE)
                        .padding(bottom = DefaultPadding)
                        .background(responsiveToolbarStyle.backgroundToolbarColor)
                        .horizontalScroll(scrollState),
                    horizontalArrangement = restGap ?: Arrangement.SpaceEvenly,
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
                // An icon with no label of its own is not named by its drawing's file name, which is English
                contentDescription = item.labelResourceId?.let { stringResource(it) },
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

// How far the fade where a toolbar that scrolls sideways is cut reaches: a little over half an icon
private val TOOLBAR_FADE = 20.dp

// How the items of a toolbar that scrolls sideways are spaced at rest: gapPx pixels between each two of
// them, and one pixel more between the first extraPx pairs, so that the room left over is shared out
// to the pixel
internal data class ToolbarRestGap(val gapPx: Int, val extraPx: Int) {
    fun arrangement(): Arrangement.Horizontal = object : Arrangement.Horizontal {
        override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
            var at = 0
            sizes.forEachIndexed { index, size ->
                outPositions[index] = at
                at += size + gapPx + if (index < extraPx) 1 else 0
            }
        }
    }
}

// The spacing of the items of a toolbar that scrolls sideways, at rest, so that its visible part ends
// on a whole item, never in the middle of one: the next item starts at the edge or past it. The items
// that fit whole in roomPx, never ending on a dot, share what is left over between them. null when all
// the items fit: nothing scrolls, and they are spread as they were. In pixels, as each item is laid
// out in whole ones: a width counted in dp and rounded at each item drifts by a pixel or two over a row
internal fun toolbarRestGapPx(isSpacer: List<Boolean>, roomPx: Int, iconPx: Int, dotPx: Int): ToolbarRestGap? {
    fun widthOf(spacer: Boolean) = if (spacer) dotPx else iconPx
    if (isSpacer.sumOf(::widthOf) <= roomPx) return null
    var width = 0
    var count = 0
    for (spacer in isSpacer) {
        if (width + widthOf(spacer) > roomPx) break
        width += widthOf(spacer)
        count++
    }
    while (count > 1 && isSpacer[count - 1]) {
        width -= dotPx
        count--
    }
    if (count <= 1) return ToolbarRestGap(0, 0)
    val left = roomPx - width
    return ToolbarRestGap(left / (count - 1), left % (count - 1))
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
