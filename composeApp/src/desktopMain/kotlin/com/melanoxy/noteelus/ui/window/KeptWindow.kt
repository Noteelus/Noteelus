package com.melanoxy.noteelus.ui.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.melanoxy.noteelus.data.local.domain.model.WindowBounds
import com.melanoxy.noteelus.data.services.NoteeManager
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

// The smallest window, in points: the compact layout with its tab bar, a few lines and the toolbar
const val MIN_WINDOW_WIDTH = 440
const val MIN_WINDOW_HEIGHT = 480

// Where a kept window goes back to: its place when there is a screen there now, else where the
// system puts a new window. Never larger than the screen it opens on
data class WindowPlace(val position: WindowPosition, val size: DpSize)

// The strip at the top of a window that must be on a screen for the user to take it and drag it
private const val TITLE_BAR_HEIGHT = 28
private const val GRAB_WIDTH = 80
private const val GRAB_HEIGHT = 10

fun placeOnScreens(kept: WindowBounds, screens: List<Rectangle> = screenBounds()): WindowPlace {
    val titleBar = Rectangle(kept.x, kept.y, kept.width, TITLE_BAR_HEIGHT)
    val screen = screens.firstOrNull { screen ->
        screen.intersection(titleBar).let { it.width >= GRAB_WIDTH && it.height >= GRAB_HEIGHT }
    }
    // The screen it was on, or the first one for its size when that screen is gone
    val fitsIn = screen ?: screens.firstOrNull()
    val width = kept.width.coerceIn(MIN_WINDOW_WIDTH, maxOf(MIN_WINDOW_WIDTH, fitsIn?.width ?: kept.width))
    val height = kept.height.coerceIn(MIN_WINDOW_HEIGHT, maxOf(MIN_WINDOW_HEIGHT, fitsIn?.height ?: kept.height))
    val position = if (screen != null || screens.isEmpty()) WindowPosition(kept.x.dp, kept.y.dp) else WindowPosition.PlatformDefault
    return WindowPlace(position, DpSize(width.dp, height.dp))
}

// The screens there are now, in the windows' units
fun screenBounds(): List<Rectangle> =
    if (GraphicsEnvironment.isHeadless()) emptyList()
    else GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }

// Each mode has its window: the one it is in follows the user's moves and resizes, and a switch to
// another mode takes the size and place that mode was left at. Full screen and a maximised window
// are the system's, never kept
@Composable
fun KeepTheWindow(windowState: WindowState, noteeManager: NoteeManager) {
    val mode by noteeManager.layoutModeStateFlow.collectAsState()
    // The first mode's window is the one the window opened with
    val hasStarted = remember { AtomicBoolean(false) }
    LaunchedEffect(mode) {
        val kept = noteeManager.windowBoundsStateFlow.value[mode]
        if (hasStarted.getAndSet(true) && kept != null && windowState.placement == WindowPlacement.Floating) {
            val place = placeOnScreens(kept)
            windowState.size = place.size
            if (place.position.isSpecified) windowState.position = place.position
        }
        snapshotFlow { Triple(windowState.placement, windowState.position, windowState.size) }
            .collect { (placement, position, size) ->
                if (placement == WindowPlacement.Floating && position is WindowPosition.Absolute && size.isSpecified) {
                    noteeManager.keepWindowBounds(
                        mode,
                        WindowBounds(
                            x = position.x.value.roundToInt(),
                            y = position.y.value.roundToInt(),
                            width = size.width.value.roundToInt(),
                            height = size.height.value.roundToInt(),
                        ),
                    )
                }
            }
    }
}
