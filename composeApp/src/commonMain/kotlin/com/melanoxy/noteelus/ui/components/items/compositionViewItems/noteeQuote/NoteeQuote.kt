package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeQuote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.composition.NoteeInlineText
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTitleTextSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor

@Composable
fun NoteeQuote(
    modifier: Modifier = Modifier,
    quote: AnnotatedString,
) {

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().background(
            SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize)
        )
    ) {

        Row(
            modifier = modifier.height(IntrinsicSize.Min)
        ) {

            VerticalDivider(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(
                    RoundedCornerShape(1.dp)
                ), thickness = 8.dp, color = CoralOrangeColor
            )

            Spacer(
                modifier = Modifier.width(MediumPadding)
            )

            NoteeInlineText(
                modifier = Modifier
                    .wrapContentHeight()
                    .weight(1f),
                text = quote,
                style = NoteeStyle().copy(
                    color = RavenBlackColor,
                    fontSize = MediumTitleTextSize,
                    textAlign = TextAlign.Start,
                    lineHeight = MediumTitleTextSize * 1.2,
                    fontWeight = FontWeight.SemiBold,
                    fontStyle = FontStyle.Italic
                )
            )

        }
    }

}