package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun ActionBar(
    modifier: Modifier = Modifier,
    onActionClick: (ActionBarAction) -> Unit
) {

    Row(
        modifier = modifier
    ) {

        Button(onClick = {
            onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
        }) {
            Text("Drawer")
        }

        Button(onClick = {
            onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked)
        }) {
            Text("Switch")
        }

    }


}