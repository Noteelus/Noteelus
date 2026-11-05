package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.AshGrayColor
import com.melanoxy.noteelus.ui.theme.CloudyGrayColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop

enum class LeftRightSide {
    Left,
    Right,
}

@Composable
fun LeftRightSelector(
    modifier: Modifier = Modifier,
    leftIcon: ImageVector? = null,
    rightIcon: ImageVector? = null,
    leftLabel: String,
    rightLabel: String,
    fontWeightLabel:FontWeight = if(platformIsDesktop())FontWeight.Normal else FontWeight.SemiBold,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeSide: LeftRightSide? = null,
    selectedSide: LeftRightSide? = activeSide,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    // An optional third side after the right one, lit on its own: the explorer's favourites filter.
    // endLitIcon is drawn while it is lit
    endIcon: ImageVector? = null,
    endLitIcon: ImageVector? = endIcon,
    endLabel: String = "",
    isEndLit: Boolean = false,
    onEndClick: () -> Unit = {},
) {

    val litSide = selectedSide ?: activeSide
    val isLeftLit = litSide == LeftRightSide.Left
    val isRightLit = litSide == LeftRightSide.Right

    val leftBg = if (isLeftLit) SnowWhiteColor else backgroundColor
    val rightBg = if (isRightLit) SnowWhiteColor else backgroundColor
    val leftContentColor = if (isLeftLit) CoralOrangeColor else MaterialTheme.colorScheme.inversePrimary
    val rightContentColor = if (isRightLit) CoralOrangeColor else MaterialTheme.colorScheme.inversePrimary

    Row(
        modifier = modifier,
    ){

        val startShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)

        Box(
            Modifier
                .fillMaxHeight()
                .clip(startShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = startShape)
                .background(leftBg)
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { selected = isLeftLit }
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onLeftClick() }
        ) {

            if(leftIcon != null) {

                Icon(
                    imageVector = leftIcon,
                    contentDescription = leftLabel,
                    tint = leftContentColor,
                    modifier = Modifier.align(Alignment.Center)
                )

            } else {

                Text(
                    text = leftLabel,
                    color = leftContentColor,
                    modifier = Modifier.padding(horizontal = DefaultPadding, vertical = SmallPadding).align(
                        Alignment.Center
                    ),
                    style = NoteeStyle().copy(
                        fontWeight = fontWeightLabel
                    )
                )

            }



        }

        val endShape = RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)
        // With a third side the right one sits in the middle, square
        val rightShape = if (endIcon != null) RectangleShape else endShape

        Box(
            Modifier
                .fillMaxHeight()
                .clip(rightShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = rightShape)
                .background(rightBg)
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { selected = isRightLit }
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onRightClick() }

        ) {

            if(rightIcon != null){
                Icon(
                    imageVector = rightIcon,
                    contentDescription = rightLabel,
                    tint = rightContentColor,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {

                Text(
                    text = rightLabel,
                    color = rightContentColor,
                    modifier = Modifier.padding(horizontal = DefaultPadding, vertical = SmallPadding).align(
                        Alignment.Center
                    ),
                    style = NoteeStyle().copy(
                        fontWeight = fontWeightLabel
                    )
                )
            }



        }

        if (endIcon != null) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .clip(endShape)
                    .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = endShape)
                    .background(if (isEndLit) SnowWhiteColor else backgroundColor)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { selected = isEndLit }
                    .clickable(
                        showRipple = true,
                        role = Role.Button
                    ) { onEndClick() }
                    .padding(horizontal = DefaultPadding),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isEndLit) endLitIcon ?: endIcon else endIcon,
                    contentDescription = endLabel,
                    tint = if (isEndLit) CoralOrangeColor else MaterialTheme.colorScheme.inversePrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

    }


}