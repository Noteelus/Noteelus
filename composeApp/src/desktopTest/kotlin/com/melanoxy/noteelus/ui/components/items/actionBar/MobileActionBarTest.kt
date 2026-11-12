package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The phone's bottom bar at 400 dp: the long part opens the drawer, not only the square round the
// menu sign, and the switch button keeps its own target
class MobileActionBarTest {

    private val clicks = CopyOnWriteArrayList<ActionBarAction>()

    private fun bar() = TestScene(400, 50) {
        NoteeTheme {
            MobileActionBar(
                modifier = Modifier.fillMaxSize(),
                actionBarUiState = ActionBarUiState(
                    actionStateItems = emptyList(),
                    explorerToolItem = emptyList(),
                    onActionClick = { clicks += it },
                    explorerEventSharedFlow = MutableSharedFlow(),
                    explorerTreeStateFlow = MutableStateFlow(NotesTree()),
                ),
            )
        }
    }

    @Test
    fun theMiddleOfTheLongPartOpensTheDrawer() {
        bar().use { scene ->
            scene.renderFrame()
            // Far from the menu sign and from the switch button
            scene.clickAt(200f, 25f)
            Thread.sleep(100)
            assertEquals(listOf<ActionBarAction>(ActionBarAction.OnToggleDrawerButtonClicked), clicks.toList())
        }
    }

    @Test
    fun theSwitchButtonKeepsItsOwnTarget() {
        bar().use { scene ->
            scene.renderFrame()
            scene.clickAt(360f, 20f)
            Thread.sleep(100)
            assertEquals(listOf<ActionBarAction>(ActionBarAction.OnToggleSwitchViewButtonClicked), clicks.toList())
        }
    }

    @Test
    fun theIconsHaveRealDescriptions() {
        bar().use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val placeholders = scene.allBoundsOf { node ->
                val d = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                d == "tt" || d == "switchViewIcon"
            }
            assertTrue(placeholders.isEmpty(), "a placeholder description is left")
        }
    }
}
