package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

data class TwoPaneLayoutUiState (
    val twoPaneLayoutEventSharedFlow: SharedFlow<TwoPaneEvent>,
    // ---- DESKTOP ----
    val splitPosition: Float = 0.5f,
    val paneMinSize: Dp = 250.dp,
    val isOnMinimalistVersionStateFlow: StateFlow<Boolean>,
    val isSecondScreenToFoldStateFlow: StateFlow<Boolean>,
    val onUnFoldSecondScreen: () -> Unit,
    // ---- MOBILE ----
    val onSwipeDetected: () -> Unit,
    val paneIndexStateFlow: StateFlow<Int>,
    val drawerValueStateFlow: StateFlow<DrawerState>,
    )