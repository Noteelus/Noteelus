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

// The pictures of the animations the speed work of the real window touched, frame after frame on
// the test's own clock, so that two runs draw the same frames: the explorer's panel opening and
// closing by the three lines of the left bar, and the split going from the compact layout to both
// panes. Written to build/panel-look in both themes: a change that must not alter the look leaves
// every picture the same (cmp) before and after it. It asserts nothing
class PanelLookTest {

    private val folder = File("build/panel-look").apply { mkdirs() }
    private val app = EditorTestApp()

    @AfterTest
    fun close() = app.close()

    private fun startsWith(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(label) } == true ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith(label) == true
    }

    private fun TestScene.save(name: String) = File(folder, "$name.png").writeBytes(pngAtTheClock())

    // The frames of an animation, 16 ms apart, a picture at each time asked
    private fun TestScene.play(prefix: String, untilMillis: Long, at: Set<Long>) {
        var time = 0L
        while (time <= untilMillis) {
            renderFrame()
            if (time in at) save("$prefix-${time}ms")
            clockMillis += 16
            time += 16
        }
    }

    private suspend fun shoot(prefix: String) {
        val note = AppWorkMeasureTest.richNote()
        val (projects, notes) = app.folder("Projets", "Semaine" to note)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.ui { app.clickNote(projects, notes.single()) }
            app.waitForEditorText(note)
            app.waitUntil("the pane shows the note", WAIT) { screen.boundsOf(startsWith("Semaine chargée")) != null }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            screen.isDrawnByTheTestOnly = true
            screen.renderFrame()
            screen.save("$prefix-rest")

            val times = setOf(0L, 48L, 96L, 160L, 240L, 320L, 400L, 496L, 800L, 1504L)
            // The three lines at the top of the left bar
            screen.clickAt(21f, 24f)
            screen.play("$prefix-explorer-opening", 1_504, times)
            screen.clickAt(21f, 24f)
            screen.play("$prefix-explorer-closing", 1_504, times)

            // The compact layout, then both panes again: the split slides back
            app.ui { app.noteeManager.setIsOnMinimalistVersion(true) }
            screen.play("$prefix-to-compact", 800, setOf(800L))
            app.ui { app.noteeManager.setIsOnMinimalistVersion(false) }
            screen.play("$prefix-compact-to-both", 800, setOf(0L, 48L, 96L, 160L, 240L, 320L, 400L, 800L))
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
