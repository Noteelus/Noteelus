package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.IconSize
import kotlin.test.Test

// The grid of the drawer's actions, given less room than its padding and its lines need, as on a
// phone turned on its side with the keyboard up: what is in it shrinks or is cut, the app goes on
class VerticalGridTest {

    // Measured here, on the test's thread: what the grid throws fails the test
    private fun showGrid(
        width: Int,
        height: Int,
        horizontalArrangement: Arrangement.Horizontal = Arrangement.Start
    ) {
        val scene = ImageComposeScene(400, 400, Density(1f)) {
            Box(Modifier.size(width.dp, height.dp)) {
                VerticalGrid(
                    modifier = Modifier.height(IconSize * 3f),
                    columns = 4,
                    horizontalArrangement = horizontalArrangement
                ) {
                    repeat(8) { Box(Modifier.size(IconSize)) }
                }
            }
        }
        try {
            scene.render()
        } finally {
            scene.close()
        }
    }

    @Test
    fun aGridWithNoRoomAtAllGoesOn() = showGrid(width = 0, height = 0)

    @Test
    fun aGridSmallerThanItsPaddingGoesOn() = showGrid(width = 10, height = 10)

    @Test
    fun aGridShorterThanItsPaddingAndItsLinesGoesOn() = showGrid(width = 300, height = 12)

    @Test
    fun aGridSpreadOutNarrowerThanItsPaddingGoesOn() =
        showGrid(width = 10, height = 100, horizontalArrangement = Arrangement.SpaceEvenly)
}
