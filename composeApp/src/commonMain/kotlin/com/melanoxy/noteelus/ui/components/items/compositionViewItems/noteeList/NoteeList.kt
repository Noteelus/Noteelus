package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle

// The lines of a list, each with its bullet, its number or its box. A box ticked here is
// written into the note by the view model
@Composable
fun NoteeList(
    modifier: Modifier = Modifier,
    uiState: NoteeListUiState,
) {

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DefaultPadding)
    ) {

        uiState.items.forEach { item ->

            Row(
                modifier = Modifier.padding(start = BigPadding * item.level),
                verticalAlignment = Alignment.CenterVertically
            ) {

                val isChecked = item.isChecked
                if (isChecked != null) {
                    RoundedCornerCheckbox(
                        isChecked = isChecked,
                        onValueChange = item.onCheckedChange,
                        size = 18f
                    )
                } else {
                    Text(
                        modifier = Modifier.widthIn(min = BigPadding),
                        text = item.number ?: if (item.level == 0) "•" else "◦",
                        style = NoteeStyle().copy(
                            fontWeight = FontWeight.Normal
                        )
                    )
                }

                NoteeInlineText(
                    modifier = Modifier.padding(start = MediumPadding),
                    text = item.text,
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Normal
                    )
                )

            }

        }

    }

}
