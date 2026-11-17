package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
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
                            explorerTreeStateFlow = MutableStateFlow(NotesTree()),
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
}
