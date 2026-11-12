package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlin.test.Test
import kotlin.test.assertContentEquals

// The handle and the + of a block fade by fadedBy, which reads the alpha while drawing only, where
// they faded by Modifier.alpha: the pixels must be the same at every step of a fade, a child that
// reaches out of its parent and a shadow included
class PaneFadeTest {

    @Composable
    private fun Faded(modifier: Modifier) {
        Box(Modifier.fillMaxSize().background(Color.White)) {
            Box(Modifier.offset(100.dp, 100.dp).size(60.dp, 30.dp).wrapContentSize(unbounded = true).then(modifier)) {
                Box(Modifier.size(120.dp, 50.dp).shadow(4.dp, CircleShape).background(Color(0xFFFF7A59), CircleShape))
                Box(Modifier.align(Alignment.Center).size(10.dp).background(Color(0xFF3B82F6)))
                // Out of the faded box, which Modifier.alpha clips while it is not opaque
                Box(Modifier.offset(110.dp, 10.dp).size(30.dp).background(Color(0xFF10B981)))
            }
        }
    }

    private fun picture(content: @Composable () -> Unit): ByteArray = TestScene(content = content).use { scene ->
        scene.isDrawnByTheTestOnly = true
        scene.renderFrame()
        scene.png()
    }

    @Test
    fun aFadeDrawsWhatModifierAlphaDrew() {
        for (alpha in listOf(0f, 0.01f, 0.4f, 0.99f, 1f)) {
            val before = picture { Faded(Modifier.alpha(alpha)) }
            val after = picture { Faded(Modifier.fadedBy(mutableFloatStateOf(alpha))) }
            assertContentEquals(before, after, "the pixels differ at alpha $alpha")
        }
    }
}
