package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.explorer.Bonsai
import com.melanoxy.noteelus.ui.components.explorer.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.explorer.ExplorerElement
import com.melanoxy.noteelus.ui.components.explorer.ExplorerTree
import com.melanoxy.noteelus.ui.components.explorer.FolderElement
import com.melanoxy.noteelus.ui.components.explorer.HookElement
import com.melanoxy.noteelus.ui.components.explorer.NoteElement
import com.melanoxy.noteelus.ui.components.explorer.tree.Tree
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.searchbar_search_hint

@Composable
fun ActionBar(
    modifier: Modifier = Modifier,
    actionBarUiState: ActionBarUiState,
) {

    if (platformIsDesktop()) {
        DesktopActionBar(
            modifier = modifier.fillMaxHeight(),
            actionBarUiState = actionBarUiState,
        )
    } else {
        MobileActionBar(
            modifier = modifier.fillMaxSize(),
            actionBarUiState = actionBarUiState,
        )
    }

}


