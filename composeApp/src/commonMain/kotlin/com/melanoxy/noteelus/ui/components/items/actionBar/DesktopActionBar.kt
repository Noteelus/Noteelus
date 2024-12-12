package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.HoverAccentIcon
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.explorer.Bonsai
import com.melanoxy.noteelus.ui.components.explorer.BonsaiStyle
import com.melanoxy.noteelus.ui.components.explorer.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.explorer.ExplorerElement
import com.melanoxy.noteelus.ui.components.explorer.ExplorerTree
import com.melanoxy.noteelus.ui.components.explorer.FolderElement
import com.melanoxy.noteelus.ui.components.explorer.HookElement
import com.melanoxy.noteelus.ui.components.explorer.NoteElement
import com.melanoxy.noteelus.ui.components.explorer.tree.Tree
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.searchbar_search_hint

@Composable
fun DesktopActionBar(
    modifier: Modifier,
    actionBarUiState: ActionBarUiState
) {

    var isToggled by remember { mutableStateOf(false) }

    val actionBarMenuIconSizeScale by animateDpAsState(
        targetValue = if (isToggled) IconSize else IconSize * 1.2f,
        animationSpec = spring(),
        label = ""
    )

    val actionBarIconSizeScale by animateDpAsState(
        targetValue = if (isToggled) SmallIconSize * 1.2f else SmallIconSize,
        animationSpec = spring(),
        label = ""
    )

    val actionBarExpansionSize by animateDpAsState(
        targetValue = if (isToggled) 300.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = ""
    )

    val spaceContentAlpha by animateFloatAsState(
        targetValue = if (isToggled) 1f else 0f,
        animationSpec = tween(
            durationMillis = 300, // Adjust duration as needed
            delayMillis = 100     // Add a 100ms delay
        )
    )


// ACTION BAR SHAPE
    Column(
        modifier = modifier
            .fillMaxHeight()
            .wrapContentHeight()
            .padding(end = DefaultPadding)
            .shadow(
                elevation = 1.dp,
                shape = RoundedCornerShape(
                    topStart = CornerShapeMinSize,
                    topEnd = CornerShapeMinSize,
                    bottomEnd = CornerShapeMinSize
                )
            )
            .background(
                MaterialTheme.colorScheme.tertiaryContainer,
                RoundedCornerShape(
                    topStart = CornerShapeMinSize,
                    topEnd = CornerShapeMinSize,
                    bottomEnd = CornerShapeMinSize
                )
            ),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        //CONTENT OF ACTIONBAR

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(IntrinsicSize.Min),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Top section with menu and settings ICONS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DefaultPadding, horizontal = SmallPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {

                Column(
                    modifier = Modifier.width(IntrinsicSize.Min),
                ) {

                    AnimatedIcon(
                        animatedIconAnimation = AnimatedIconAnimation.MENU,
                        iconColor = StormGrayColor,
                        animationType = AnimationType.CLICK,
                        modifier = Modifier.size(actionBarMenuIconSizeScale),
                        onClick = {
                            isToggled = !isToggled
                            actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        }
                    )

                    if (isToggled) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.outline,
                            thickness = 2.dp
                        )
                    }
                }

                if (isToggled)
                Text(
                    modifier = Modifier,
                    text = "Notee Explorer",
                    style = NoteeStyle(),
                    fontWeight = FontWeight.SemiBold
                )

                if (isToggled) {
                    AnimatedIcon(
                        animatedIconAnimation = AnimatedIconAnimation.SETTINGS,
                        iconColor = MaterialTheme.colorScheme.outline,
                        animationType = AnimationType.HOVER,
                        withReverseAnimation = false,
                        modifier = Modifier.size(IconSize),
                        onClick = {
                            isToggled = !isToggled
                            actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                        }
                    )
                }
            }

            // FOLDER SEARCH SECTION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(DefaultPadding),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.Center
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal =  if(isToggled) DefaultPadding else 0.dp)
                        .alpha(spaceContentAlpha)
                        .width(actionBarExpansionSize)
                ) {

                    if(isToggled)
                    ResponsiveToolbar(
                        modifier = Modifier.fillMaxWidth(),
                        responsiveToolbarStyle = ResponsiveToolbarStyle(
                            iconSize = SmallIconSize,
                            iconTint = StormGrayColor,
                            spacerTint = MaterialTheme.colorScheme.outline,
                            backgroundIconColor = SnowWhiteColor.copy(alpha = 0.4f),
                            iconTintAccent = CoralOrangeColor,
                            backgroundIconAccentColor = SnowWhiteColor,
                            toolbarPadding = SmallPadding,
                            backgroundToolbarColor = Color.Transparent,
                        ),
                        contentAlignment = Alignment.CenterEnd,
                        items = actionBarUiState.explorerToolItem,
                    )



                    if(isToggled)
                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.outline,
                        thickness = 2.dp
                    )

                    if(isToggled)
                    Row(
                        modifier = Modifier
                            .padding(vertical = DefaultPadding),
                    ) {

                        NoteeSearchBar(
                            modifier = Modifier.weight(1f),
                            accentColor = SteelBlueColor.copy(alpha = 0.8f),
                            noteeSearchBarUiState = NoteeSearchBarUiState(
                                leadingIcon = ActionbarIconPack.FolderSearch,
                                leadingIconSearchOptionListStateFlow = null,
                                hintResourceId = Res.string.searchbar_search_hint,
                                trailingHintStateFlow = null,
                                searchFieldValueStateFlow = MutableStateFlow(""),
                                onSearchBarTextFieldValueChange = {}),
                        )

                        LeftRightSelector(
                            modifier = Modifier.padding(start = DefaultPadding),
                            leftLabel = "Name",
                            rightLabel = "Date",
                            backgroundColor = SnowWhiteColor.copy(alpha = 0.4f),
                            onLeftClick = {},
                            onRightClick = { }
                        )


                    }

                    val tree = ExplorerTree(
                        listOf(
                            FolderElement(
                                id = 1,
                                name = "Folder 1",
                                children = listOf(
                                    NoteElement(
                                        id = 1,
                                        name = "Notee 1",
                                        children = listOf(
                                            HookElement(
                                                id = 1,
                                                name = "Hook 1"
                                            ),
                                            HookElement(
                                                id = 2,
                                                name = "Hook 2"
                                            )
                                        )
                                    ),
                                    NoteElement(
                                        id = 2,
                                        name = "Notee 2",
                                        children = emptyList()
                                    )

                                )
                            ),
                            FolderElement(
                                id = 2,
                                name = "Folder 2",
                                children = emptyList()
                            )
                        )
                    )

                    if(isToggled)
                    Box(
                        modifier = Modifier
                            .padding(horizontal = DefaultPadding)
                            .padding(bottom = MediumPadding)
                    ){

                        BonsaiContent(
                            tree = tree,
                            modifier = Modifier
                                .border(1.dp, StormGrayColor.copy(alpha = 0.2f), RoundedCornerShape(CornerShapeMinSize))
                                .background(SnowWhiteColor, RoundedCornerShape(CornerShapeMinSize))
                        )

                    }


                }

                if (isToggled)
                    VerticalDivider(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = DefaultPadding),
                        color = TitaniumGrayColor.copy(alpha = 0.2f),
                        thickness = 2.dp
                    )

                // Icon column - Modified to ensure visibility
                Column(
                    modifier = Modifier
                        .fillMaxHeight()  // This ensures the Column has vertical space
                        .wrapContentWidth()
                        .padding(top = DefaultPadding),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {


                    actionBarUiState.actionItems.forEach { actionItem ->

                        HoverAccentIcon(
                            modifier = Modifier
                                .padding(vertical = DefaultPadding)
                                .size(actionBarIconSizeScale),
                            imageVector = actionItem.imageVector,
                            tint = actionItem.iconTint ?: if(actionItem .imageVector == ActionbarIconPack.Dots) MaterialTheme.colorScheme.surfaceTint else MaterialTheme.colorScheme.onPrimaryContainer,
                            accentColor = MaterialTheme.colorScheme.outline,
                            onClick = actionItem.onClick
                        )

                    }

                }
            }
        }
    }
}

@Composable
fun BonsaiContent(
    tree: Tree<ExplorerElement>,
    modifier: Modifier
) {
    Bonsai(
        tree = tree,
        style = ExplorerBonsaiStyle(),
        modifier = modifier,
        onClick = {
            tree.clearSelection()
            tree.toggleSelection(it)
        }
    )
}