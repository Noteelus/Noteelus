package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun DesktopActionBar(
    modifier: Modifier, onActionClick: (ActionBarAction) -> Unit
) {

    var isToggled by remember { mutableStateOf(false) }

    val actionBarScale by animateDpAsState(
        targetValue = if (isToggled) IconSize else IconSize * 1.2f,
        animationSpec = spring(),
        label = ""
    )

    Column(
        modifier = modifier.padding(end = DefaultPadding).shadow(
            elevation = 1.dp,
            shape = RoundedCornerShape(
                topStart = CornerShapeMinSize,
                topEnd = CornerShapeMinSize,
                bottomEnd = CornerShapeMinSize
            )
        ).background(
            MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(
                topStart = CornerShapeMinSize,
                topEnd = CornerShapeMinSize,
                bottomEnd = CornerShapeMinSize
            )
        ).animateContentSize(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Column(
            modifier = Modifier.width(IntrinsicSize.Min).fillMaxHeight(),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Row(
                modifier = modifier.fillMaxWidth().padding(vertical = DefaultPadding, horizontal = SmallPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {

                Column(
                    modifier = Modifier.width(IntrinsicSize.Min),
                ) {

                    AnimatedIcon(animatedIconAnimation = AnimatedIconAnimation.MENU,
                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        animationType = AnimationType.CLICK,
                        modifier = Modifier.size(actionBarScale),
                        onClick = {
                            isToggled = !isToggled
                            onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        })

                    if (isToggled) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.outline,
                            thickness = 2.dp
                        )
                    }

                }

                if (isToggled) {

                    AnimatedIcon(
                        animatedIconAnimation = AnimatedIconAnimation.SETTINGS,
                        iconColor = MaterialTheme.colorScheme.outline,
                        animationType = AnimationType.HOVER,
                        withReverseAnimation = false,
                        modifier = Modifier.size(IconSize),
                        onClick = {
                            isToggled = !isToggled
                            onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        }
                    )

                }

            }

            if (isToggled) {

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(300.dp)
                ) {}

            }

        }


    }
}