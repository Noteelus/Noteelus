package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_move_item
import noteelus.composeapp.generated.resources.composition_move_line
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.Test

// The pictures of the line and item handles, in both themes, for the owner to choose from
// (docs/design/handles/). Written to build/handles-pictures
class PaneHandlesPicturesTest {

    private val out = File(System.getProperty("handles.pictures") ?: "build/handles-pictures").apply { mkdirs() }

    private val note = listOf(
        "# Courses",
        "",
        "Passer à la boulangerie avant midi",
        "puis chez le primeur pour les fruits",
        "et rentrer par le marché couvert",
        "",
        "- [ ] Pommes",
        "  - [ ] Golden",
        "  - [ ] Reinettes",
        "- [ ] Riz",
        "- [ ] Café",
        "",
        "Fin de la liste.",
        "",
    ).joinToString("\n")

    private val line = runBlocking { getString(Res.string.composition_move_line) }
    private val item = runBlocking { getString(Res.string.composition_move_item) }
    private val block = runBlocking { getString(Res.string.composition_move_block) }

    private fun described(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun shoot(themeMode: ThemeMode, name: String, act: suspend (EditorTestApp, TestScene) -> Unit) = runBlocking {
        val app = EditorTestApp()
        app.userPreferencesRepository.setThemeMode(themeMode)
        app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
        val handler = object : UriHandler { override fun openUri(uri: String) {} }
        val scene = TestScene(width = 800, height = 400) {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
        try {
            val (folder, notes) = app.folder("Folder", "Note" to note)
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(note)
            app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Fin de la liste." } }
            act(app, scene)
            repeat(6) { scene.clockMillis += 100; scene.renderFrame() }
            val suffix = if (themeMode == ThemeMode.Dark) "dark" else "light"
            File(out, "$name-$suffix.png").writeBytes(scene.png())
        } finally {
            scene.close()
            app.close()
        }
    }

    private fun bounds(scene: TestScene, text: String) = scene.texts.first { it.first.contains(text) }.second

    private suspend fun hover(app: EditorTestApp, scene: TestScene, x: Float, y: Float, until: () -> Boolean) {
        scene.hoverAt(x, y)
        app.waitUntil("the handles show") {
            scene.clockMillis += 100
            scene.renderFrame()
            until()
        }
    }

    @Test
    fun theHandlesOfAParagraphAndOfAList() {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            shoot(mode, "paragraph") { app, scene ->
                val text = bounds(scene, "puis chez")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(line)).size == 3 }
            }
            shoot(mode, "list") { app, scene ->
                val text = bounds(scene, "Golden")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(item)).size == 5 }
            }
            shoot(mode, "line-hovered") { app, scene ->
                val text = bounds(scene, "puis chez")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(line)).size == 3 }
                val handle = scene.allBoundsOf(described(line)).sortedBy { it.top }[1]
                scene.hoverAt(handle.center.x, handle.center.y)
            }
            shoot(mode, "grip-hovered") { app, scene ->
                val text = bounds(scene, "puis chez")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(line)).size == 3 }
                val grip = scene.allBoundsOf(described(block)).single()
                scene.hoverAt(grip.center.x, grip.center.y)
            }
            shoot(mode, "line-dragged") { app, scene ->
                val text = bounds(scene, "puis chez")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(line)).size == 3 }
                val handle = scene.allBoundsOf(described(line)).sortedBy { it.top }[0]
                val paragraph = bounds(scene, "et rentrer")
                scene.press(handle.center)
                scene.moveHeld(handle.center, Offset(handle.center.x + 30f, paragraph.bottom - 4f), steps = 12)
            }
            shoot(mode, "item-dragged") { app, scene ->
                val text = bounds(scene, "Riz")
                hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(item)).size == 5 }
                val handle = scene.allBoundsOf(described(item)).sortedBy { it.top }[3]
                val target = bounds(scene, "Golden")
                scene.press(handle.center)
                scene.moveHeld(handle.center, Offset(handle.center.x + 22f, target.bottom + 1f), steps = 12)
            }
        }
    }
}
