package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.AshGrayColor
import com.melanoxy.noteelus.ui.theme.CloudyGrayColor
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop

@Composable
fun LeftRightSelector(
    modifier: Modifier = Modifier,
    leftIcon: ImageVector? = null,
    rightIcon: ImageVector? = null,
    leftLabel: String,
    rightLabel: String,
    fontWeightLabel:FontWeight = if(platformIsDesktop())FontWeight.Normal else FontWeight.SemiBold,
    backgroundColor: Color = MaterialTheme.colorScheme.primaryContainer,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit
) {

    Row(
        modifier = modifier,
    ){

        val startShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)

        Box(
            Modifier
                .fillMaxHeight()
                .clip(startShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = startShape)
                .background(backgroundColor)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onLeftClick() }
        ) {

            if(leftIcon != null) {

                Icon(
                    imageVector = leftIcon,
                    contentDescription = leftLabel,
                    modifier = Modifier.align(Alignment.Center)
                )

            } else {

                Text(
                    text = leftLabel,
                    color = MaterialTheme.colorScheme.inversePrimary,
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

        Box(
            Modifier
                .fillMaxHeight()
                .clip(endShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = endShape)
                .background(backgroundColor)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onRightClick() }

        ) {

            if(rightIcon != null){
                Icon(
                    imageVector = rightIcon,
                    contentDescription = rightLabel,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {

                Text(
                    text = rightLabel,
                    color = MaterialTheme.colorScheme.inversePrimary,
                    modifier = Modifier.padding(horizontal = DefaultPadding, vertical = SmallPadding).align(
                        Alignment.Center
                    ),
                    style = NoteeStyle().copy(
                        fontWeight = fontWeightLabel
                    )
                )
            }



        }

    }


}