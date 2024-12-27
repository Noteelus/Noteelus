package com.melanoxy.noteelus.ui.screens.space

import androidx.compose.foundation.layout.*
import androidx.compose.material.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.components.items.pictureItem.PictureItem

@Composable
fun SpaceScreen(
    uiState: SpaceUiState,
    onNavigateToSecond: (Int) -> Unit,
) {

    val picture by uiState.firstFileStateFlow.collectAsStateWithLifecycle()


    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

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
            picture?.let {
            PictureItem(
                modifier = Modifier.size(100.dp),
                pictureState = it
            )
            }



        }
    }

 /*   Column(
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


    }*/


}

