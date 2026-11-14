package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// Enter in the call-out that ends « La valise », in the owner's window, the editor at the left and
// the pane at the right, in both themes: written to docs/design/pane-enter, to look at before
// merging (docs/design/pane-enter.md). Asserts nothing
class PaneEnterPicturesTest {

    private val folder = File("../docs/design/pane-enter").apply { mkdirs() }
    private val deviceLocale = Locale.getDefault()
    private val width = 1200
    private val height = 1000

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(deviceLocale)

    private val valise = File("src/commonMain/composeResources/files/demo/lisbonne-valise.md").readText().let { demo ->
        demo.substring(0, demo.indexOf("\n\n---") + 1)
    }
    private val billet = "Un billet de 24 heures, environ 7 €, couvre le métro, les trams et les bus ; un trajet seul dans le tram 28 coûte 3,10 €."
    private val livre = "Un livre pour l'avion"

    private fun until(scene: TestScene, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("Timed out")
            scene.renderFrame()
            Thread.sleep(2)
        }
    }

    // A few frames, the clock at a time the caret shows, or is hidden in its blink
    private fun write(scene: TestScene, name: String, caretShown: Boolean = true) {
        repeat(6) { scene.renderFrame(); Thread.sleep(30) }
        scene.clockMillis += if (caretShown) 1_000 else 1_500
        repeat(2) { scene.renderFrame() }
        File(folder, "$name.png").writeBytes(scene.png())
    }

    @Test
    fun enterAtTheEndOfTheCallout() = runBlocking<Unit> {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp()
            try {
                app.userPreferencesRepository.setThemeMode(mode)
                app.userPreferencesRepository.setLayout(LayoutMode.Advanced, DesktopLayout())
                val (notes, entities) = app.folder("Lisbonne", "La valise" to valise)
                TestScene(width, height) { App(AppConfiguration(width.dp, height.dp)) }.use { scene ->
                    app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
                    app.ui { app.clickNote(notes, entities[0]) }
                    app.waitForEditorText(valise)
                    // The pane, at the right, scrolled down to the call-out
                    until(scene) { scene.texts.any { it.first == livre } || scene.texts.any { it.first == "La valise" } }
                    var turns = 0
                    while (scene.texts.firstOrNull { it.first == billet }?.second?.let { it.bottom < height - 160 } != true && turns++ < 60) {
                        scene.wheelAt(width * 0.75f, height / 2f, deltaY = 1f)
                        repeat(2) { scene.renderFrame() }
                    }
                    val box = scene.texts.first { it.first == billet }.second
                    scene.clickAt(box.left + 2, box.top + 6)
                    until(scene) { scene.focusedFieldText == billet }
                    scene.selectInFocusedField(billet.length, billet.length)
                    until(scene) { scene.focusedFieldSelection == TextRange(billet.length) }

                    scene.pressKey(Key.Enter)
                    app.waitForEditorText("$valise> \n")
                    until(scene) { scene.focusedFieldText == "$billet\n" }
                    write(scene, "$theme-1-box-new-line")

                    scene.pressKey(Key.Enter)
                    app.waitForEditorText("$valise\n\n")
                    until(scene) { scene.focusedFieldText == "" }
                    write(scene, "$theme-2-paragraph-under")

                    repeat(3) { scene.pressKey(Key.Enter); app.waitForEditorText(valise + "\n".repeat(it + 3)) }
                    repeat(10) { scene.renderFrame(); Thread.sleep(20) }
                    write(scene, "$theme-3-three-lines-down")
                    // B: the lines kept and shown, which is what this frame shows once the caret is hidden
                    write(scene, "$theme-4b-left-kept", caretShown = false)

                    // A: the caret leaves them for the item above the box, and they go
                    val item = scene.texts.first { it.first == livre }.second
                    scene.clickAt(item.right - 2, item.center.y)
                    app.waitForEditorText(valise)
                    until(scene) { scene.focusedFieldText == livre }
                    write(scene, "$theme-4a-left-built")
                }
            } finally {
                app.close()
            }
        }
    }
}
