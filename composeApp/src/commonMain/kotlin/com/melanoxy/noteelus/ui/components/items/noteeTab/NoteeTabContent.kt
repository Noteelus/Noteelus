package com.melanoxy.noteelus.ui.components.items.noteeTab

import com.melanoxy.noteelus.utils.platformIsDesktop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun NoteeTabContent(
    modifier: Modifier = Modifier,
    noteeTabUiState: NoteeTabUiState
) {

    val tabs by noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()

    val selectedTabIndex by remember {
        derivedStateOf {
            tabs.indexOfFirst { it.selected }
        }
    }

    Row(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = SmallPadding),
        verticalAlignment = Alignment.Bottom
    ) {

        NoteeTabRow(
            selectedIndex = selectedTabIndex,
            accentColor = MaterialTheme.colorScheme.secondary,
            modifier = modifier.weight(1f)
        ) {

            tabs.forEachIndexed { index, noteTabStateItem ->

                NoteeTabItem(
                    selected = selectedTabIndex == index,
                    onClick = { noteeTabUiState.onTabClick(index) },
                    selectedTabColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {

                    Row(
                        modifier = Modifier
                            .wrapContentSize()
                            .padding(bottom = SmallPadding)
                            // Room around the title: the Mac has width to spare, the phone keeps it tight
                            .padding(horizontal = if (platformIsDesktop()) 12.dp else DefaultPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (noteTabStateItem.isFavorite) {
                            Icon(
                                imageVector = ActionbarIconPack.Bookmark,
                                contentDescription = "Bookmark",
                                modifier = Modifier
                                    .size(12.dp)
                                    .padding(end = 2.dp)
                            )
                        }
                        Text(
                            text = noteTabStateItem.title,
                            modifier = Modifier.wrapContentSize()
                        )
                    }

                }

            }
        }

        AdditionalTabOptionContent(
            modifier = Modifier.padding(bottom = SmallPadding),
            onAdditionalTabAction = noteeTabUiState.onAdditionalTabAction
        )

    }

}