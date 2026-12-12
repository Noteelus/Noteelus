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
import androidx.compose.ui.input.key.Key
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

    // A colour laid over another, as the lit band over the menu
    private fun over(top: Color, under: Color) = Color(
        red = top.red * top.alpha + under.red * (1 - top.alpha),
        green = top.green * top.alpha + under.green * (1 - top.alpha),
        blue = top.blue * top.alpha + under.blue * (1 - top.alpha),
    )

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

            // The container is the menu's colour, raised over the card in the dark theme, in the
            // inset that runs around the entries
            val container = scene.colorAt(first.left.toInt() - 2, first.center.y.toInt())
            assertTrue(near(container, colors.menuBg), "the container is the menu's colour, it is $container")
            // Its corners are rounded: the colour under it shows at the very corner of the surface,
            // the inset above the first entry
            val surfaceTop = first.top.toInt() - 4
            val surfaceLeft = first.left.toInt() - 4
            assertTrue(!near(scene.colorAt(surfaceLeft, surfaceTop), colors.menuBg), "the top left corner is rounded")
            assertTrue(near(scene.colorAt(surfaceLeft + 10, surfaceTop + 2), colors.menuBg), "the surface starts there")
            assertTrue(!near(scene.colorAt(last.right.toInt() + 3, last.bottom.toInt() + 3), colors.menuBg), "the bottom right corner is rounded")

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

    // The measures of docs/design/menus.md, so that a menu never goes back to Material's look: an
    // entry 32 dp high and not 48, a container rounded by 10 dp and not 4, an entry lit in a rounded
    // band inset from the edges and not across the whole width. Then the keys light an entry too
    private fun checkTheMeasures(themeMode: ThemeMode, colors: NoteeColors) {
        val scene = menuScene(themeMode)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Copier")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val entry = scene.boundsOf(isText("Copier"))!!
            assertEquals(PointerMenuSizes.entryHeight.value, entry.height, "an entry's height")

            // At 2 px from the container's corner, a radius of 4 is still inside the surface, one of
            // 10 is not
            val left = entry.left.toInt() - 4
            val top = entry.top.toInt() - 4
            assertTrue(!near(scene.colorAt(left + 2, top + 2), colors.menuBg), "the container's corners are rounded by 10 dp")
            assertTrue(near(scene.colorAt(left + 10, top + 10), colors.menuBg), "the container is there")

            // Under the pointer, the band is lit inside the inset, the inset is not, nor the band's corner
            val y = entry.center.y.toInt()
            assertTrue(near(scene.colorAt(entry.left.toInt() + 4, y), colors.menuBg), "no band before the pointer comes")
            scene.hoverAt(entry.center.x, entry.center.y)
            scene.renderFrame()
            val lit = over(colors.menuLit, colors.menuBg)
            waitFor("the entry is lit") { near(scene.colorAt(entry.left.toInt() + 4, y), lit) }
            assertTrue(near(scene.colorAt(entry.left.toInt() - 2, y), colors.menuBg), "the band stops at the inset")
            assertTrue(near(scene.colorAt(entry.left.toInt() + 1, entry.top.toInt() + 1), colors.menuBg), "the band's corners are rounded")

            // The pointer leaves; the down arrow gives the first entry the focus, which lights it
            scene.hoverAt(5f, 5f)
            scene.renderFrame()
            waitFor("the entry is no longer lit") { near(scene.colorAt(entry.left.toInt() + 4, y), colors.menuBg) }
            scene.pressKey(Key.DirectionDown)
            scene.renderFrame()
            waitFor("the focus lights the entry") { near(scene.colorAt(entry.left.toInt() + 4, y), lit) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun theMenuKeepsItsMeasuresInTheLightTheme() = checkTheMeasures(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theMenuKeepsItsMeasuresInTheDarkTheme() = checkTheMeasures(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))

    // A sub-menu opens when the pointer rests on its entry, and closes when it rests on another
    @Test
    fun aSubMenuOpensUnderThePointer() {
        val scene = menuScene(ThemeMode.Light)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Aligner")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val aligner = scene.boundsOf(isText("Aligner"))!!
            scene.hoverAt(aligner.center.x, aligner.center.y)
            waitFor("the sub-menu is open") { scene.renderFrame(); scene.boundsOf(isText("Centre")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            assertEquals(aligner.top, scene.boundsOf(isText("Centre"))!!.top, 1f, "its first entry is level with its entry")
            val copier = scene.boundsOf(isText("Copier"))!!
            scene.hoverAt(copier.center.x, copier.center.y)
            waitFor("the sub-menu is closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.boundsOf(isText("Centre")) == null }
            assertTrue(chosen.isEmpty(), "nothing was chosen")
        } finally {
            scene.close()
        }
    }

    // The pointer rests on « Aligner », goes into its sub-menu and clicks « Centre »: chosen, all closed
    @Test
    fun anEntryOfASubMenuThePointerOpenedIsChosenByAClick() {
        val scene = menuScene(ThemeMode.Light)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Aligner")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val aligner = scene.boundsOf(isText("Aligner"))!!
            scene.hoverAt(aligner.center.x, aligner.center.y)
            waitFor("the sub-menu is open") { scene.renderFrame(); scene.boundsOf(isText("Centre")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val centre = scene.boundsOf(isText("Centre"))!!
            scene.hoverAt(centre.center.x, centre.center.y)
            scene.clickAt(centre.center.x, centre.center.y)
            waitFor("Centre is chosen") { scene.renderFrame(); chosen == listOf("Centre") }
            assertEquals(1, dismissed, "the menu closed")
        } finally {
            scene.close()
        }
    }

    // A click on « Aligner » while the pointer has opened its sub-menu keeps it open: the keys go into it
    @Test
    fun aClickOnTheEntryOfASubMenuThePointerOpenedKeepsItOpen() {
        val scene = menuScene(ThemeMode.Light)
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Aligner")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()
            val aligner = scene.boundsOf(isText("Aligner"))!!
            scene.hoverAt(aligner.center.x, aligner.center.y)
            waitFor("the sub-menu is open") { scene.renderFrame(); scene.boundsOf(isText("Centre")) != null }
            scene.clickAt(aligner.center.x, aligner.center.y)
            repeat(5) { scene.renderFrame(); scene.clockMillis += 500; Thread.sleep(50) }
            assertTrue(scene.boundsOf(isText("Centre")) != null, "the sub-menu is still open")
            scene.clickOn(isText("Centre"))
            waitFor("Centre is chosen") { scene.renderFrame(); chosen == listOf("Centre") }
        } finally {
            scene.close()
        }
    }

    @Test
    fun hoveringADisabledEntryClosesAnOpenSubMenuQuickly() {
        val menuEntries = listOf(
            NoteeMenuEntry.SubMenu("Aligner", entries = listOf(NoteeMenuEntry.Action("Centre") { chosen += "Centre" })),
            NoteeMenuEntry.Action("Réinitialiser", isEnabled = false) { chosen += "Réinitialiser" },
            NoteeMenuEntry.Action("Supprimer") { chosen += "Supprimer" },
        )
        val scene = TestScene {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                var isOpen by remember { mutableStateOf(true) }
                Box(Modifier.fillMaxSize().background(under)) {
                    NoteeMenu(
                        expanded = isOpen,
                        onDismissRequest = { dismissed++; isOpen = false },
                        entries = menuEntries,
                        at = Offset(100f, 100f),
                    )
                }
            }
        }
        try {
            scene.renderFrame()
            waitFor("the menu is open") { scene.boundsOf(isText("Aligner")) != null }
            scene.clockMillis += 5_000
            scene.renderFrame()

            val aligner = scene.boundsOf(isText("Aligner"))!!
            scene.hoverAt(aligner.center.x, aligner.center.y)
            waitFor("the sub-menu is open") { scene.renderFrame(); scene.boundsOf(isText("Centre")) != null }

            val disabled = scene.boundsOf(isText("Réinitialiser"))!!
            scene.hoverAt(disabled.center.x, disabled.center.y)
            waitFor("the sub-menu is closed") { scene.renderFrame(); scene.boundsOf(isText("Centre")) == null }
            assertTrue(
                near(scene.colorAt(disabled.left.toInt() + 4, disabled.center.y.toInt()), lightNoteeColors().menuBg),
                "the disabled entry is not visually lit on hover",
            )
        } finally {
            scene.close()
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
            assertTrue(near(scene.colorAt(entry.right.toInt() + 2, entry.center.y.toInt()), lightNoteeColors().menuBg))
            assertNotEquals(Color.Unspecified, scene.textColor(selectAll))

            scene.clickOn(isText(selectAll))
            waitFor("the whole text is selected, the selection is ${value.selection}") { value.selection == TextRange(0, 8) }
        } finally {
            scene.close()
        }
    }
}
