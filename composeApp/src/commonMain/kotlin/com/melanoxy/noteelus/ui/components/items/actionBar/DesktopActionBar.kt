package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.ui.components.tree.Bonsai
import com.melanoxy.noteelus.ui.components.tree.BonsaiStyle
import com.melanoxy.noteelus.ui.components.tree.node.Branch
import com.melanoxy.noteelus.ui.components.tree.node.Leaf
import com.melanoxy.noteelus.ui.components.tree.tree.Tree
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileShredder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Notes
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Save
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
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
    onActionClick: (ActionBarAction) -> Unit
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

    val spaceContentAlpha by animateFloatAsState(if (isToggled) 1f else 0f)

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
        //.animateContentSize(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(IntrinsicSize.Min),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top section with menu and settings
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
                            onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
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
                    modifier = Modifier,//.padding(bottom = DefaultPadding),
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
                            onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        }
                    )
                }
            }

            // Content section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    //.height(IntrinsicSize.Min)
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
                        items = listOf(
                            ToolbarItem(
                                icon = ActionbarIconPack.Pencil,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.Trash,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.FolderPlus,
                            ),
                            ToolbarItem(
                                isSpacer = true,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.Files,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.Cut,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.ClipboardPaste,
                            ),
                            ToolbarItem(
                                isSpacer = true,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.Focus2,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.Selector,
                            ),
                            ToolbarItem(
                                icon = ActionbarIconPack.SelectorInverted,
                            ),
                        ),
                    )




                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.outline, //TitaniumGrayColor,
                        thickness = 2.dp
                    )


                    Row(
                        modifier = Modifier
                            //.padding(BigPadding)
                            .padding(vertical = DefaultPadding),
                    ) {

                        NoteeSearchBar(
                            modifier = Modifier.weight(1f),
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
                            backgroundColor = SnowWhiteColor.copy(alpha = 0.4f), //IslandWhiteColor ,
                            onLeftClick = {},
                            onRightClick = { }
                        )


                    }
                    val tree = composeTree()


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



                    tree.expandAll() // todo for test

                }

                if (isToggled)
                    VerticalDivider(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = DefaultPadding)
                            .alpha(spaceContentAlpha),
                        color = TitaniumGrayColor.copy(alpha = 0.2f),
                        thickness = 2.dp
                    )

                // Icon column - Modified to ensure visibility
                Column(
                    modifier = Modifier
                        .wrapContentSize().padding(top = DefaultPadding),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Icon(
                        imageVector = ActionbarIconPack.Save,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.Dots,
                        contentDescription = "NoteStackAdd",
                        tint = TitaniumGrayColor,
                        modifier = Modifier
                            .padding(vertical = SmallPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )


                    Icon(
                        imageVector = ActionbarIconPack.BookmarkFilled,
                        contentDescription = "NoteStackAdd",
                        tint = SteelBlueColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )



                    Icon(
                        imageVector = ActionbarIconPack.FileShredder,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.FileDownload,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.FileSymlink,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )





                    Icon(
                        imageVector = ActionbarIconPack.Dots,
                        contentDescription = "NoteStackAdd",
                        tint = TitaniumGrayColor,
                        modifier = Modifier
                            .padding(vertical = SmallPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.FileTypeJpg,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.FileTypePdf,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                    Icon(
                        imageVector = ActionbarIconPack.Share,
                        contentDescription = "NoteStackAdd",
                        tint = RavenBlackColor,
                        modifier = Modifier
                            .padding(vertical = DefaultPadding)
                            .size(actionBarIconSizeScale) // Added explicit size
                    )

                }
            }
        }
    }
}

@Composable
fun composeTree(): Tree<String> =
    Tree {
        Branch("Animalia", customIcon = { Icon(
            imageVector = ActionbarIconPack.Folder,
            contentDescription = "NoteStackAdd",
            tint = RavenBlackColor,
            modifier = Modifier
                //.padding(vertical = DefaultPadding)
                .size(SmallIconSize) // Added explicit size
        ) }) {
            Branch("Chordata") {
                Branch("Mammalia") {
                    Branch("Carnivora") {
                        Branch("Canidae") {
                            Branch("Canis") {
                                Leaf("Wolf", customIcon = { NoteIcon() })
                                Leaf("Dog", customIcon = { NoteIcon() })
                            }
                        }
                        Branch("Felidae") {
                            Branch("Felis") {
                                Leaf("Cat", customIcon = { NoteIcon() })
                            }
                            Branch("Panthera") {
                                Leaf("Lion", customIcon = { NoteIcon() })
                            }
                        }
                    }
                }
            }
        }
        Branch("Plantae") {
            Branch("Solanales") {
                Branch("Convolvulaceae") {
                    Branch("Ipomoea") {
                        Leaf("Sweet Potato", customIcon = { NoteIcon() })
                    }
                }
                Branch("Solanaceae") {
                    Leaf("Potato", customIcon = { NoteIcon() })
                    Leaf("Tomato", customIcon = { NoteIcon() })
                }
            }
        }
    }

@Composable
fun NoteIcon() {
    Icon(
        imageVector = ActionbarIconPack.Notes,
        contentDescription = "NoteStackAdd",
        tint = RavenBlackColor,
        modifier = Modifier
            //.padding(vertical = DefaultPadding)
            .size(SmallIconSize) // Added explicit size
    )
}


@Composable
fun BonsaiContent(
    tree: Tree<String>,
    modifier: Modifier
) {
    Bonsai(
        tree = tree,
        style = BonsaiStyle(
            nodeNameStartPadding = 4.dp,
        ),
        modifier = modifier
    )
}

@Composable
private fun EmojiIcon(emoji: String) {
    androidx.compose.material.Text(emoji)
}