package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.PointerMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.TouchMenuSizes
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.noteTabMenuEntries
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBackPlace
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.composition.PaneBackPlace
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_back_to_previous_note
import noteelus.composeapp.generated.resources.composition_insert_block
import noteelus.composeapp.generated.resources.composition_menu_insert
import org.jetbrains.compose.resources.getString
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// The way back after a link, « Insérer » and « Dupliquer » drawn off screen in both themes, at a
// Retina density and at a phone's width, in French as the owner reads them: written to
// build/history-insert-pictures, to look at and to choose from (docs/design/history-and-insert).
// Asserts nothing
class HistoryAndInsertPicturesTest {

    private val folder = File("build/history-insert-pictures").apply { mkdirs() }
    private val scale = 2f
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(locale)

    private fun isText(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
    private fun isDescribed(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }

    private fun write(scene: TestScene, name: String, cutTopDp: Int = 0) {
        val whole = ImageIO.read(ByteArrayInputStream(scene.png()))
        val cut = (cutTopDp * scale).toInt()
        val image = whole.getSubimage(0, cut, whole.width, whole.height - cut)
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 0, 0, null)
            dispose()
        }
        ImageIO.write(rgb, "png", File(folder, "$name.png"))
    }

    private fun TestScene.settle() {
        repeat(3) { renderFrame(); Thread.sleep(120); clockMillis += 3_000 }
        renderFrame()
    }

    private val welcome = "# Bienvenue\n\nNoteelus écrit vos notes en Notee, un Markdown qui calcule.\n\n::note[Un budget]{budget=$B}\n\n::note[Une liste de courses]{courses=$C}\n"
    private val budget = listOf(
        "# Un budget",
        "",
        "Ce que le mois coûte, et ce qu'il reste.",
        "",
        "| Poste | Montant |",
        "|---|---|",
        "| Loyer | 820 |",
        "| Courses | 310 |",
        "",
        "- [x] Payer le loyer",
        "- [ ] Relever le compteur",
        "",
        "> Penser au virement du 5.",
        "",
    ).joinToString("\n")

    // The pane on the note a link led to, as a desktop shows it alone (the mode Rendu), beside the
    // editor, or as a phone does, the pointer over the way back when hovering
    private fun paneAfterALink(name: String, place: PaneBackPlace, widthDp: Int, heightDp: Int, isTouch: Boolean, isAlone: Boolean, hovers: Boolean = false) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp()
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                CompositionLocalProvider(LocalPaneBackPlace provides place, LocalPaneIsTouch provides isTouch) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            val state = app.compositionViewModel.compositionUiState.copy(isFullScreenStateFlow = MutableStateFlow(isAlone))
                            // A phone's pane has no window buttons
                            CompositionScreen(
                                compositionUiState = if (isTouch) state.copy(windowControlButtonsStateFlow = MutableStateFlow(emptyList())) else state,
                                isTouch = isTouch,
                            )
                        }
                    }
                }
            }
            try {
                runBlocking {
                    val folderId = app.folderDao.upsert(FolderEntity(name = "Exemples"))
                    app.noteDao.upsert(NoteEntity(folderId = folderId, title = "Un budget", content = budget, uuid = B))
                    app.noteDao.upsert(NoteEntity(folderId = folderId, title = "Une liste de courses", content = "- [ ] pain", uuid = C))
                    val from = app.noteDao.upsert(NoteEntity(folderId = folderId, title = "Bienvenue", content = welcome, uuid = A))
                    val session = app.noteRepository.noteEditorSession
                    session.openNote(from)
                    val to = app.liveNotes().single { it.uuid == B }
                    session.openNote(to.id, byLink = true)
                    app.waitUntil("the pane shows the budget") { scene.renderFrame(); scene.texts.any { it.first == "Penser au virement du 5." } }
                    val back = getString(Res.string.composition_back_to_previous_note)
                    app.waitUntil("the way back shows") { scene.renderFrame(); scene.boundsOf(isDescribed(back)) != null }
                    if (hovers) {
                        val bounds = scene.boundsOf(isDescribed(back))!!
                        scene.hoverAt(bounds.center.x, bounds.center.y)
                        scene.renderFrame()
                        Thread.sleep(900)
                    }
                }
                scene.settle()
                // A phone has no band over its pane: the desktop's, which a test always draws, is
                // cut off unless the arrow is in it
                write(scene, "$name-$theme", cutTopDp = if (isTouch && place == PaneBackPlace.UnderTheBand) 27 else 0)
            } finally {
                scene.close()
                app.close()
            }
        }
    }

    @Test
    fun theWayBackUnderTheBand() {
        paneAfterALink("back-1-line-alone", PaneBackPlace.UnderTheBand, 560, 300, isTouch = false, isAlone = true)
        paneAfterALink("back-1-line-alone-hover", PaneBackPlace.UnderTheBand, 560, 300, isTouch = false, isAlone = true, hovers = true)
        paneAfterALink("back-1-line-split", PaneBackPlace.UnderTheBand, 560, 300, isTouch = false, isAlone = false)
        paneAfterALink("back-1-line-phone", PaneBackPlace.UnderTheBand, 375, 420, isTouch = true, isAlone = false)
    }

    @Test
    fun theWayBackInTheBand() {
        paneAfterALink("back-2-band-alone", PaneBackPlace.InTheBand, 560, 300, isTouch = false, isAlone = true)
        paneAfterALink("back-2-band-alone-hover", PaneBackPlace.InTheBand, 560, 300, isTouch = false, isAlone = true, hovers = true)
        paneAfterALink("back-2-band-split", PaneBackPlace.InTheBand, 560, 300, isTouch = false, isAlone = false)
        paneAfterALink("back-2-band-phone", PaneBackPlace.InTheBand, 375, 420, isTouch = true, isAlone = false)
    }

    // « Insérer » from a block's menu, its list open, and from the + under a block
    private fun insertMenu(name: String, widthDp: Int, heightDp: Int, isTouch: Boolean, fromThePlus: Boolean = false, opensTitle: Boolean = false) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp()
            app.appearanceState.publish(if (mode == ThemeMode.Dark) darkNoteeColors(DarkBackground.Graphite) else lightNoteeColors())
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                CompositionLocalProvider(LocalPaneIsTouch provides isTouch, LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            CompositionScreen(
                                compositionUiState = app.compositionViewModel.compositionUiState.copy(isFullScreenStateFlow = MutableStateFlow(true)),
                                isTouch = isTouch,
                            )
                        }
                    }
                }
            }
            try {
                runBlocking {
                    val (_, notes) = app.folder("Exemples", "Un budget" to budget)
                    app.noteRepository.noteEditorSession.openNote(notes.single().id)
                    app.waitUntil("the pane shows the budget") { scene.renderFrame(); scene.texts.any { it.first == "Penser au virement du 5." } }
                    val paragraph = scene.texts.first { it.first.startsWith("Ce que le mois") }.second
                    if (fromThePlus) {
                        val plus = getString(Res.string.composition_insert_block)
                        scene.hoverAt(paragraph.center.x, paragraph.bottom + 4f * scale)
                        app.waitUntil("the + shows") { scene.clockMillis += 100; scene.renderFrame(); scene.allBoundsOf(isDescribed(plus)).isNotEmpty() }
                        scene.clickOn(isDescribed(plus))
                        app.waitUntil("the list is open") { scene.renderFrame(); scene.clockMillis += 200; scene.popupTexts.size > 8 }
                        scene.settle()
                        // Liste, open on its three kinds
                        scene.clickOn(isText("Liste"))
                        app.waitUntil("Liste is open") { scene.renderFrame(); scene.clockMillis += 200; scene.popupTexts.any { it.first == "Liste numérotée" } }
                    } else {
                        val insert = getString(Res.string.composition_menu_insert)
                        if (isTouch) scene.touch(listOf(Offset(paragraph.left + 20f, paragraph.center.y)), isLongPress = true)
                        else scene.rightClickAt(paragraph.left + 20f, paragraph.center.y)
                        app.waitUntil("the menu shows Insérer, it shows ${scene.popupTexts.map { it.first }}") { scene.renderFrame(); scene.clockMillis += 200; scene.popupTexts.any { it.first == insert } }
                        scene.settle()
                        scene.clickOn(isText(insert))
                    }
                    app.waitUntil("the list is open") { scene.renderFrame(); scene.clockMillis += 200; scene.popupTexts.size > 8 }
                    if (opensTitle) {
                        scene.settle()
                        scene.clickOn(isText("Titre"))
                        app.waitUntil("Titre is open") { scene.renderFrame(); scene.clockMillis += 200; scene.popupTexts.any { it.first == "Grand titre" } }
                    }
                }
                scene.settle()
                write(scene, "$name-$theme")
            } finally {
                scene.close()
                app.close()
            }
        }
    }

    @Test
    fun insertFromABlocksMenu() {
        // The app's first window, 800 by 600: the list fits it
        insertMenu("insert-1-menu", 800, 600, isTouch = false)
        insertMenu("insert-1-menu-title", 800, 600, isTouch = false, opensTitle = true)
        insertMenu("insert-1-menu-phone", 375, 760, isTouch = true)
        insertMenu("insert-1-menu-title-phone", 375, 760, isTouch = true, opensTitle = true)
    }

    @Test
    fun insertFromThePlus() = insertMenu("insert-2-plus-list", 800, 600, isTouch = false, fromThePlus = true)

    // « Dupliquer » in the menu of a note's row of the explorer, and in a tab's
    @Composable
    private fun OpenMenu(entries: List<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry>) {
        var isOpen by remember { mutableStateOf(true) }
        NoteeMenu(expanded = isOpen, onDismissRequest = { isOpen = false }, entries = entries, at = Offset(24f * scale, 16f * scale))
    }

    private fun menu(name: String, widthDp: Int, heightDp: Int, isTouch: Boolean, entries: @Composable () -> List<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry>) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                    CompositionLocalProvider(LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) { OpenMenu(entries()) }
                    }
                }
            }
            try {
                scene.settle()
                val duplicate = scene.popupTexts.firstOrNull { it.first == "Dupliquer" }?.second
                if (duplicate != null && !isTouch) {
                    scene.hoverAt(duplicate.center.x, duplicate.center.y)
                    scene.settle()
                }
                write(scene, "$name-$theme")
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun duplicateInTheExplorersMenuAndATabs() {
        val folderEntity = FolderEntity(id = 10L, name = "Exemples")
        val noteEntity = NoteEntity(id = 20L, folderId = 10L, title = "Un budget", content = "")
        val element = NoteElement(id = 20L, name = "Un budget", folderEntity = folderEntity, noteEntity = noteEntity)
        menu("duplicate-1-explorer", 300, 340, isTouch = false) { explorerMenuEntries(element, hasSomethingToPaste = true, onAction = {}) }
        menu("duplicate-1-explorer-phone", 340, 560, isTouch = true) { explorerMenuEntries(element, hasSomethingToPaste = true, onAction = {}, onSelect = {}) }
        val tab = NoteTabStateItem(index = 0, noteId = 20L, title = "Un budget", selected = true)
        menu("duplicate-2-tab", 340, 300, isTouch = false) { noteTabMenuEntries(tab) {} }
    }

    private companion object {
        const val A = "a0a0a0a0-0000-4000-8000-000000000001"
        const val B = "b0b0b0b0-0000-4000-8000-000000000001"
        const val C = "c0c0c0c0-0000-4000-8000-000000000001"
    }
}
