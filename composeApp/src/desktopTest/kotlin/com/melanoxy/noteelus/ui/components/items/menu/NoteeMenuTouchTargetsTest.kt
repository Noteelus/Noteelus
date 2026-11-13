package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The colour dots of a menu on a phone: each is a target of 44 dp at least both ways, the dots
// wrap rather than shrink, and a choice still reaches its callback
class NoteeMenuTouchTargetsTest {

    private val names = List(8) { "Couleur $it" }

    @Test
    fun eachColourDotIsA44DpTargetOnAPhone() = runBlocking {
        val chosen = mutableListOf<Int>()
        TestScene(width = 400, height = 600) {
            CompositionLocalProvider(LocalNoteeMenuSizes provides TouchMenuSizes) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize()) {
                        NoteeMenu(
                            expanded = true,
                            onDismissRequest = {},
                            entries = listOf(
                                NoteeMenuEntry.Swatches(
                                    swatches = names.map { Color.Red to it },
                                    selectedIndex = 1,
                                    onSelect = { chosen += it },
                                ),
                            ),
                            at = Offset(20f, 40f),
                        )
                    }
                }
            }
        }.use { scene ->
            repeat(10) { scene.clockMillis += 100; scene.renderFrame(); delay(30) }
            val dots = names.map { name ->
                checkNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true }) { "dot $name" }
            }
            dots.forEach { assertTrue(it.width >= 44f && it.height >= 44f, "a dot's target is 44 both ways: $it") }
            for (a in dots.indices) for (b in a + 1 until dots.size) {
                val overlap = dots[a].intersect(dots[b])
                assertTrue(overlap.width <= 0.5f || overlap.height <= 0.5f, "targets $a and $b overlap")
            }
            scene.clickAt(dots[3].center.x, dots[3].center.y)
            delay(300)
            assertEquals(listOf(3), chosen)
        }
    }
}
