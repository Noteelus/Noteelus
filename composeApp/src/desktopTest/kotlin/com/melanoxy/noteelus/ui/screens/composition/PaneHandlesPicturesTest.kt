package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_move_item
import noteelus.composeapp.generated.resources.composition_move_line
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.Test

// The pictures of the line and item handles in both themes, for the owner to choose from
// (docs/design/handles/), written to build/handles-pictures. The alternative for the whole block, a
// tab above it, is drawn over the pane by the test alone: the app has none of it
class PaneHandlesPicturesTest {

    private val out = File("build/handles-pictures").apply { mkdirs() }

    // Short enough to show whole in a pane of 400 by 200 dp, drawn at twice its size
    private val note = listOf(
        "Passer à la boulangerie avant midi",
        "puis chez le primeur pour les fruits",
        "et rentrer par le marché couvert",
        "",
        "- [ ] Pommes",
        "  - [ ] Golden",
        "  - [ ] Reinettes",
        "- [ ] Riz",
        "",
        "Fin de la liste.",
        "",
    ).joinToString("\n")

    private val line = runBlocking { getString(Res.string.composition_move_line) }
    private val item = runBlocking { getString(Res.string.composition_move_item) }
    private val block = runBlocking { getString(Res.string.composition_move_block) }

    // The paragraph the alternative's tab is drawn over, while it is set
    private var tabOver by mutableStateOf<Rect?>(null)

    private fun described(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun shoot(themeMode: ThemeMode, name: String, isPhone: Boolean = false, act: suspend (EditorTestApp, TestScene) -> Unit) = runBlocking {
        val app = EditorTestApp()
        app.userPreferencesRepository.setThemeMode(themeMode)
        app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
        tabOver = null
        val handler = object : UriHandler { override fun openUri(uri: String) {} }
        val scene = TestScene(width = 800, height = 480, density = 2f) {
            CompositionLocalProvider(LocalUriHandler provides handler, LocalPaneIsTouch provides isPhone) {
                NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                    Box {
                        CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                        AlternativeTab()
                    }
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

    // The alternative: no grip along the block, but a tab with the six dots lying down in the gap above
    // it, which lights and moves the whole block. Drawn here as hovered
    @androidx.compose.runtime.Composable
    private fun AlternativeTab() {
        val over = tabOver ?: return
        val card = Notee.colors.cardBg
        val lit = Notee.colors.menuLit
        val inset = Notee.colors.insetBg
        val dots = Notee.colors.textMuted
        Canvas(Modifier.fillMaxSize()) {
            val gutter = 16.dp.toPx()
            // The grip of the built design, hidden
            drawRect(card, Offset(over.left - gutter, over.top - 2.dp.toPx()), Size(GripWidth.toPx(), over.height + 4.dp.toPx()))
            // The whole block lit, as the tab is hovered
            // To the pane's right, as the band of a block: the card's 4 dp and its 16 dp of padding in
            val right = size.width - 16.dp.toPx()
            drawRoundRect(lit, Offset(over.left - 4.dp.toPx(), over.top - 2.dp.toPx()), Size(right - over.left, over.height + 4.dp.toPx()), CornerRadius(6.dp.toPx()))
            val tab = Rect(Offset(over.left - gutter + 1.dp.toPx(), over.top - 11.dp.toPx()), Size(22.dp.toPx(), 10.dp.toPx()))
            drawRoundRect(inset, tab.topLeft, tab.size, CornerRadius(5.dp.toPx()))
            val radius = 1.dp.toPx()
            for (column in 0..2) for (row in 0..1) {
                drawCircle(dots, radius, Offset(tab.center.x + (column - 1) * 4.dp.toPx(), tab.center.y + (row - 0.5f) * 3.5.dp.toPx()))
            }
        }
    }

    private fun bounds(scene: TestScene, text: String) = scene.texts.first { it.first.contains(text) }.second

    private suspend fun hover(app: EditorTestApp, scene: TestScene, x: Float, y: Float, until: () -> Boolean) {
        scene.hoverAt(x, y)
        app.waitUntil("the handles show") {
            repeat(4) {
                scene.clockMillis += 100
                scene.renderFrame()
            }
            until()
        }
    }

    private suspend fun overTheParagraph(app: EditorTestApp, scene: TestScene) {
        val text = bounds(scene, "puis chez")
        hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(line)).size == 3 }
    }

    private suspend fun overTheList(app: EditorTestApp, scene: TestScene) {
        val text = bounds(scene, "Golden")
        hover(app, scene, text.center.x, text.center.y) { scene.allBoundsOf(described(item)).size == 4 }
    }

    @Test
    fun theHandlesTheBandAndTheGrip() {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            // At rest under the pointer
            shoot(mode, "paragraph") { app, scene -> overTheParagraph(app, scene) }
            shoot(mode, "list") { app, scene -> overTheList(app, scene) }
            // The pointer on the second line's handle: that line is lit
            shoot(mode, "line-hovered") { app, scene ->
                overTheParagraph(app, scene)
                val handle = scene.allBoundsOf(described(line)).sortedBy { it.top }[1]
                scene.hoverAt(handle.center.x, handle.center.y)
            }
            // The pointer on the grip: the whole block is lit
            shoot(mode, "grip-hovered") { app, scene ->
                overTheParagraph(app, scene)
                val grip = scene.allBoundsOf(described(block)).single()
                scene.hoverAt(grip.center.x, grip.center.y)
            }
            // The first line dragged between the second and the third: its band, and the line where it lands
            shoot(mode, "line-dragged") { app, scene ->
                overTheParagraph(app, scene)
                val handle = scene.allBoundsOf(described(line)).sortedBy { it.top }[0]
                val paragraph = bounds(scene, "puis chez")
                scene.press(handle.center)
                scene.moveHeld(handle.center, Offset(handle.center.x + 80f, paragraph.top + paragraph.height * 2 / 3), steps = 12)
            }
            // Riz dragged under Golden, one level in: the line shows the indent it takes
            shoot(mode, "item-dragged") { app, scene ->
                overTheList(app, scene)
                val handle = scene.allBoundsOf(described(item)).sortedBy { it.top }[3]
                val target = bounds(scene, "Golden")
                scene.press(handle.center)
                scene.moveHeld(handle.center, Offset(handle.center.x + 36f, target.bottom + 4f), steps = 12)
            }
            // A phone: a long press holds the second line, lit, before the finger moves it
            shoot(mode, "phone-held", isPhone = true) { app, scene ->
                val paragraph = bounds(scene, "puis chez")
                scene.touchDown(Offset(paragraph.center.x, paragraph.center.y))
            }
            // The alternative for the whole block: a tab above it instead of the grip, hovered
            shoot(mode, "alternative-tab") { app, scene ->
                overTheParagraph(app, scene)
                val paragraph = bounds(scene, "puis chez")
                app.ui {
                    tabOver = paragraph
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                }
            }
        }
    }
}
