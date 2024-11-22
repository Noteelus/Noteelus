package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.model.AppConfiguration
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.theme.ActionBarSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding

@Composable
fun DesktopActionBar(
    modifier: Modifier,
    onActionClick: (ActionBarAction) -> Unit
) {

    var isToggled by remember { mutableStateOf(false) }

    val actionBarScale by animateDpAsState(
        targetValue = if (LocalAppConfiguration.current.windowSizeClass.heightSizeClass == WindowHeightSizeClass.Expanded) ActionBarSize else ActionBarSize * 0.7f,
        //animationSpec = spring(),
        label = ""
    )

    Row(
        modifier = modifier
            .padding(end = DefaultPadding)
            .background(
                MaterialTheme.colorScheme.onBackground,
                RoundedCornerShape(topStart = CornerShapeMinSize , topEnd = CornerShapeMinSize , bottomEnd = CornerShapeMinSize )
            )
            .animateContentSize()
    ) {

        Row(
            modifier = modifier
                .width(actionBarScale)
                .padding(DefaultPadding),
            verticalAlignment = Alignment.Top

        ) {

            Box(
                modifier = Modifier
                    .padding(DefaultPadding)
                    .clip(RoundedCornerShape(2.dp))
                    .aspectRatio(1f)
                    .wrapContentSize()
                    .clickable {
                        isToggled = !isToggled
                        onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                    }
            ) {

                Icon(
                    ActionbarIconPack.Menu2,
                    contentDescription = "tt",
                    modifier = Modifier.size(actionBarScale).offset(x = 2.dp, y = 2.dp),
                    tint = MaterialTheme.colorScheme.background.copy(alpha = 0.1f)
                )

                Icon(
                    ActionbarIconPack.Menu2,
                    contentDescription = "tt",
                    modifier = Modifier.size(actionBarScale),
                    tint = MaterialTheme.colorScheme.background//if (isHovered || isExpanded) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                )

            }

        }
        if(isToggled)
        Box(
            modifier = Modifier
                //.background(MaterialTheme.colorScheme.background)
                .fillMaxHeight()
                .width(250.dp)
        ){}

    }
}