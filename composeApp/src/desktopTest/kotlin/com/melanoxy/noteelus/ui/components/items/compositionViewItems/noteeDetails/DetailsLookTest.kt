package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A :::details section reads as one container: its outline runs round the header and, open, round
// what it holds, whose words start under the title's; closed, the same outline holds the header
// alone, at the same place
class DetailsLookTest {

    private var isOpen by mutableStateOf(true)

    private fun scene(themeMode: ThemeMode) = TestScene {
        NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
            Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(20.dp)) {
                NoteeDetails(title = AnnotatedString("Titre"), isOpen = isOpen, onOpenChange = { isOpen = it }) {
                    Text("Le corps de la section")
                }
            }
        }
    }

    private fun isText(words: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == words } == true }
    private fun isHeader(node: SemanticsNode) = node.config.getOrNull(SemanticsActions.OnClick) != null

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    private fun TestScene.settle(): Rect {
        repeat(50) {
            renderFrame()
            boundsOf(::isHeader)?.takeIf { !it.isEmpty }?.let { return it }
            Thread.sleep(30)
        }
        error("No section on the screen")
    }

    private fun checkTheContainer(themeMode: ThemeMode, colors: NoteeColors) {
        isOpen = true
        val scene = scene(themeMode)
        try {
            val header = scene.settle()
            val title = scene.allBoundsOf(isText("Titre")).first()
            val body = scene.allBoundsOf(isText("Le corps de la section")).first()
            val outline = colors.borderSoft

            assertEquals(title.left, body.left, 1f, "the body's words start under the title's")
            assertTrue(body.left > header.left && body.right < header.right, "the body is inside the section's width")
            assertTrue(near(scene.colorAt(header.left.toInt(), body.center.y.toInt()), outline), "the outline runs beside the body")
            val x = body.center.x.toInt()
            val bottom = (body.bottom.toInt()..body.bottom.toInt() + 24).firstOrNull { y -> near(scene.colorAt(x, y), outline) }
            assertTrue(bottom != null, "the outline closes under the body")
            assertTrue(near(scene.colorAt(x, bottom + 3), colors.cardBg), "the page goes on under the outline")

            // Closed, the same outline round the header alone, where it was
            isOpen = false
            val closed = scene.settle()
            assertEquals(header.top, closed.top, "the header does not move")
            assertEquals(header.width, closed.width, "nor change its width")
            assertTrue(near(scene.colorAt(closed.left.toInt(), closed.center.y.toInt()), outline), "the outline holds the closed header")
            assertTrue(near(scene.colorAt(closed.center.x.toInt(), closed.bottom.toInt() + 3), colors.cardBg), "nothing under the closed header")
        } finally {
            scene.close()
        }
    }

    @Test
    fun theSectionIsOneContainerInTheLightTheme() = checkTheContainer(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theSectionIsOneContainerInTheDarkTheme() = checkTheContainer(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))
}
