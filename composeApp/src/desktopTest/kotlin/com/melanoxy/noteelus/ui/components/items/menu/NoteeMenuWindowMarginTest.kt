package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertTrue

// A menu taller than the room it has keeps clear of the top and the bottom of the window, where a
// phone's status bar and navigation bar are, and scrolls instead
class NoteeMenuWindowMarginTest {

    private val entries = List(20) { index -> NoteeMenuEntry.Action("Entrée $index") {} }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    @Test
    fun aTallMenuStaysClearOfTheTopAndTheBottomOfTheWindow() = runBlocking {
        TestScene(width = 400, height = 400) {
            CompositionLocalProvider(LocalNoteeMenuSizes provides TouchMenuSizes) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize()) {
                        NoteeMenu(expanded = true, onDismissRequest = {}, entries = entries, at = Offset(100f, 200f))
                    }
                }
            }
        }.use { scene ->
            repeat(10) { scene.clockMillis += 100; scene.renderFrame(); delay(30) }
            val first = checkNotNull(scene.boundsOf(isText("Entrée 0"))) { "the first entry shows" }
            assertTrue(first.top >= 48f, "the menu starts at least 48 below the window's top: ${first.top}")
            // The menu's card ends under its last visible entry: nothing of it reaches the bottom bar's room
            val visible = scene.allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Entrée") } == true }
            assertTrue(visible.maxOf { it.bottom } <= 400f - 48f, "the entries end at least 48 above the window's bottom: ${visible.maxOf { it.bottom }}")
        }
    }
}
