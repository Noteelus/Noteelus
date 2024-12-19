package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle

@Composable
fun CompositionScreen(
    compositionUiState: CompositionUiState
) {

    val compositionItems by compositionUiState.compositionItemList.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp)
    ) {

        items(
            items = compositionItems,
            key = { item -> item.index }
        ) { item ->


       /*     val backgroundColor = if (item.index % 2 == 0) {
                Color.Red//Color(0xFFF3F4F6) // Light gray for even items
            } else {
                Color.Blue//Color(0xFFE5E7EB) // Darker gray for odd items
            }*/

            when(item){
                is CompositionItem.Title -> NoteeTitle(
                    modifier = Modifier,//.background(backgroundColor),
                    uiState = item.uiState
                )
                is CompositionItem.Text -> {
                    if(item.text.isNotEmpty())
                        Text(
                            modifier = Modifier,
                                //.background(backgroundColor),
                            style = NoteeStyle().copy(
                                fontWeight = FontWeight.Normal
                            ),
                            text = item.text
                        )
                }
            }

        }
    }
}


/*
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        items(
            items = items,
            key = { item -> item }
        ) { item ->
            val index = items.indexOf(item)
            val backgroundColor = if (index % 2 == 0) {
                Color(0xFFF3F4F6) // Light gray for even items
            } else {
                Color(0xFFE5E7EB) // Darker gray for odd items
            }

            Text(
                text = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = backgroundColor,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(16.dp)
            )
        }
    }
}*/
