package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTab
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.StormGrayColor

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

    Column(
        modifier = Modifier.padding(DefaultPadding)
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NoteeTab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                val color = if (selectedTab == 0) ElectricBlueColor else StormGrayColor
                BasicText(
                    "Note 1",
                    style = NoteeStyle().copy(color = color),
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                )
            }
            NoteeTab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                val color = if (selectedTab == 1) ElectricBlueColor else StormGrayColor
                BasicText(
                    "Note 2",
                    style = NoteeStyle().copy(color = color),
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                )
            }
            NoteeTab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                val color = if (selectedTab == 2) ElectricBlueColor else StormGrayColor
                BasicText(
                    "Note 3",
                    style = NoteeStyle().copy(color = color),
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                )
            }
            NoteeTab(selected = selectedTab == 3, onClick = { selectedTab = 3 }) {
                val color = if (selectedTab == 3) ElectricBlueColor else StormGrayColor
                BasicText(
                    "Note 4",
                    style = NoteeStyle().copy(color = color),
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                )
            }
        }
        //Box(Modifier.height(2.dp).fillMaxWidth().background(StormGrayColor))
    }
}
