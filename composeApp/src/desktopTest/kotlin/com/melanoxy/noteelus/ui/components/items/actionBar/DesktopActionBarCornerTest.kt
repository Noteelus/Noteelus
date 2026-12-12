package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_icon_menu
import noteelus.composeapp.generated.resources.a11y_icon_settings
import noteelus.composeapp.generated.resources.action_item_agenda
import noteelus.composeapp.generated.resources.action_item_files
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopActionBarCornerTest {

    @Test
    fun bottomStartCornerIsRoundedAndClearsTheCornerTip() {
        val scene = TestScene(width = 240, height = 400, density = 2f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(Color(0xFF00FF00))) {
                    DesktopActionBar(
                        modifier = Modifier.fillMaxHeight(),
                        actionBarUiState = ActionBarUiState(
                            actionStateItems = listOf(
                                ActionStateItem(ActionbarIconPack.Plus, null),
                                ActionStateItem(FilesEntrySign, null, isAPlace = true),
                            ),
                            explorerToolItem = emptyList(),
                            onActionClick = {},
                            explorerEventSharedFlow = MutableSharedFlow(),
                        ),
                    )
                }
            }
        }
        try {
            scene.renderFrame()
            val image = ImageIO.read(ByteArrayInputStream(scene.png()))
            // 1.dp inward from (0, bottom): strictly outside both 4.dp (1.17.dp) and 12.dp (3.51.dp) corner arcs
            val tipRgb = image.getRGB(2, image.height - 3)
            val tipR = (tipRgb shr 16) and 0xFF
            val tipG = (tipRgb shr 8) and 0xFF
            val tipB = tipRgb and 0xFF
            assertTrue(
                tipG > tipR + 40 && tipG > tipB + 40,
                "Expected rounded bottomStart showing green backdrop near bottom-left tip, got rgb($tipR,$tipG,$tipB)"
            )
            // On macOS, the concentric 12.dp corner clears 2.5.dp inward from the corner (concentric with 16.dp window at 4.dp inset)
            if (getPlatform().platformOs == PlatformOs.MAC) {
                val macRgb = image.getRGB(5, image.height - 6)
                val macR = (macRgb shr 16) and 0xFF
                val macG = (macRgb shr 8) and 0xFF
                val macB = macRgb and 0xFF
                assertTrue(
                    macG > macR + 40 && macG > macB + 40,
                    "Expected concentric 12.dp bottomStart corner on Mac at 2.5.dp inset, got rgb($macR,$macG,$macB)"
                )
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun openHeaderMatchesMenuAndSettingsIconSizesWithAccentUnderline(): Unit = runBlocking {
        val app = EditorTestApp()
        val menuLabel = getString(Res.string.a11y_icon_menu)
        val settingsLabel = getString(Res.string.a11y_icon_settings)
        val scene = TestScene(width = 420, height = 500, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize()) {
                    DesktopActionBar(
                        modifier = Modifier.fillMaxHeight(),
                        isMac = true,
                        actionBarUiState = ActionBarUiState(
                            actionStateItems = listOf(
                                ActionStateItem(ActionbarIconPack.Plus, null),
                                ActionStateItem(FilesEntrySign, null, isAPlace = true),
                            ),
                            explorerToolItem = emptyList(),
                            onActionClick = {},
                            explorerEventSharedFlow = MutableSharedFlow(),
                            isExplorerOpenStateFlow = MutableStateFlow(true),
                        ),
                    )
                }
            }
        }
        try {
            repeat(35) {
                scene.clockMillis += 20
                scene.renderFrame()
            }

            val menuBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true },
                "Menu toggle icon should be present in open header",
            )
            val settingsBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(settingsLabel) == true },
                "Settings gear icon should be present in open header",
            )
            assertTrue(
                abs(menuBounds.center.y - settingsBounds.center.y) <= 4f,
                "Expected settings icon ($settingsBounds) in open header aligned with menu icon ($menuBounds)",
            )
            assertTrue(
                abs(menuBounds.width - settingsBounds.width) <= 1.5f &&
                    abs(menuBounds.height - settingsBounds.height) <= 1.5f,
                "Expected menu ($menuBounds) and settings ($settingsBounds) icons to share a similar size",
            )

            val titleBounds = scene.texts.first { it.first == "Noteelus" }.second
            val headerCenterX = (menuBounds.left + settingsBounds.right) / 2f
            assertTrue(
                abs(titleBounds.center.x - headerCenterX) < 20f,
                "Expected Noteelus title ($titleBounds) centered near $headerCenterX",
            )

            val sampleX = menuBounds.center.x.toInt()
            val hasAccentUnderline = ((menuBounds.bottom.toInt() - 1)..(menuBounds.bottom.toInt() + 4)).any { y ->
                val c = scene.colorAt(sampleX, y)
                c.red - c.blue > 0.25f
            }
            assertTrue(hasAccentUnderline, "Expected accent underline directly below the menu close icon ($menuBounds)")
        } finally {
            scene.close()
            app.close()
        }
    }

    @Test
    fun settingsIconIsNeutralAtRestAndAccentedWhenOpen(): Unit = runBlocking {
        val app = EditorTestApp()
        val settingsLabel = getString(Res.string.a11y_icon_settings)
        try {
            for ((theme, darkBg) in listOf(ThemeMode.Dark to DarkBackground.Graphite, ThemeMode.Light to DarkBackground.Graphite)) {
                for (isSettingsOpen in listOf(false, true)) {
                    val scene = TestScene(width = 420, height = 500, density = 1f) {
                        NoteeTheme(themeMode = theme, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize()) {
                                DesktopActionBar(
                                    modifier = Modifier.fillMaxHeight(),
                                    isMac = true,
                                    actionBarUiState = ActionBarUiState(
                                        actionStateItems = listOf(
                                            ActionStateItem(ActionbarIconPack.Plus, null),
                                            ActionStateItem(FilesEntrySign, null, isAPlace = true),
                                        ),
                                        explorerToolItem = emptyList(),
                                        onActionClick = {},
                                        explorerEventSharedFlow = MutableSharedFlow(),
                                        isExplorerOpenStateFlow = MutableStateFlow(true),
                                        isSettingsOpenStateFlow = MutableStateFlow(isSettingsOpen),
                                    ),
                                )
                            }
                        }
                    }
                    try {
                        repeat(35) {
                            scene.clockMillis += 20
                            scene.renderFrame()
                        }
                        val settingsBounds = assertNotNull(
                            scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(settingsLabel) == true },
                            "Settings icon should be present in open header",
                        )
                        val hasOrangeAccent = (settingsBounds.left.toInt() until settingsBounds.right.toInt()).any { x ->
                            (settingsBounds.top.toInt() until settingsBounds.bottom.toInt()).any { y ->
                                val c = scene.colorAt(x, y)
                                c.red - c.blue > 0.15f
                            }
                        }
                        if (isSettingsOpen) {
                            assertTrue(hasOrangeAccent, "Expected accent tint on settings icon when open ($theme)")
                        } else {
                            assertFalse(hasOrangeAccent, "Expected neutral monochrome tint on settings icon at rest ($theme)")
                        }
                    } finally {
                        scene.close()
                    }
                }
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun placesCapsuleIsAnchoredAtBottomOfRail(): Unit = runBlocking {
        val agendaLabel = getString(Res.string.action_item_agenda)
        val filesLabel = getString(Res.string.action_item_files)
        val scene = TestScene(width = 240, height = 600, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize()) {
                    DesktopActionBar(
                        modifier = Modifier.fillMaxHeight(),
                        actionBarUiState = ActionBarUiState(
                            actionStateItems = listOf(
                                ActionStateItem(ActionbarIconPack.Plus, null),
                                ActionStateItem(ActionbarIconPack.Dots, null),
                                ActionStateItem(FilesEntrySign, Res.string.action_item_agenda, isAPlace = true),
                                ActionStateItem(FilesEntrySign, Res.string.action_item_files, isAPlace = true),
                            ),
                            explorerToolItem = emptyList(),
                            onActionClick = {},
                            explorerEventSharedFlow = MutableSharedFlow(),
                        ),
                    )
                }
            }
        }
        try {
            scene.renderFrame()
            val agendaBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(agendaLabel) == true },
                "Agenda place button should be present in rail",
            )
            val filesBounds = assertNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(filesLabel) == true },
                "Files place button should be present in rail",
            )
            assertTrue(
                agendaBounds.top > 300f,
                "Expected Agenda place button anchored in lower half of rail, got $agendaBounds",
            )
            assertTrue(
                filesBounds.top > 300f,
                "Expected Files place button anchored in lower half of rail, got $filesBounds",
            )
        } finally {
            scene.close()
        }
    }
}
