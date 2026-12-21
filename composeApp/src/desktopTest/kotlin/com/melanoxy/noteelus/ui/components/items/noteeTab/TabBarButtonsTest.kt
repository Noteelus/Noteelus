package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_icon_maximize_minimize
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.tab_bar_next_note
import noteelus.composeapp.generated.resources.tab_bar_previous_note
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The tab bar's buttons: the « + » after the last tab, a square as high as a tab, lit around the
// pointer so that the hand does not hide it
class TabBarButtonsTest {

    private val newNote = runBlocking { getString(Res.string.action_item_new_note) }
    private val actions = mutableListOf<AdditionalTabAction>()

    private fun scene(themeMode: ThemeMode) = TestScene {
        NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
            NoteeTabContent(
                noteeTabUiState = NoteeTabUiState(
                    tabListStateFlow = MutableStateFlow(listOf("Courses", "Idées").mapIndexed { index, title -> NoteTabStateItem(index, index + 1L, title, index == 0) }),
                    onTabClick = {},
                    onAdditionalTabAction = { actions += it },
                ),
                withDriveWarning = false,
            )
        }
    }

    private fun isNewNote(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(newNote) == true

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

    private fun checkTheNewNoteButton(themeMode: ThemeMode, colors: NoteeColors) {
        val scene = scene(themeMode)
        try {
            // Nothing is there at rest: the pointer comes past the last tab
            fun isTab(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Idées" } == true
            waitFor("the tabs are there") { scene.renderFrame(); scene.boundsOf(::isTab)?.isEmpty == false }
            assertTrue(scene.boundsOf(::isNewNote) == null, "the « + » waits for the pointer")
            val lastTab = scene.boundsOf(::isTab)!!
            val corner = Pair(lastTab.right.toInt() + 8 + 3, lastTab.top.toInt() + 3)
            assertTrue(near(scene.colorAt(corner.first, corner.second), colors.windowBg), "nothing at rest")
            scene.hoverAt(lastTab.right + 20f, lastTab.center.y)
            waitFor("the « + » shows") { scene.renderFrame(); scene.boundsOf(::isNewNote)?.isEmpty == false }
            val button = scene.boundsOf(::isNewNote)!!
            assertEquals(NewNoteButtonSize.value, button.width, "a square as high as a tab")
            assertEquals(NewNoteButtonSize.value, button.height, "a square as high as a tab")

            // Under the pointer the band shows around it, the plus in its middle
            val lit = over(colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.3f), colors.windowBg)
            waitFor("the band shows around the pointer") {
                scene.clockMillis += 100
                near(scene.colorAt(button.left.toInt() + 3, button.top.toInt() + 3), lit)
            }
            val accent = (button.left.toInt()..button.right.toInt()).any { x ->
                scene.colorAt(x, button.center.y.toInt()).let { it.red - it.blue > 0.25f }
            }
            assertTrue(accent, "the plus shows in the accent")

            scene.clickAt(button.center.x, button.center.y)
            waitFor("a click asks for a new note") { actions == listOf(AdditionalTabAction.OnNewNoteClicked) }
        } finally {
            scene.close()
        }
    }

    // On a desktop the bar has no new-note button and no chevrons: the tabs and the « + » do it
    @Test
    fun aDesktopsTabBarHasNoNoteButtons() {
        val previous = runBlocking { getString(Res.string.tab_bar_previous_note) }
        val next = runBlocking { getString(Res.string.tab_bar_next_note) }
        val scene = scene(ThemeMode.Light)
        try {
            fun named(words: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(words) == true }
            repeat(5) { scene.renderFrame() }
            assertTrue(scene.boundsOf(named(previous)) == null, "no previous-note chevron on a desktop")
            assertTrue(scene.boundsOf(named(next)) == null, "no next-note chevron on a desktop")
            assertTrue(scene.boundsOf(::isNewNote) == null, "no new-note button at rest on a desktop")
        } finally {
            scene.close()
        }
    }

    // A phone keeps them: the two chevrons go to the note before and after the open one, and say so
    @Test
    fun aPhonesChevronsGoToThePreviousAndTheNextNote() {
        val previous = runBlocking { getString(Res.string.tab_bar_previous_note) }
        val next = runBlocking { getString(Res.string.tab_bar_next_note) }
        val scene = TestScene {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                AdditionalTabOptionContent(onAdditionalTabAction = { actions += it }, showsNoteButtons = true)
            }
        }
        try {
            fun named(words: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(words) == true }
            waitFor("the chevrons are there") { scene.renderFrame(); scene.boundsOf(named(next))?.isEmpty == false }
            assertTrue(scene.boundsOf(::isNewNote)?.isEmpty == false, "the new-note button is there")
            val left = scene.boundsOf(named(previous))!!
            val right = scene.boundsOf(named(next))!!
            assertTrue(left.right <= right.left, "the previous note's chevron comes first")
            assertEquals(left.height, right.height, "the same size")
            scene.clickAt(left.center.x, left.center.y)
            waitFor("a click on ‹ goes to the previous note") { actions == listOf(AdditionalTabAction.OnPreviousNoteClicked) }
            scene.clickAt(right.center.x, right.center.y)
            waitFor("a click on › goes to the next note") {
                actions == listOf(AdditionalTabAction.OnPreviousNoteClicked, AdditionalTabAction.OnNextNoteClicked)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun theNewNoteButtonInTheLightTheme() = checkTheNewNoteButton(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theNewNoteButtonInTheDarkTheme() = checkTheNewNoteButton(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))

    @Test
    fun theMaximizeIconIsVerticallyCenteredWithTheTabs() {
        val maximizeLabel = runBlocking { getString(Res.string.a11y_icon_maximize_minimize) }
        val scene = scene(ThemeMode.Dark)
        try {
            fun isTab(node: SemanticsNode) =
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Courses" } == true
            fun isMaximize(node: SemanticsNode) =
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(maximizeLabel) == true

            waitFor("the tab and maximize icon are laid out") {
                scene.renderFrame()
                scene.boundsOf(::isTab)?.isEmpty == false && scene.boundsOf(::isMaximize)?.isEmpty == false
            }
            val tab = scene.boundsOf(::isTab)!!
            val maximize = scene.boundsOf(::isMaximize)!!
            assertTrue(
                abs(maximize.center.y - tab.center.y) <= 1f,
                "maximize center.y (${maximize.center.y}) should match tab center.y (${tab.center.y})",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun theMaximizeIconIsGreyAtRestAndBlackOnHoverAndWhileAnimating() {
        actions.clear()
        val maximizeLabel = runBlocking { getString(Res.string.a11y_icon_maximize_minimize) }
        val scene = scene(ThemeMode.Light)
        try {
            fun isMaximize(node: SemanticsNode) =
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(maximizeLabel) == true

            waitFor("the maximize icon is there") {
                scene.renderFrame()
                scene.boundsOf(::isMaximize)?.isEmpty == false
            }
            val bounds = scene.boundsOf(::isMaximize)!!

            fun darkestLuminance(): Float {
                var minLum = 1f
                for (y in bounds.top.toInt()..bounds.bottom.toInt()) {
                    for (x in bounds.left.toInt()..bounds.right.toInt()) {
                        val c = scene.colorAt(x, y)
                        val lum = (c.red + c.green + c.blue) / 3f
                        if (lum < minLum) minLum = lum
                    }
                }
                return minLum
            }

            fun isDrawnInGrey() = darkestLuminance() in 0.35f..0.75f
            fun isDrawnInBlack() = darkestLuminance() < 0.2f

            // Wait for the Lottie composition to load and draw the icon at rest (in grey: textMuted ~ 0.49)
            waitFor("the maximize icon is drawn in grey at rest") {
                scene.renderFrame()
                isDrawnInGrey()
            }

            // Hovering over the icon turns it black (EternalDark ~ 0.055)
            scene.hoverAt(bounds.center.x, bounds.center.y)
            waitFor("the maximize icon turns black on hover") {
                scene.renderFrame()
                isDrawnInBlack()
            }

            // Leaving without clicking returns it to grey
            scene.hoverAt(10f, bounds.center.y)
            waitFor("the maximize icon returns to grey when unhovered") {
                scene.renderFrame()
                isDrawnInGrey()
            }

            // Clicking the icon (even after moving the pointer away) turns it black while it animates
            scene.clickOn(::isMaximize)
            scene.hoverAt(10f, bounds.center.y)
            scene.clockMillis += 10
            scene.renderFrame()
            assertTrue(isDrawnInBlack(), "while animating the maximize icon should be black, darkest luminance was ${darkestLuminance()}")

            // Once the animation finishes and the pointer is away, it returns to grey
            waitFor("the maximize icon returns to grey after finishing its animation") {
                scene.clockMillis += 100
                scene.renderFrame()
                isDrawnInGrey()
            }

            // Clicking again (reverse animation) also turns it black while animating and returns to grey at rest
            scene.clickOn(::isMaximize)
            scene.hoverAt(10f, bounds.center.y)
            scene.clockMillis += 10
            scene.renderFrame()
            assertTrue(isDrawnInBlack(), "while reverse-animating the maximize icon should be black, darkest luminance was ${darkestLuminance()}")

            waitFor("the maximize icon returns to grey after finishing its reverse animation") {
                scene.clockMillis += 100
                scene.renderFrame()
                isDrawnInGrey()
            }
            assertEquals(
                listOf<AdditionalTabAction>(
                    AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked,
                    AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked,
                ),
                actions,
            )
        } finally {
            scene.close()
        }
    }
}
