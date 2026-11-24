package com.melanoxy.noteelus.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// What a phone shows under its navigation bar, and the style of the system's icons drawn for it
class NavigationBarBackdropTest {

    private val density = Density(1f)
    private val dark = Color(0xFF313131)
    private val light = Color(0xFFF1F2F6)

    private fun backdrop(bottom: Int = 24) = NavigationBarBackdrop(WindowInsets(bottom = bottom.dp))

    @Test
    fun theIconsFollowTheStripUnderTheBarNotTheTheme() {
        val backdrop = backdrop()
        var shown by mutableStateOf(true)
        var color by mutableStateOf(dark)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                if (shown) BehindTheNavigationBar(color)
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = false), "a dark bar in the light theme needs light icons")
            color = light
            scene.renderFrame()
            assertFalse(backdrop.isDark(density, themeIsDark = true), "the drawer's light strip needs dark icons in the dark theme")
            shown = false
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = true), "nothing claims the strip: it is the app's background, as the theme is")
            assertFalse(backdrop.isDark(density, themeIsDark = false))
        }
    }

    @Test
    fun whatIsLaidOverTheScreensTakesTheStripAndGivesItBack() {
        val backdrop = backdrop()
        var over by mutableStateOf(true)
        var barShown by mutableStateOf(true)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                if (over) BehindTheNavigationBar(light, layer = 1)
                // Composed after, and again after Réglages: it must not take the strip back
                if (barShown) BehindTheNavigationBar(dark)
            }
        }.use { scene ->
            scene.renderFrame()
            assertFalse(backdrop.isDark(density, themeIsDark = true), "Réglages, over the bar")
            barShown = false
            scene.renderFrame()
            barShown = true
            scene.renderFrame()
            assertFalse(backdrop.isDark(density, themeIsDark = true), "the bar composed again under Réglages")
            over = false
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = false), "Réglages closed: the bar's colour is back")
        }
    }

    // The drawer reaches down over the strip: the strip stays the bar's colour under its scrim, and
    // the system's icons follow the panel they are over
    @Test
    fun theIconsFollowThePanelOverTheStripWhileTheStripStaysTheBars() {
        val backdrop = backdrop()
        var panelIsOver by mutableStateOf(false)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                BehindTheNavigationBar(dark, iconsOver = if (panelIsOver) light else dark)
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = false), "the bar's strip: light icons")
            panelIsOver = true
            scene.renderFrame()
            assertFalse(backdrop.isDark(density, themeIsDark = false), "over a light panel: dark icons")
            panelIsOver = false
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = false))
        }
    }

    // The bottom bar slides down into the strip: not while a screen laid over it holds the strip
    @Test
    fun theBackdropSaysWhenAScreenOverTheBarHoldsTheStrip() {
        val backdrop = backdrop()
        var over by mutableStateOf(false)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                BehindTheNavigationBar(dark)
                if (over) BehindTheNavigationBar(light, layer = 1)
            }
        }.use { scene ->
            scene.renderFrame()
            assertFalse(backdrop.isCovered, "the bar's own claim does not cover it")
            over = true
            scene.renderFrame()
            assertTrue(backdrop.isCovered, "Réglages over the bar")
            over = false
            scene.renderFrame()
            assertFalse(backdrop.isCovered)
        }
    }

    @Test
    fun withTheNavigationBarOnTheSideTheStripIsTheAppsBackground() {
        val backdrop = backdrop(bottom = 0)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) { BehindTheNavigationBar(dark) }
        }.use { scene ->
            scene.renderFrame()
            assertEquals(false, backdrop.isDark(density, themeIsDark = false))
        }
    }

    @Test
    fun withoutAnActivityToProvideItAClaimDoesNothing() {
        TestScene { BehindTheNavigationBar(dark) }.use { it.renderFrame() }
    }

    @Test
    fun statusBarClaimsStayIndependentOfNavigationBarClaims() {
        val backdrop = NavigationBarBackdrop(
            insets = WindowInsets(bottom = 24.dp),
            statusBars = WindowInsets(top = 24.dp),
        )
        var settingsOpen by mutableStateOf(false)
        TestScene {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                BehindTheNavigationBar(dark)
                BehindTheStatusBar(light)
                if (settingsOpen) {
                    BehindTheNavigationBar(light, layer = 1)
                    BehindTheStatusBar(dark, layer = 1)
                }
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(backdrop.isDark(density, themeIsDark = false), "bottom bar stays dark")
            assertFalse(backdrop.isCovered)
            settingsOpen = true
            scene.renderFrame()
            assertTrue(backdrop.isCovered)
            assertFalse(backdrop.isDark(density, themeIsDark = false))
            settingsOpen = false
            scene.renderFrame()
            assertFalse(backdrop.isCovered)
            assertTrue(backdrop.isDark(density, themeIsDark = false))
        }
    }
}
