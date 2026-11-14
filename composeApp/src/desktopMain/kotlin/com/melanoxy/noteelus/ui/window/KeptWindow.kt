package com.melanoxy.noteelus.ui.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlin.math.roundToInt

// The smallest window, in points: the compact layout with its tab bar, a few lines and the toolbar
const val MIN_WINDOW_WIDTH = 440
const val MIN_WINDOW_HEIGHT = 480

// Sets the window's smallest size without the window ever being that small. A window is made
// small (80 by 32 on the Mac) and takes the state's size only when Compose applies it, after the
// content is composed: setMinimumSize enlarges a window that is smaller than the minimum at once,
// so the window went 80x32, 440x480, then 720x660, and on the Mac the late native notice of the
// 440x480 step could land after the 720x660 one. The window then stayed at the minimum, the state
// followed it, and the minimum was written over the kept size (13 November, 3 launches of 120 on
// a loaded Mac). So the window first takes the size the state holds, then the minimum is set
fun setMinimumSizeKeepingTheSize(window: java.awt.Window, state: WindowState) {
    val size = state.size
    val isSmallerThanTheMinimum = window.width < MIN_WINDOW_WIDTH || window.height < MIN_WINDOW_HEIGHT
    if (state.placement == WindowPlacement.Floating && size.isSpecified && isSmallerThanTheMinimum) {
        window.setSize(
            maxOf(size.width.value.roundToInt(), MIN_WINDOW_WIDTH),
            maxOf(size.height.value.roundToInt(), MIN_WINDOW_HEIGHT),
        )
    }
    window.minimumSize = java.awt.Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
}

// Where a kept window goes back to: its place when there is a screen there now, else where the
// system puts a new window. Never larger than the screen it opens on
data class WindowPlace(val position: WindowPosition, val size: DpSize)

// The strip at the top of a window that must be on a screen for the user to take it and drag it
private const val TITLE_BAR_HEIGHT = 28
private const val GRAB_WIDTH = 80
private const val GRAB_HEIGHT = 10

fun placeOnScreens(kept: WindowBounds, screens: List<Rectangle> = screenBounds()): WindowPlace {
    // Never larger than the screen it opens on, nor smaller than the compact layout
    fun widthOn(screen: Rectangle?) = kept.width.coerceIn(MIN_WINDOW_WIDTH, maxOf(MIN_WINDOW_WIDTH, screen?.width ?: kept.width))
    fun heightOn(screen: Rectangle?) = kept.height.coerceIn(MIN_WINDOW_HEIGHT, maxOf(MIN_WINDOW_HEIGHT, screen?.height ?: kept.height))
    // The title bar at the width the window will have there: one kept across two screens, cut to
    // the one that is left, would otherwise open with nothing of it in sight
    val screen = screens.firstOrNull { screen ->
        val titleBar = Rectangle(kept.x, kept.y, widthOn(screen), TITLE_BAR_HEIGHT)
        screen.intersection(titleBar).let { it.width >= GRAB_WIDTH && it.height >= GRAB_HEIGHT }
    }
    // The screen it was on, or the first one for its size when that screen is gone
    val fitsIn = screen ?: screens.firstOrNull()
    val position = if (screen != null || screens.isEmpty()) WindowPosition(kept.x.dp, kept.y.dp) else WindowPosition.PlatformDefault
    return WindowPlace(position, DpSize(widthOn(fitsIn).dp, heightOn(fitsIn).dp))
}

// The screens there are now, in the windows' units
fun screenBounds(): List<Rectangle> =
    if (GraphicsEnvironment.isHeadless()) emptyList()
    else GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }

// The app has one window, whatever the layout (Avancé, the pane alone, Minimal): the user sets one
// size and place for the app (the owner, 14 November: « l'utilisateur règle qu'une taille d'app »). A
// change of layout never moves nor resizes it, so nothing here follows the layout: the window is kept
// as the user moves and resizes it, and main() opens it there. Full screen and a maximised window
// are the system's, never kept
@Composable
fun KeepTheWindow(
    windowState: WindowState,
    noteeManager: NoteeManager,
) {
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(windowState.placement, windowState.position, windowState.size) }
            .collect { (placement, position, size) ->
                if (placement == WindowPlacement.Floating && position is WindowPosition.Absolute && size.isSpecified) {
                    noteeManager.keepWindowBounds(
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
