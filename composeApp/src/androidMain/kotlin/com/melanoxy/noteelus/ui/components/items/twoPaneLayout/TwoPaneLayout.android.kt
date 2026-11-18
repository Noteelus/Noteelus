package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.layout.size
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.drive.DriveWarning
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.theme.BehindTheNavigationBar
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_padlock
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
) {
    MobileTwoPaneLayout(
        modifier = modifier,
        twoPaneLayoutUiState = twoPaneLayoutUiState,
        actionBarUiState = actionBarUiState,
        firstContent = firstContent,
        secondContent = secondContent,
        actionBar = actionBar,
        screenWidthDp = LocalConfiguration.current.screenWidthDp.dp,
        adaptToSoftKeyboard = true,
        barBackdrop = { BarBackdrop(it) },
        beforeFilesIcon = {
            // Only when Drive has a problem, beside the way to Réglages
            DriveWarning(size = IconSize)
        },
        beforeSettingsIcon = {
            // Beside the gear, in its colour and size: locks the app at once
            val appLock = currentKoinScope().getOrNull<AppLock>()
            if (appLock != null && appLock.canLock) {
                Icon(
                    imageVector = ActionbarIconPack.Lock,
                    contentDescription = stringResource(Res.string.lock_padlock),
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .size(IconSize)
                        .clickable { appLock.onPadlock() },
                )
            }
        },
    )
}

// The strip under the system's navigation bar goes on with the bottom bar, which then runs to the
// bottom of the screen and carries the handle. The drawer, over the bar, reaches down over the strip
// too: the strip stays the bar's colour under its scrim, and under its panel the panel's own colour is
// what the system's icons are drawn over
@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun BarBackdrop(drawerState: DrawerState) {
    val bar = MaterialTheme.colorScheme.background
    BehindTheNavigationBar(bar, iconsOver = if (drawerState.isOver()) Notee.colors.drawerBg else bar)
}

// Open, opening or closing: the drawer is over the bottom bar
@OptIn(ExperimentalMaterialApi::class)
private fun DrawerState.isOver() = targetValue != DrawerValue.Closed || currentValue != DrawerValue.Closed
