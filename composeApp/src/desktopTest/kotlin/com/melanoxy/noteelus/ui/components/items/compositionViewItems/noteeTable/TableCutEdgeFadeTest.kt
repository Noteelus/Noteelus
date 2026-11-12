package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

// A table wider than its pane fades where it is cut, on the side where more is hidden; one that fits
// is drawn as it is
class TableCutEdgeFadeTest {

    private fun redAt(contentWidth: Int, x: Int): Int {
        TestScene(200, 40) {
            val scroll = rememberScrollState()
            Box(Modifier.size(200.dp, 40.dp).background(Color.White)) {
                Box(Modifier.fadedAtTheCutEdges(scroll).horizontalScroll(scroll)) {
                    Box(Modifier.size(contentWidth.dp, 40.dp).background(Color.Black))
                }
            }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val image = ImageIO.read(ByteArrayInputStream(scene.png()))
            return (image.getRGB(x, 20) shr 16) and 0xFF
        }
    }

    @Test
    fun aWideTableFadesAtItsRightEdgeAndNotInItsMiddle() {
        assertTrue(redAt(600, 100) < 10, "the middle is faded")
        assertTrue(redAt(600, 198) > 150, "the cut edge does not fade")
    }

    @Test
    fun aTableThatFitsIsNotFaded() {
        assertTrue(redAt(150, 148) < 10, "a table that fits is faded")
    }
}
