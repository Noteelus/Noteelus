package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.menu_text_select_all
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// The app's menu: the toolbar's look in both themes, its entries' parts, and what each one does
class NoteeMenuLookTest {

    // A colour no theme has, under the menu, so that its rounded corners show
    private val under = Color(0xFF00C000)

    private val chosen = mutableListOf<String>()
    private var dismissed = 0

    private val entries = listOf(
        NoteeMenuEntry.Action("Copier", ActionbarIconPack.Files, shortcut = "⌘C") { chosen += "Copier" },
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.SubMenu("Aligner", entries = listOf(NoteeMenuEntry.Action("Centre") { chosen += "Centre" })),
        NoteeMenuEntry.Action("Supprimer", ActionbarIconPack.Trash, isDestructive = true) { chosen += "Supprimer" },
    )

    private fun menuScene(themeMode: ThemeMode) = TestScene {
        NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
            var isOpen by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize().background(under)) {
                NoteeMenu(
                    expanded = isOpen,
                    onDismissRequest = { dismissed++; isOpen = false },
                    entries = entries,
                    at = Offset(100f, 100f),
                )
            }
        }
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(50)
        }
        error("Timed out waiting until $what")
    }

    // The colour the text with that label is laid out in
    private fun TestScene.textColor(label: String): Color {
        val node = fullNode(label) ?: return Color.Unspecified
        val layouts = mutableListOf<TextLayoutResult>()
        javax.swing.SwingUtilities.invokeAndWait {
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        }
        return layouts.firstOrNull()?.layoutInput?.style?.color ?: Color.Unspecified
    }

    // The text node with that label, before rows merge their texts
    private fun TestScene.fullNode(label: String): SemanticsNode? {
        var found: SemanticsNode? = null
        allBoundsOf { node -> isText(label)(node).also { if (it && found == null) found = node } }
        return found
    }

    private fun near(a: Color, b: Color) =
        abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    private fun contrast(a: Color, b: Color): Double {
        val high = maxOf(a.luminance(), b.luminance()).toDouble()
        val low = minOf(a.luminance(), b.luminance()).toDouble()
        return (high + 0.05) / (low + 0.05)
    }

    // The ink of a text against the container: the pixel inside its bounds that stands out the most
    private fun TestScene.inkContrast(bounds: Rect, container: Color): Double {
        var best = 1.0
        for (y in bounds.top.toInt() until bounds.bottom.toInt() step 2) {
            for (x in bounds.left.toInt() until bounds.right.toInt() step 2) {
                best = maxOf(best, contrast(colorAt(x, y), container))
            }
        }
        return best
    }

    private fun checkTheLook(themeMode: ThemeMode, colors: NoteeColors) {
        val scene = menuScene(themeMode)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Copier")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val first = scene.boundsOf(isText("Copier"))!!
            val last = scene.boundsOf(isText("Supprimer"))!!

            // The container is the toolbar's menu's colour, inside the item's own padding
            val container = scene.colorAt(first.right.toInt() - 3, first.center.y.toInt())
            assertTrue(near(container, colors.cardBg), "the container is the card's colour, it is $container")
            // Its corners are rounded: the colour under it shows at the very corner of the surface,
            // 8 dp above the first entry
            val surfaceTop = first.top.toInt() - 8
            assertTrue(!near(scene.colorAt(first.left.toInt(), surfaceTop), colors.cardBg), "the top left corner is rounded")
            assertTrue(near(scene.colorAt(first.left.toInt() + 8, surfaceTop + 2), colors.cardBg), "the surface starts there")
            assertTrue(!near(scene.colorAt(last.right.toInt() - 1, last.bottom.toInt() + 7), colors.cardBg), "the bottom right corner is rounded")

            // The texts are the theme's: the label's, the shortcut's muted, the destructive one's red
            assertEquals(colors.text, scene.textColor("Copier"))
            assertEquals(colors.textMuted, scene.textColor("⌘C"))
            assertEquals(colors.error, scene.textColor("Supprimer"))
            assertTrue(scene.inkContrast(scene.fullNode("Copier")!!.boundsInRoot, container) >= 4.5, "the label reads on the container")
        } finally {
            scene.close()
        }
    }

    @Test
    fun theMenuHasTheToolbarsLookInTheLightTheme() = checkTheLook(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theMenuHasTheToolbarsLookInTheDarkTheme() = checkTheLook(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))

    @Test
    fun eachEntryDoesItsActionAndClosesTheMenu() {
        val scene = menuScene(ThemeMode.Light)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Aligner")) != null }
            // The sub-menu opens beside its entry, and its entry closes both
            scene.clickOn(isText("Aligner"))
            scene.renderFrame()
            waitFor("the sub-menu is open") { scene.boundsOf(isText("Centre")) != null }
            val subMenu = scene.boundsOf(isText("Centre"))!!
            val parent = scene.boundsOf(isText("Aligner"))!!
            assertTrue(subMenu.left >= parent.right - 1f, "the sub-menu opens at the right of its entry")
            scene.clickOn(isText("Centre"))
            scene.renderFrame()
            assertEquals(listOf("Centre"), chosen)
            assertEquals(1, dismissed)
        } finally {
            scene.close()
        }

        val again = menuScene(ThemeMode.Light)
        try {
            again.renderFrame()
            waitFor("the menu is open") { again.boundsOf(isText("Supprimer")) != null }
            again.clickOn(isText("Supprimer"))
            again.renderFrame()
            assertEquals(listOf("Centre", "Supprimer"), chosen)
            assertEquals(2, dismissed)
        } finally {
            again.close()
        }
    }

    // Outside the pane, as in the editor, Compose's own text menu is the app's menu, in its language
    @Test
    fun aRightClickInATextFieldOpensTheAppsMenu() = runBlocking {
        var value = TextFieldValue("un texte")
        val scene = TestScene {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    var shown by remember { mutableStateOf(value) }
                    Box(Modifier.fillMaxSize().background(under).padding(50.dp)) {
                        BasicTextField(
                            value = shown,
                            onValueChange = { shown = it; value = it },
                            modifier = Modifier.width(300.dp)
                        )
                    }
                }
            }
        }
        try {
            scene.renderFrame()
            val field = scene.textFields.first().second
            scene.rightClickAt(field.x, field.y)
            val selectAll = getString(Res.string.menu_text_select_all)
            waitFor("the app's menu is open") { scene.boundsOf(isText(selectAll)) != null }
            assertEquals(1, scene.popupCount, "one menu")
            scene.clockMillis += 5_000
            scene.renderFrame()
            val entry = scene.boundsOf(isText(selectAll))!!
            assertTrue(near(scene.colorAt(entry.right.toInt() - 3, entry.center.y.toInt()), lightNoteeColors().cardBg))
            assertNotEquals(Color.Unspecified, scene.textColor(selectAll))

            scene.clickOn(isText(selectAll))
            waitFor("the whole text is selected, the selection is ${value.selection}") { value.selection == TextRange(0, 8) }
        } finally {
            scene.close()
        }
    }
}
