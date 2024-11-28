package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun SearchBarEditor(
    modifier: Modifier = Modifier
) {


    Column(
        modifier = modifier.animateContentSize()
    ) {
        var checked by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ---- SEARCH ----
            NoteeSearchBar(
                modifier = Modifier
                    .padding(horizontal = DefaultPadding, vertical = SmallPadding)
                    .weight(1f),
                leadingIcon = Icons.Default.Search,
                hint = "Search"
            )

            Row(
                modifier = Modifier.height(DefaultBarSize * 0.8f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {


                LeftRightSelector(
                    leftIcon = NoteeIconPack.CaretLeft,
                    leftLabel = "previousItemFound",
                    onLeftClick = { /* TODO Handle left arrow click */ },
                    rightIcon = NoteeIconPack.CaretRight,
                    rightLabel = "nextItemFound",
                    onRightClick = { /*TODO Handle right arrow click */ }
                )

                RoundedCornerCheckbox(
                    isChecked = checked,
                    onValueChange = { checked = it },
                    modifier = Modifier.padding(start = DefaultPadding),
                    size = DefaultBarSize.value * 0.6f
                )

                Text(
                    text = "Replace", modifier = Modifier.padding(horizontal = DefaultPadding),
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Light
                    )
                )


            }

        }
// ---- REPLACE ----
        if (checked) {

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                LeftRightSelector(
                    modifier = Modifier.padding(start = DefaultPadding),
                    leftLabel = "Replace",
                    onLeftClick = { /* TODO Handle left arrow click */ },
                    rightLabel = "All",
                    onRightClick = { /*TODO Handle right arrow click */ }
                )

                Text(
                    text = ":",
                    modifier = Modifier.padding(horizontal = DefaultPadding),//.padding(horizontal = DefaultPadding, vertical = SmallPadding),
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Normal
                    )
                )

                NoteeSearchBar(
                    modifier = Modifier.padding(
                        horizontal = DefaultPadding,
                        vertical = SmallPadding
                    ).weight(1f),
                    hint = "Replace"
                )



            }

        }


        // todo replace bar below search bar

    }
}