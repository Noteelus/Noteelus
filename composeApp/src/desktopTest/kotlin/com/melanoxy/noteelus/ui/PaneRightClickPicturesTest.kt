@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.ui.components.items.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.menu.PointerMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.components.items.menu.TouchMenuSizes
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Link
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.composition.PaneMark
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.toolbar_bold
import noteelus.composeapp.generated.resources.toolbar_link
import noteelus.composeapp.generated.resources.toolbar_text_color
import noteelus.composeapp.generated.resources.toolbar_color_red
import noteelus.composeapp.generated.resources.toolbar_color_green
import noteelus.composeapp.generated.resources.toolbar_color_blue
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// The menus of a right click where the pane shows no block, and over a text being typed in (the
// backlog's row R), drawn off screen in both themes, at a Retina density, at a desktop's and a
// phone's width, in French as the owner reads them: written to build/right-click-pictures, to look
// at and to choose from (docs/design/history-and-insert). Asserts nothing
class PaneRightClickPicturesTest {

    // A clipboard of the test's own, holding some text, so that Coller shows in every picture
    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("PaneRightClickPicturesTest").apply { setContents(StringSelection("collé"), null) }
        override val nativeClipboard get() = awtClipboard
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            (clipEntry?.nativeClipEntry as? Transferable)?.let { awtClipboard.setContents(it, null) }
        }
    }

    private val folder = File("build/right-click-pictures").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(locale)

    private fun isText(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }

    private fun write(scene: TestScene, name: String) {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply { drawImage(image, 0, 0, null); dispose() }
        ImageIO.write(rgb, "png", File(folder, "$name.png"))
    }

    private fun TestScene.settle() {
        repeat(3) { renderFrame(); Thread.sleep(120); clockMillis += 3_000 }
        renderFrame()
    }

    private val budget = listOf(
        "# Un budget",
        "",
        "Ce que le mois coûte, et ce qu'il reste.",
        "",
        "::var[Loyer]{loyer=820}",
        "",
        "| Poste | Montant |",
        "|---|---|",
        "| Loyer | 820 |",
        "| Courses | 310 |",
        "",
        "> Penser au virement du 5.",
        "",
    ).joinToString("\n")

    // The pane alone, as the mode Rendu shows it, on the budget, a menu opened by what open does.
    // The menu over the pane, if any, is the alternative's, drawn where open says
    private fun picture(name: String, widthDp: Int, heightDp: Int, isTouch: Boolean, open: suspend (EditorTestApp, TestScene, (List<NoteeMenuEntry>, Offset) -> Unit) -> Unit) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp()
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            var overlay by mutableStateOf<Pair<List<NoteeMenuEntry>, Offset>?>(null)
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                ProvideNoteeContextMenus {
                    CompositionLocalProvider(LocalPaneIsTouch provides isTouch, LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes, LocalClipboard provides TestClipboard()) {
                        NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                                CompositionScreen(
                                    compositionUiState = app.compositionViewModel.compositionUiState.copy(
                                        isFullScreenStateFlow = MutableStateFlow(true),
                                        windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
                                    ),
                                    isTouch = isTouch,
                                )
                                overlay?.let { (entries, at) -> NoteeMenu(expanded = true, onDismissRequest = {}, entries = entries, at = at, isFocusable = false) }
                            }
                        }
                    }
                }
            }
            try {
                runBlocking {
                    val (_, notes) = app.folder("Exemples", "Un budget" to budget)
                    app.noteRepository.noteEditorSession.openNote(notes.single().id)
                    app.waitUntil("the pane shows the budget") { scene.renderFrame(); scene.texts.any { it.first == "Penser au virement du 5." } }
                    open(app, scene) { entries, at -> overlay = entries to at }
                }
                scene.settle()
                write(scene, "$name-$theme")
            } finally {
                scene.close()
                app.close()
            }
        }
    }

    private suspend fun TestScene.waitForTheMenu(app: EditorTestApp, label: String) =
        app.waitUntil("the menu shows $label, it shows ${popupTexts.map { it.first }}") { renderFrame(); clockMillis += 200; popupTexts.any { it.first == label } }

    // A right click, or a long press, in the gap between the paragraph and the field: the list of
    // « Insérer »
    private suspend fun inTheGap(app: EditorTestApp, scene: TestScene, isTouch: Boolean) {
        val paragraph = scene.texts.first { it.first.startsWith("Ce que le mois") }.second
        val at = Offset(paragraph.left + 60f * scale, paragraph.bottom + 4f * scale)
        if (isTouch) scene.touch(listOf(at), isLongPress = true) else scene.rightClickAt(at.x, at.y)
        scene.waitForTheMenu(app, "Tableau")
    }

    @Test
    fun theMenuOfAGap() {
        picture("insert-3-gap", 800, 600, isTouch = false) { app, scene, _ -> inTheGap(app, scene, isTouch = false) }
        picture("insert-3-gap-phone", 375, 760, isTouch = true) { app, scene, _ -> inTheGap(app, scene, isTouch = true) }
    }

    // Words of the paragraph selected while it is typed in, then a right click on them
    private suspend fun selectAndRightClick(app: EditorTestApp, scene: TestScene): Offset {
        val paragraph = scene.texts.first { it.first.startsWith("Ce que le mois") }.second
        scene.clickAt(paragraph.right - 2f, paragraph.center.y)
        app.waitUntil("the paragraph is typed in") { scene.renderFrame(); scene.focusedFieldText?.startsWith("Ce que") == true }
        // « le mois coûte »
        scene.selectInFocusedField(7, 21)
        scene.renderFrame()
        val at = Offset(paragraph.left + 80f * scale, paragraph.center.y)
        scene.rightClickAt(at.x, at.y)
        scene.waitForTheMenu(app, getString(Res.string.composition_menu_edit_in_editor))
        return at
    }

    @Test
    fun theMenuOfASelection() {
        picture("insert-4-selection", 800, 600, isTouch = false) { app, scene, _ -> selectAndRightClick(app, scene) }
        // The alternative: the same marks as entries of their own, the colours in a sub-menu
        picture("insert-4-selection-alternative", 800, 600, isTouch = false) { app, scene, overlay ->
            val at = selectAndRightClick(app, scene)
            val marks = PaneMark.entries.map { mark -> NoteeMenuEntry.Action(getString(mark.label), mark.icon, mark.keys?.let { it.keysName() }) {} }
            val link = NoteeMenuEntry.Action(getString(Res.string.toolbar_link), ToolbarIconPack.Link, KeyShortcut.LINK.keysName()) {}
            val colours = NoteeMenuEntry.SubMenu(getString(Res.string.toolbar_text_color), ToolbarIconPack.ColorFilter,
                listOf(Res.string.toolbar_color_red, Res.string.toolbar_color_green, Res.string.toolbar_color_blue).map { NoteeMenuEntry.Action(getString(it)) {} })
            // Close the chosen look, then draw the other where it was, over the same selection
            scene.pressKey(androidx.compose.ui.input.key.Key.Escape)
            app.waitUntil("the menu is closed") { scene.renderFrame(); scene.clockMillis += 200; scene.popupCount == 0 }
            val rest = listOf(
                NoteeMenuEntry.Action("Couper", ActionbarIconPack.Cut, "⌘X") {},
                NoteeMenuEntry.Action("Copier", ActionbarIconPack.Files, "⌘C") {},
                NoteeMenuEntry.Action("Coller", ActionbarIconPack.ClipboardPaste, "⌘V") {},
            )
            val block = listOf(
                NoteeMenuEntry.Action("Monter", ActionbarIconPack.ArrowMoveUp) {},
                NoteeMenuEntry.Action("Descendre", ActionbarIconPack.ArrowMoveDown) {},
            )
            overlay(
                marks.take(PaneMark.Code.ordinal + 1) + link + marks.drop(PaneMark.Code.ordinal + 1) + colours +
                    NoteeMenuEntry.Divider + rest + NoteeMenuEntry.Divider + block + NoteeMenuEntry.Divider +
                    NoteeMenuEntry.SubMenu("Insérer", ActionbarIconPack.Plus, emptyList()) +
                    NoteeMenuEntry.Divider + NoteeMenuEntry.Action(getString(Res.string.composition_menu_edit_in_editor), ActionbarIconPack.Pencil) {},
                at,
            )
        }
    }

    @Test
    fun theMenuOfACaret() {
        picture("insert-5-caret", 800, 600, isTouch = false) { app, scene, _ ->
            val paragraph = scene.texts.first { it.first.startsWith("Ce que le mois") }.second
            scene.clickAt(paragraph.right - 2f, paragraph.center.y)
            app.waitUntil("the paragraph is typed in") { scene.renderFrame(); scene.focusedFieldText?.startsWith("Ce que") == true }
            scene.rightClickAt(paragraph.left + 80f * scale, paragraph.center.y)
            scene.waitForTheMenu(app, "Valeur d'un champ")
            scene.settle()
            scene.clickOn(isText("Valeur d'un champ"))
            scene.waitForTheMenu(app, "loyer")
        }
        // Bold is the first button: its tooltip names it with its keys
        picture("insert-4-selection-tooltip", 800, 600, isTouch = false) { app, scene, _ ->
            selectAndRightClick(app, scene)
            scene.settle()
            val bold = getString(Res.string.toolbar_bold)
            val button = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(bold) == true }!!
            scene.hoverAt(button.center.x, button.center.y)
            repeat(4) { scene.renderFrame(); Thread.sleep(200); scene.clockMillis += 300 }
        }
    }
}
