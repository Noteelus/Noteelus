package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.feature.shell.actionBar.MobileDrawerHeaderIconSize
import com.melanoxy.noteelus.feature.shell.drive.DriveWarning
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheNavigationBar
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheStatusBar
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lock_padlock
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import org.koin.compose.currentKoinScope

@Composable
actual fun TwoPaneLayout(
    modifier: Modifier,
    twoPaneLayoutUiState: TwoPaneLayoutUiState,
    actionBarUiState: ActionBarUiState,
    firstContent: @Composable () -> Unit,
    secondContent: @Composable () -> Unit,
    actionBar: @Composable (ActionBarUiState) -> Unit,
    singlePaneContent: (@Composable () -> Unit)?,
    topBar: (@Composable () -> Unit)?,
) {
    MobileTwoPaneLayout(
        modifier = modifier,
        twoPaneLayoutUiState = twoPaneLayoutUiState,
        actionBarUiState = actionBarUiState,
        firstContent = firstContent,
        secondContent = secondContent,
        actionBar = actionBar,
        singlePaneContent = singlePaneContent,
        adaptToSoftKeyboard = true,
        barBackdrop = { drawerState, paneIndex -> BarBackdrop(drawerState, paneIndex) },
        beforeFilesIcon = {
            // Only when Drive has a problem, beside the way to Réglages
            DriveWarning(size = MobileDrawerHeaderIconSize, buttonSize = MobileDrawerHeaderButtonSize)
        },
        beforeSettingsIcon = {
            // Beside the gear, in its colour and size: locks the app at once
            val appLock = currentKoinScope().getOrNull<AppLock>()
            if (appLock != null && appLock.canLock) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Lock,
                    onClick = appLock::onPadlock,
                    tooltip = Res.string.lock_padlock,
                    size = MobileDrawerHeaderButtonSize,
                    iconSize = MobileDrawerHeaderIconSize,
                    tint = Notee.colors.icon.copy(alpha = 0.78f),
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
private fun BarBackdrop(drawerState: DrawerState, paneIndex: Int) {
    val isPrettyView = paneIndex == 1
    val drawerOver = drawerState.isOver()
    val bottomColor = if (isPrettyView) Notee.colors.cardBg else MaterialTheme.colorScheme.background
    val topColor = when {
        drawerOver -> Notee.colors.drawerBg
        isPrettyView -> Notee.colors.cardBg
        else -> Notee.colors.windowBg
    }
    BehindTheNavigationBar(bottomColor, iconsOver = if (drawerOver) Notee.colors.drawerBg else bottomColor)
    BehindTheStatusBar(topColor)
}

// Open, opening or closing: the drawer is over the bottom bar
@OptIn(ExperimentalMaterialApi::class)
private fun DrawerState.isOver() = targetValue != DrawerValue.Closed || currentValue != DrawerValue.Closed
