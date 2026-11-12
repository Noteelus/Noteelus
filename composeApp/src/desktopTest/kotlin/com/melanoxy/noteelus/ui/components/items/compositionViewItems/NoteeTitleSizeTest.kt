package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The six levels of # are six different sizes, each smaller than the one before
class NoteeTitleSizeTest {

    @Test
    fun theSixLevelsGoDown() {
        val sizes = NoteeTitleSize.entries.map { it.textSizeInSp.value }
        assertEquals(6, sizes.size)
        assertTrue(sizes.zipWithNext().all { (bigger, smaller) -> bigger > smaller }, "$sizes")
    }

    // A narrow pane shrinks a long title, and never grows a small one past the level above it
    @Test
    fun aLongSmallTitleInANarrowPaneStaysBelowTheLevelAbove() {
        val long = "Un titre de niveau six assez long pour passer sur bien plus de deux lignes dans un panneau étroit"
        TestScene(width = 240, height = 600) {
            NoteeTheme {
                Column(Modifier.width(240.dp)) {
                    NoteeTitle(uiState = NoteeTitleUiState(AnnotatedString("$long."), NoteeTitleSize.SMALL_TITLE))
                    NoteeTitle(uiState = NoteeTitleUiState(AnnotatedString("$long!"), NoteeTitleSize.TINY_TITLE))
                }
            }
        }.use { scene ->
            scene.renderFrame()
            val level5 = scene.texts.first { it.first == "$long." }.second
            val level6 = scene.texts.first { it.first == "$long!" }.second
            assertTrue(level6.height < level5.height, "level 6 is ${level6.height} high, level 5 ${level5.height}")
        }
    }
}
