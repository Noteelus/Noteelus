package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheNavigationBar
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheStatusBar
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState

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
        adaptToSoftKeyboard = false,
        barBackdrop = { drawerState, paneIndex -> IosBarBackdrop(drawerState, paneIndex) },
    )
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun IosBarBackdrop(drawerState: DrawerState, paneIndex: Int) {
    val isPrettyView = paneIndex == 1
    val drawerOver = drawerState.targetValue != DrawerValue.Closed || drawerState.currentValue != DrawerValue.Closed
    val bottomColor = if (isPrettyView) Notee.colors.cardBg else MaterialTheme.colorScheme.background
    val topColor = when {
        drawerOver -> Notee.colors.drawerBg
        isPrettyView -> Notee.colors.cardBg
        else -> Notee.colors.windowBg
    }
    BehindTheNavigationBar(bottomColor, iconsOver = if (drawerOver) Notee.colors.drawerBg else bottomColor)
    BehindTheStatusBar(topColor)
}
