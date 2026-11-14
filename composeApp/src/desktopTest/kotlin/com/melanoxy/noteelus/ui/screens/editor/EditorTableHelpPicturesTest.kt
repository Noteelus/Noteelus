@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.NoteeShownText
import com.melanoxy.noteelus.notee.NoteeTableAligner
import com.melanoxy.noteelus.ui.components.items.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.PointerMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.components.items.menu.TouchMenuSizes
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.editor_table_add_column
import noteelus.composeapp.generated.resources.editor_table_delete
import org.jetbrains.compose.resources.getString
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Renders the editor's table help (menus and edge '+' marks) in both themes and at desktop and
// phone widths into docs/design/editor-tables/table-help-{menu,plus}-{desktop,phone}-{light,dark}.png
class EditorTableHelpPicturesTest {

    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("EditorTableHelpPicturesTest").apply {
            setContents(StringSelection("collé"), null)
        }
        @Suppress("OVERRIDE_DEPRECATION")
        override val nativeClipboard get() = awtClipboard
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            val text = (clipEntry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
            if (text != null) awtClipboard.setContents(StringSelection(text), null)
        }
    }

    private val app = EditorTestApp()
    private val clipboard = TestClipboard()
    private val scale = 2f
    private val out = File("../docs/design/editor-tables").apply { mkdirs() }
    private val originalLocale = Locale.getDefault()

    @BeforeTest
    fun setFrenchLocale() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun closeApp() {
        Locale.setDefault(originalLocale)
        app.close()
    }

    private val note = """
        # Budget du voyage

        Table: Dépenses
        | Poste | Coût | Note |
        |:------|-----:|:-----|
        | Train | 136 | Aller-retour |
        | Hôtel | 285 | 3 nuits |
        | Repas | 140 | Marchés |
        | Visites | 48 | Musées |

        Reste à réserver les billets.
    """.trimIndent()

    private fun scene(width: Int, height: Int, theme: ThemeMode, isTouch: Boolean) =
        TestScene(width = (width * scale).toInt(), height = (height * scale).toInt(), density = scale) {
            NoteeTheme(themeMode = theme) {
                val colors = Notee.colors
                LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                ProvideNoteeContextMenus {
                    CompositionLocalProvider(
                        LocalAppConfiguration provides AppConfiguration(width.dp, height.dp),
                        LocalClipboard provides clipboard,
                        LocalPaneIsTouch provides isTouch,
                        LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes,
                    ) {
                        EditorScreen(
                            editorUiState = app.editorViewModel.editorUiState,
                            onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                            onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        )
                    }
                }
            }
        }

    private fun TestScene.field() = run {
        var found: Pair<TextLayoutResult, androidx.compose.ui.geometry.Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let { found = it to node.boundsInRoot }
            found != null
        }
        checkNotNull(found) { "no editor on the screen" }
    }

    private fun pointAtNoteOffset(screen: TestScene, offset: Int): Offset {
        val (layout, bounds) = screen.field()
        val shown = (NoteeTableAligner().shownOf(app.editorText, 1_000) ?: NoteeShownText(app.editorText, emptyList())).toShown(offset)
        val rect = layout.getBoundingBox(shown.coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0)))
        return Offset(bounds.left + rect.center.x, bounds.top + rect.center.y)
    }

    private fun hasDesc(desc: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true
    }

    private var noteCount = 0

    private suspend fun openIn(screen: TestScene, caret: Int) {
        val (folder, notes) = app.folder("Budget ${noteCount++}", "Budget du voyage" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.select(TextRange(caret))
        app.waitUntil("table aligned for picture") {
            screen.renderFrame()
            runCatching { screen.field().first.layoutInput.text.text.contains("Aller-retour") }.getOrDefault(false)
        }
        app.settle()
        screen.renderFrame()
    }

    private suspend fun advanceAnimations(screen: TestScene) {
        repeat(4) {
            screen.renderFrame()
            delay(20)
            screen.clockMillis += 200
        }
        screen.renderFrame()
    }

    @Test
    fun picturesInBothThemesAndWidths() = runBlocking {
        val labelAddColumn = getString(Res.string.editor_table_add_column)
        val labelDeleteTable = getString(Res.string.editor_table_delete)
        val hotelStart = note.indexOf("Hôtel")
        val trainEnd = note.indexOf("Aller-retour") + "Aller-retour".length
        val headerMid = note.indexOf("Poste") + 2

        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val themeName = theme.name.lowercase()

            // Desktop context menu (with word selected so Couper/Copier/Coller/Tout sélectionner and table entries all show)
            scene(880, 560, theme, isTouch = false).use { screen ->
                openIn(screen, hotelStart)
                val pt = pointAtNoteOffset(screen, hotelStart + 2)
                screen.doubleClickAt(pt.x, pt.y)
                app.waitUntil("word selected for context menu") { !app.selection.collapsed }
                screen.rightClickAt(pt.x, pt.y)
                app.waitUntil("desktop context menu opens") {
                    screen.renderFrame()
                    screen.popupTexts.any { it.first == labelDeleteTable }
                }
                advanceAnimations(screen)
                File(out, "table-help-menu-desktop-$themeName.png").writeBytes(screen.pngAtTheClock())
            }

            // Phone touch long-press menu (non-focusable TouchMenuSizes sheet, no selection)
            scene(400, 680, theme, isTouch = true).use { screen ->
                openIn(screen, trainEnd)
                val pt = pointAtNoteOffset(screen, hotelStart + 2)
                screen.touch(listOf(pt), isLongPress = true)
                app.waitUntil("phone touch table menu opens") {
                    screen.renderFrame()
                    screen.popupTexts.any { it.first == labelDeleteTable }
                }
                advanceAnimations(screen)
                File(out, "table-help-menu-phone-$themeName.png").writeBytes(screen.pngAtTheClock())
            }

            // Desktop edge '+' marks (pointer hovers Column + so it lights up alongside Row +)
            scene(880, 460, theme, isTouch = false).use { screen ->
                openIn(screen, note.indexOf("Budget du voyage") + 4)
                // Over the header's last column, where the pointer asks for the mark for a column
                val headerPt = pointAtNoteOffset(screen, note.indexOf("| Note") + 3)
                screen.hoverAt(headerPt.x, headerPt.y)
                app.waitUntil("desktop + marks appear") {
                    screen.clockMillis += 100
                    screen.renderFrame()
                    screen.boundsOf(hasDesc(labelAddColumn)) != null
                }
                val colPlus = screen.boundsOf(hasDesc(labelAddColumn))!!
                screen.hoverAt(colPlus.center.x, colPlus.center.y)
                advanceAnimations(screen)
                File(out, "table-help-plus-desktop-$themeName.png").writeBytes(screen.pngAtTheClock())
            }

            // Phone touch edge '+' marks (focused field with caret inside the table)
            scene(400, 540, theme, isTouch = true).use { screen ->
                openIn(screen, hotelStart + 2)
                app.waitUntil("phone + marks appear") {
                    screen.clockMillis += 100
                    screen.renderFrame()
                    screen.boundsOf(hasDesc(labelAddColumn)) != null
                }
                advanceAnimations(screen)
                File(out, "table-help-plus-phone-$themeName.png").writeBytes(screen.pngAtTheClock())
            }
        }

        val names = listOf(
            "table-help-menu-desktop-light.png",
            "table-help-menu-desktop-dark.png",
            "table-help-menu-phone-light.png",
            "table-help-menu-phone-dark.png",
            "table-help-plus-desktop-light.png",
            "table-help-plus-desktop-dark.png",
            "table-help-plus-phone-light.png",
            "table-help-plus-phone-dark.png",
        )
        for (name in names) {
            assertTrue(File(out, name).length() > 0, "$name must be non-empty")
        }
    }
}
