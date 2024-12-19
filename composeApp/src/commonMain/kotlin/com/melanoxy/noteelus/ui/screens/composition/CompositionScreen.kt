package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.ui.components.items.noteeTab.AdditionalTabAction
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.theme.ActionBarSize
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CloudyGrayColor
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.CornerShapeOutSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.IslandWhiteColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.PureWhiteColor
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.SteelGrayColor
import com.melanoxy.noteelus.ui.theme.SunsetOrangeColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop

@Composable
fun CompositionScreen(
    compositionUiState: CompositionUiState
) {

    val compositionItems by compositionUiState.compositionItemList.collectAsStateWithLifecycle()

    Card(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = DefaultPadding)
            .padding(horizontal = if(platformIsDesktop()) DefaultPadding else 0.dp),
        shape = RoundedCornerShape(if(platformIsDesktop()) CornerShapeInSize else 0.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if(platformIsDesktop()) DefaultElevation else 0.dp
        )
    ) {
        if(platformIsDesktop())
        Column (
            modifier = Modifier
                .fillMaxWidth()
                .height(SmallIconSize)
                .shadow(
                    elevation = BigElevation ,
                    /*shape = RoundedCornerShape(
                        topStart = CornerShapeInSize,
                        topEnd = CornerShapeInSize,
                        bottomStart = 0.dp,
                        bottomEnd = 0.dp
                    )*/
                )
                .background(SteelGrayColor),
            verticalArrangement = Arrangement.Bottom,

                /*.shadow(
                    elevation = DefaultElevation,
                    shape = RoundedCornerShape(
                        topStart = CornerShapeInSize,
                        topEnd = CornerShapeInSize,
                        bottomStart = 0.dp,
                        bottomEnd = 0.dp
                    )
                )*/
        ) {


            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ){

                /*LeftRightSelector(
                    modifier = Modifier.padding(SmallPadding),
                    leftIcon = NoteeIconPack.CaretLeft,
                    leftLabel = "previousNote",
                    onLeftClick = { *//*onAdditionalTabAction(AdditionalTabAction.OnPreviousNoteClicked)*//*}, // todo action
                    rightIcon = NoteeIconPack.CaretRight,
                    rightLabel = "nextNote",
                    onRightClick = { *//*onAdditionalTabAction(AdditionalTabAction.OnNextNoteClicked)*//* } // todo action
                )*/

            }

            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TitaniumGrayColor.copy(alpha = 0.3f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f)
                /*.border(
                    width = 2.dp,
                    color = Color.White,
                    shape = RoundedCornerShape(CornerShapeOutSize)
                )*/
                /*.shadow(
                    elevation = DefaultElevation,
                    shape = RoundedCornerShape(CornerShapeOutSize)
                )*/
                .background(/*SteelGrayColor*//*if(platformIsDesktop()) Color.White else */SnowWhiteColor),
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

                when (item) {
                    is CompositionItem.Title -> NoteeTitle(
                        modifier = Modifier,//.background(backgroundColor),
                        uiState = item.uiState
                    )

                    is CompositionItem.Text -> {
                        if (item.text.isNotEmpty())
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
