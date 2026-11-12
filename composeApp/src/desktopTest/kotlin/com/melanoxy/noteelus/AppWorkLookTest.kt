package com.melanoxy.noteelus

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test

private const val WAIT = 15_000L

// The pictures of what AppWorkMeasureTest measures, at rest and in the middle of the animations the
// speed work touched: a block's handle fading in under the pointer, the pane scrolled, a block's
// menu fading in. Written to build/app-work-look, in both themes, for a change that must not alter
// the look: compare the pictures of two runs, one before it and one after (cmp). It asserts nothing
class AppWorkLookTest {

    private val folder = File("build/app-work-look").apply { mkdirs() }
    private val app = EditorTestApp()

    @AfterTest
    fun close() = app.close()

    private fun startsWith(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(label) } == true ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith(label) == true
    }

    private fun TestScene.save(name: String) = File(folder, "$name.png").writeBytes(png())

    // Lets the frames of the scene's thread run: an animation only moves with the clock
    private suspend fun TestScene.after(millis: Long) {
        app.settle()
        clockMillis += millis
        app.settle()
    }

    private suspend fun shoot(prefix: String) {
        val note = AppWorkMeasureTest.richNote()
        val (folder, notes) = app.folder("Projets", "Semaine" to note)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.ui { app.clickNote(folder, notes.single()) }
            app.waitForEditorText(note)
            app.waitUntil("the pane shows the note", WAIT) { screen.boundsOf(startsWith("Semaine chargée")) != null }
            screen.after(5_000)
            screen.after(5_000)
            screen.save("$prefix-rest")

            // The pointer over the paragraph: its handle fades in
            val paragraph = checkNotNull(screen.boundsOf(startsWith("Une semaine dense")))
            screen.hoverAt(paragraph.left + 30, paragraph.top + 8)
            screen.renderFrame()
            screen.clockMillis += 60
            screen.renderFrame()
            screen.save("$prefix-hover-middle")
            screen.after(5_000)
            screen.save("$prefix-hover-end")

            // Then over the next block: the handle goes from one to the other
            val budget = checkNotNull(screen.boundsOf(startsWith("Budget (€)")))
            screen.hoverAt(budget.left + 10, budget.center.y)
            screen.renderFrame()
            screen.clockMillis += 60
            screen.renderFrame()
            screen.save("$prefix-hover-moved-middle")
            screen.after(5_000)

            // Then in the gap under the paragraph: its + fades in where the handle was
            screen.hoverAt(paragraph.left + 30, paragraph.bottom + 4)
            screen.renderFrame()
            screen.clockMillis += 60
            screen.renderFrame()
            screen.save("$prefix-plus-middle")
            screen.after(5_000)
            screen.save("$prefix-plus-end")

            // The menu of the paragraph
            screen.rightClickAt(paragraph.left + 30, paragraph.top + 8)
            app.waitUntil("the menu is open", WAIT) { screen.popupCount == 1 }
            screen.renderFrame()
            screen.renderFrame()
            // It shows at once after about 110 ms of the clock: a picture every 40 ms
            for (step in 1..4) {
                screen.clockMillis += 40
                screen.renderFrame()
                screen.save("$prefix-menu-middle-$step")
            }
            screen.after(5_000)
            screen.save("$prefix-menu-open")
            screen.pressKey(androidx.compose.ui.input.key.Key.Escape)
            screen.after(5_000)

            // The pane scrolled down to its tables, with the wheel
            repeat(12) { screen.wheelAt(650f, 300f, deltaY = 1f) }
            screen.after(5_000)
            screen.after(5_000)
            screen.save("$prefix-scrolled")
        }
    }

    @Test
    fun lightPictures() = runBlocking { shoot("light") }

    @Test
    fun darkPictures() = runBlocking {
        app.userPreferencesRepository.setThemeMode(ThemeMode.Dark)
        shoot("dark")
    }
}
