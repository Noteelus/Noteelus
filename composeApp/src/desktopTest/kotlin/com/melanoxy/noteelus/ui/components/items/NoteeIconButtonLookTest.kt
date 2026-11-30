package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_padlock
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The bars' icon buttons and their tooltips (docs/design/menus.md, « Tooltips and icon buttons »):
// a soft rounded band under the pointer, not a hard square; a tooltip that keeps clear of its
// button and inside the window, and goes on a click
class NoteeIconButtonLookTest {

    private val label = runBlocking { getString(Res.string.lock_padlock) }

    // A padlock at the window's top right, as on the Mac's title band
    private fun scene(themeMode: ThemeMode, background: Color) = TestScene {
        NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
            Box(Modifier.fillMaxSize().background(background).padding(top = 2.dp, end = 6.dp), contentAlignment = Alignment.TopEnd) {
                NoteeIconButton(icon = ActionbarIconPack.Lock, onClick = {}, tooltip = Res.string.lock_padlock)
            }
        }
    }

    private fun isButton(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    private fun isTooltip(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(30)
        }
        error("Timed out waiting until $what")
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    private fun over(top: Color, under: Color) = Color(
        red = top.red * top.alpha + under.red * (1 - top.alpha),
        green = top.green * top.alpha + under.green * (1 - top.alpha),
        blue = top.blue * top.alpha + under.blue * (1 - top.alpha),
    )

    private fun checkTheButtonAndItsTooltip(themeMode: ThemeMode, colors: NoteeColors) {
        val scene = scene(themeMode, colors.windowBg)
        try {
            scene.renderFrame()
            val button = scene.boundsOf(::isButton)!!
            assertTrue(abs(button.width - 24f) < 0.5f && abs(button.height - 24f) < 0.5f, "a 24 dp button, it is $button")

            // At rest nothing is drawn around the icon; under the pointer a soft band, rounded: its
            // very corner stays the bar's colour
            val corner = Pair(button.left.toInt() + 3, button.top.toInt() + 3)
            assertTrue(near(scene.colorAt(corner.first, corner.second), colors.windowBg), "nothing around the icon at rest")
            scene.hoverAt(button.center.x, button.center.y)
            scene.renderFrame()
            scene.clockMillis += 1_000
            scene.renderFrame()
            val lit = over(colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.3f), colors.windowBg)
            // The band fades in on the clock of the frames
            waitFor("the button is lit") { scene.clockMillis += 100; near(scene.colorAt(corner.first, corner.second), lit) }
            assertTrue(near(scene.colorAt(button.left.toInt(), button.top.toInt()), colors.windowBg), "the band's corners are rounded")

            // Half a second later the tooltip shows, under the button with a gap, inside the window
            waitFor("the tooltip shows") { scene.clockMillis += 200; scene.renderFrame(); scene.boundsOf(::isTooltip) != null }
            val tooltip = scene.boundsOf(::isTooltip)!!
            assertFalse(tooltip.overlaps(button), "the tooltip $tooltip covers its button $button")
            assertTrue(tooltip.top - button.bottom >= 6f, "a gap between the button and its tooltip")
            assertTrue(tooltip.right <= 800f && tooltip.left >= 0f, "the tooltip stays inside the window, it is $tooltip")

            // A click sends it away at once
            scene.clickAt(button.center.x, button.center.y)
            scene.renderFrame()
            waitFor("the tooltip is gone") { scene.renderFrame(); scene.boundsOf(::isTooltip) == null }
        } finally {
            scene.close()
        }
    }

    private fun Rect.overlaps(other: Rect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    @Test
    fun theButtonAndItsTooltipInTheLightTheme() = checkTheButtonAndItsTooltip(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theButtonAndItsTooltipInTheDarkTheme() = checkTheButtonAndItsTooltip(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))

    @Test
    fun backgroundPaddingLeavesUnlitMarginAroundHoverShape() {
        val colors = darkNoteeColors(DarkBackground.Graphite)
        val scene = TestScene {
            NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(colors.headerBg), contentAlignment = Alignment.TopStart) {
                    NoteeIconButtonBox(
                        onClick = {},
                        size = SmallIconSize,
                        backgroundPadding = 2.dp,
                        label = label,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.ChevronDown,
                            contentDescription = null,
                            tint = Notee.colors.icon.copy(alpha = 0.55f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        try {
            scene.renderFrame()
            val button = scene.boundsOf(::isButton)!!
            assertTrue(abs(button.width - 22f) < 0.5f && abs(button.height - 22f) < 0.5f, "a 22 dp button, it is $button")

            scene.hoverAt(button.center.x, button.center.y)
            scene.renderFrame()
            scene.clockMillis += 1_000
            scene.renderFrame()
            val lit = over(colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.3f), colors.headerBg)
            val innerCornerX = (button.left + 4f).toInt()
            val innerCornerY = (button.top + 4f).toInt()
            waitFor("the inset hover rectangle is lit") {
                scene.clockMillis += 100
                near(scene.colorAt(innerCornerX, innerCornerY), lit)
            }

            // All four outer 2 dp margins around the hover shape stay the unlit header background
            assertTrue(near(scene.colorAt(button.center.x.toInt(), button.top.toInt()), colors.headerBg), "top margin stays unlit")
            assertTrue(near(scene.colorAt(button.center.x.toInt(), (button.bottom - 1f).toInt()), colors.headerBg), "bottom margin stays unlit")
            assertTrue(near(scene.colorAt(button.left.toInt(), button.center.y.toInt()), colors.headerBg), "left margin stays unlit")
            assertTrue(near(scene.colorAt((button.right - 1f).toInt(), button.center.y.toInt()), colors.headerBg), "right margin stays unlit")
        } finally {
            scene.close()
        }
    }
}
