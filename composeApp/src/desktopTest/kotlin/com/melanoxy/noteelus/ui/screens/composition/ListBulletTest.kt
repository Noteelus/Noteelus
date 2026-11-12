package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// A list's bullet or number sits on the first line of an item that wraps, not at its middle
class ListBulletTest {

    private val app = EditorTestApp()
    private val scene = TestScene(width = 260) {
        NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    @Test
    fun theBulletSitsOnTheFirstLineOfAWrappedItem() = runBlocking {
        val long = "un élément assez long pour passer sur plusieurs lignes dans un panneau étroit comme celui d'un téléphone"
        val text = "- $long\n1. $long"
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.settle()
        scene.renderFrame()
        val texts = scene.texts
        val items = texts.filter { it.first.startsWith("un élément") }
        listOf("•", "1.").forEachIndexed { index, mark ->
            val bullet = texts.first { it.first == mark }.second
            val item = items[index].second
            assertTrue(item.height > bullet.height * 2, "the item does not wrap: ${item.height} against ${bullet.height}")
            assertTrue(bullet.top - item.top < 2f, "the $mark is at ${bullet.top} while the item starts at ${item.top}")
            assertTrue(bullet.bottom < item.top + item.height / 2, "the $mark is not on the first line")
        }
    }
}
