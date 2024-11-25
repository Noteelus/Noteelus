package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTab
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabRow
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel, sharedComponentViewModel: SharedComponentViewModel
) {

    TwoPaneLayout(
        modifier = Modifier.fillMaxSize(),
        twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
        firstContent = {

            Column {

                NoteeTabContent()

                EditorScreen(
                    uiState = editorViewModel.uiState,
                    onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                )

            }


        },
        secondContent = {

            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF5F5F5))
            ) {
                Text(
                    "Right Panel", modifier = Modifier.align(Alignment.Center)
                )
            }

        },

        actionBar = {

            ActionBar(
                modifier = Modifier,
                onActionClick = sharedComponentViewModel::onActionClick
            )

        })


}

@Composable
fun NoteeTabContent() {

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Note 1", "Note 2", "Note 3", "Note 4")

    NoteeTabRow(
        selectedIndex = selectedTab,
        accentColor = MaterialTheme.colorScheme.secondary,
    ) {

        tabs.forEachIndexed { index, title ->

            NoteeTab(
                selected = selectedTab == index,
                onClick = { selectedTab = index },
                selectedTabColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Text(
                    text = title,
                    modifier = Modifier
                        .wrapContentSize()
                        .padding(bottom = SmallPadding)
                        .padding(horizontal = DefaultPadding)
                )
            }
        }
    }
}
