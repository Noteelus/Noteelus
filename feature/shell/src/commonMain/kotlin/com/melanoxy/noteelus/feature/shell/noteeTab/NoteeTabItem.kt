package com.melanoxy.noteelus.feature.shell.noteeTab

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.platformIsDesktop


@Composable
fun NoteeTabItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedTabColor: Color,
    enableClickWhenSelected: Boolean = false,
    clickEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDesktop = platformIsDesktop()
    // In a tablet's band a tab is drawn as the desktop draws it
    val isRoomy = isDesktop || LocalTabsInBand.current
    val isBand = !isDesktop && LocalTabsInBand.current
    val clickModifier = when {
        !clickEnabled -> Modifier
        !selected -> Modifier.clickable(role = Role.Tab, onClick = onClick)
        enableClickWhenSelected -> Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Tab,
            onClick = onClick,
        )
        else -> Modifier
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = if (isRoomy) 8.dp else 4.dp, topEnd = if (isRoomy) 8.dp else 4.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(clickModifier),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (selected) selectedTabColor else if (isRoomy) Notee.colors.textMuted else MaterialTheme.colorScheme.surfaceTint
        ) {
            ProvideTextStyle(
                // The size of the title in the note's band beside it
                if (isBand) MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = if (selected) 14.sp else 13.sp,
                    lineHeight = 18.sp,
                ) else MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = if (selected) MaterialTheme.typography.bodyLarge.fontSize else MaterialTheme.typography.bodyLarge.fontSize * 0.9f
                )
            ) {
                content()
            }
        }
    }
}


