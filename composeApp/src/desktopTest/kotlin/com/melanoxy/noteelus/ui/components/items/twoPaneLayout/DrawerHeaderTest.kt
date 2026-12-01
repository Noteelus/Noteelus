package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.DrawerValue
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionStateItem
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntrySign
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_files
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
import noteelus.composeapp.generated.resources.searchbar_search_hint
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// What TalkBack and VoiceOver say of the two buttons of the phone drawer's header, and the
// header's layout and neutral monochrome utility icons at rest.
class DrawerHeaderTest {

    private val realLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(realLocale)

    @Test
    fun theCloseAndSettingsButtonsAreNamedInFrenchAndEnglish() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        assertEquals("Fermer", getString(Res.string.drawer_button_close))
        assertEquals("Réglages", getString(Res.string.drawer_button_settings))

        Locale.setDefault(Locale.US)
        assertEquals("Close", getString(Res.string.drawer_button_close))
        assertEquals("Settings", getString(Res.string.drawer_button_settings))
    }

    @Test
    fun drawerHeaderButtonsAreRestrainedNeutralAndTriggerSettings(): Unit = runBlocking {
        val app = EditorTestApp()
        val closeLabel = getString(Res.string.drawer_button_close)
        val settingsLabel = getString(Res.string.drawer_button_settings)
        val filesLabel = getString(Res.string.action_item_files)
        val actions = mutableListOf<ActionBarAction>()
        val expectedButtonPx = MobileDrawerHeaderButtonSize.value

        val scene = TestScene(width = 320, height = 500, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                val drawerState = rememberDrawerState(DrawerValue.Open)
                val scope = rememberCoroutineScope()
                Box(Modifier.width(320.dp)) {
                    ActionBarDrawerContent(
                        actionBarUiState = ActionBarUiState(
                            actionStateItems = listOf(
                                ActionStateItem(ActionbarIconPack.Plus, null),
                                ActionStateItem(FilesEntrySign, Res.string.action_item_files, isAPlace = true),
                            ),
                            explorerToolItem = emptyList(),
                            onActionClick = { actions += it },
                            explorerEventSharedFlow = MutableSharedFlow(),
                            explorerTreeStateFlow = MutableStateFlow(NotesTree()),
                        ),
                        drawerState = drawerState,
                        scope = scope,
                        adaptToSoftKeyboard = false,
                    )
                }
            }
        }
        try {
            scene.renderFrame()
            val closeBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(closeLabel) == true },
                "Close button should be present in drawer header",
            )
            val filesBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(filesLabel) == true },
                "Files button should be present in drawer header",
            )
            val settingsBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(settingsLabel) == true },
                "Settings button should be present in drawer header",
            )

            for ((name, bounds) in listOf("close" to closeBounds, "files" to filesBounds, "settings" to settingsBounds)) {
                assertTrue(
                    abs(bounds.width - expectedButtonPx) <= 1f && abs(bounds.height - expectedButtonPx) <= 1f,
                    "Expected $name button size ~$expectedButtonPx, got $bounds",
                )
            }

            val hasOrangeAccent = (settingsBounds.left.toInt() until settingsBounds.right.toInt()).any { x ->
                (settingsBounds.top.toInt() until settingsBounds.bottom.toInt()).any { y ->
                    val c = scene.colorAt(x, y)
                    c.red - c.blue > 0.15f
                }
            }
            assertFalse(hasOrangeAccent, "Expected neutral monochrome tint on mobile drawer settings icon at rest")

            scene.clickAt(settingsBounds.center.x, settingsBounds.center.y)
            scene.renderFrame()
            assertEquals(listOf<ActionBarAction>(ActionBarAction.OpenNoteeSettings), actions)
        } finally {
            scene.close()
            app.close()
        }
    }

    @Test
    fun mobileDrawerSearchBarSitsDirectlyOnDrawerBackgroundWithoutOuterFrame(): Unit = runBlocking {
        for (themeMode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val app = EditorTestApp()
            val searchHint = getString(Res.string.searchbar_search_hint)
            var expectedDrawerBg = Color.Unspecified
            val scene = TestScene(width = 320, height = 560, density = 1f) {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                        expectedDrawerBg = Notee.colors.drawerBg
                        val drawerState = rememberDrawerState(DrawerValue.Open)
                        val scope = rememberCoroutineScope()
                        Box(Modifier.width(320.dp).background(Notee.colors.drawerBg)) {
                            ActionBarDrawerContent(
                                actionBarUiState = app.sharedComponentViewModel.actionBarUiState.copy(
                                    explorerContent = { state -> ExplorerContent(state) },
                                ),
                                drawerState = drawerState,
                                scope = scope,
                                adaptToSoftKeyboard = false,
                            )
                        }
                    }
                }
            }
            try {
                scene.renderFrame()
                val searchIconBounds = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(searchHint) == true },
                    "Search icon should be present in mobile drawer ($themeMode)",
                )
                // 38.dp search box with centered 16.dp search icon -> top edge is 11.dp above icon top;
                // 14.dp above icon top and 14.dp below icon bottom sit outside the search border on drawerBg.
                val x = searchIconBounds.center.x.toInt()
                val aboveSearch = scene.colorAt(x, searchIconBounds.top.toInt() - 14)
                val belowSearch = scene.colorAt(x, searchIconBounds.bottom.toInt() + 14)

                assertTrue(
                    abs(aboveSearch.red - expectedDrawerBg.red) < 0.02f &&
                        abs(aboveSearch.green - expectedDrawerBg.green) < 0.02f &&
                        abs(aboveSearch.blue - expectedDrawerBg.blue) < 0.02f,
                    "Expected drawerBg ($expectedDrawerBg) above search bar in $themeMode, got $aboveSearch",
                )
                assertTrue(
                    abs(belowSearch.red - expectedDrawerBg.red) < 0.02f &&
                        abs(belowSearch.green - expectedDrawerBg.green) < 0.02f &&
                        abs(belowSearch.blue - expectedDrawerBg.blue) < 0.02f,
                    "Expected drawerBg ($expectedDrawerBg) below search bar in $themeMode, got $belowSearch",
                )
            } finally {
                scene.close()
                app.close()
            }
        }
    }
}
