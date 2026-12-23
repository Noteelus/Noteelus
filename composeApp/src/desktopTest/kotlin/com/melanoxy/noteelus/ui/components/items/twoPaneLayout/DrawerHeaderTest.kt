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
import noteelus.composeapp.generated.resources.action_item_bookmark_note
import noteelus.composeapp.generated.resources.action_item_files
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
import noteelus.composeapp.generated.resources.explorer_favourites_only
import noteelus.composeapp.generated.resources.explorer_menu_create
import noteelus.composeapp.generated.resources.explorer_menu_tree_view
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import noteelus.composeapp.generated.resources.explorer_tool_collapse_all
import noteelus.composeapp.generated.resources.explorer_tool_expand_all
import noteelus.composeapp.generated.resources.explorer_tool_new_container
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_show_open_note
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

    @Test
    fun mobileDrawerRailDemarcationCreateBookmarkPlusTreeMenuAndSortPill(): Unit = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        val app = EditorTestApp()
        val createLabel = getString(Res.string.explorer_menu_create)
        val newNoteLabel = getString(Res.string.action_item_new_note)
        val newFolderLabel = getString(Res.string.explorer_tool_new_folder)
        val newContainerLabel = getString(Res.string.explorer_tool_new_container)
        val bookmarkLabel = getString(Res.string.action_item_bookmark_note)
        val favFilterLabel = getString(Res.string.explorer_favourites_only)
        val treeViewLabel = getString(Res.string.explorer_menu_tree_view)
        val showOpenLabel = getString(Res.string.explorer_tool_show_open_note)
        val expandAllLabel = getString(Res.string.explorer_tool_expand_all)
        val collapseAllLabel = getString(Res.string.explorer_tool_collapse_all)
        val sortNameLabel = getString(Res.string.explorer_sort_by_name)
        val sortDateLabel = getString(Res.string.explorer_sort_by_date)

        var expectedWindowBg = Color.Unspecified
        var expectedDrawerBg = Color.Unspecified

        val scene = TestScene(width = 340, height = 720, density = 1f) {
            CompositionLocalProvider(LocalPaneIsTouch provides true) {
                NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Ink) {
                    expectedWindowBg = Notee.colors.windowBg
                    expectedDrawerBg = Notee.colors.drawerBg
                    val drawerState = rememberDrawerState(DrawerValue.Open)
                    val scope = rememberCoroutineScope()
                    Box(Modifier.width(340.dp).background(Notee.colors.drawerBg)) {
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

            // 1. Two-tone rail demarcation: windowBg left of 56.dp, drawerBg right of 57.dp
            val railColor = scene.colorAt(10, 620)
            val paneColor = scene.colorAt(120, 620)
            assertTrue(
                abs(railColor.red - expectedWindowBg.red) < 0.02f &&
                    abs(railColor.green - expectedWindowBg.green) < 0.02f &&
                    abs(railColor.blue - expectedWindowBg.blue) < 0.02f,
                "Expected rail windowBg ($expectedWindowBg), got $railColor",
            )
            assertTrue(
                abs(paneColor.red - expectedDrawerBg.red) < 0.02f &&
                    abs(paneColor.green - expectedDrawerBg.green) < 0.02f &&
                    abs(paneColor.blue - expectedDrawerBg.blue) < 0.02f,
                "Expected pane drawerBg ($expectedDrawerBg), got $paneColor",
            )

            // 2. Both rail Bookmark action and top-right Favorites filter exist and are distinct
            val railBookmarkBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(bookmarkLabel) == true },
                "Rail bookmark button should exist",
            )
            val filterFavBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(favFilterLabel) == true },
                "Top-right favorites filter button should exist",
            )
            assertTrue(railBookmarkBounds.right < 56f, "Bookmark button should sit on the left rail: $railBookmarkBounds")
            assertTrue(filterFavBounds.left > 200f, "Favorites filter should sit at top-right: $filterFavBounds")

            // 3. '+' create button opens create menu with Note, Folder, Container
            val createBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(createLabel) == true },
                "Create '+' button should exist",
            )
            scene.clickAt(createBounds.center.x, createBounds.center.y)
            scene.renderFrame()
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == newNoteLabel } == true })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == newFolderLabel } == true })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == newContainerLabel } == true })
            // Dismiss create menu by clicking outside
            scene.clickAt(260f, 500f)
            scene.renderFrame()

            // 4. Tree view button opens Focus / Expand all / Collapse all
            val treeViewBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(treeViewLabel) == true },
                "Tree view button should exist",
            )
            scene.clickAt(treeViewBounds.center.x, treeViewBounds.center.y)
            scene.renderFrame()
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == showOpenLabel } == true })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == expandAllLabel } == true })
            assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == collapseAllLabel } == true })
            scene.clickAt(260f, 500f)
            scene.renderFrame()

            // 5. Sort pill toggles between Nom and Date
            val sortBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == sortNameLabel } == true },
                "Sort pill should start at '$sortNameLabel'",
            )
            scene.clickAt(sortBounds.center.x, sortBounds.center.y)
            app.settle()
            scene.renderFrame()
            assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == sortDateLabel } == true },
                "Sort pill should toggle to '$sortDateLabel'",
            )
        } finally {
            scene.close()
            app.close()
        }
    }
}
