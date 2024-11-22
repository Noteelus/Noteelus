package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor

@Composable
fun NoteeTab(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var tabWidth by remember { mutableStateOf(Dp.Unspecified) }
    val density = LocalDensity.current
    Box(modifier = modifier.clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).onGloballyPositioned {
        with(density) {
            tabWidth = it.size.width.toDp()
        }
    }.clickable(role = Role.Tab, onClick = onClick), contentAlignment = Alignment.Center
    ) {
        content()
        if (selected) {
            Box(Modifier.align(Alignment.BottomCenter).width(tabWidth).height(2.dp).background(
                ElectricBlueColor
            ))
        }
    }
}