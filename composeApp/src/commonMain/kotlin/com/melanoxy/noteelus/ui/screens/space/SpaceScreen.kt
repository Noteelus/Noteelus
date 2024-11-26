package com.melanoxy.noteelus.ui.screens.space

import androidx.compose.foundation.layout.*
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SpaceScreen(
    uiState: SpaceUiState,
    onNavigateToSecond: (Int) -> Unit,
) {

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

       Text(
            text = uiState.title,
            style = MaterialTheme.typography.body1
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onNavigateToSecond(0) },
            modifier = Modifier
        ) {
            Text("Go to Editor Screen")
        }


        Button(
            onClick = { onNavigateToSecond(1) },
            modifier = Modifier
        ) {
            Text("Go to Notee Screen")
        }


    }
}
