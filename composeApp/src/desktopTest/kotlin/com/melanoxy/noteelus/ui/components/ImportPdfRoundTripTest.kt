package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The round trip the owner tries first: a note exported to PDF by the app itself, then imported by « Importer ».
// The words of the note come back, in order (letters only: the marks of the syntax, the numbers of a list and
// the targets of links are not words of the page).
class ImportPdfRoundTripTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scene = TestScene {
        NoteSnapshotHost(
            snapshotter = app.noteSnapshotter,
            itemsOf = app.compositionViewModel::lightItemsOf,
            exportItemsOf = app.compositionViewModel::exportItemsOf,
        )
    }
    private val pickedDir = TemporaryFolder().apply { create() }
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun inFrench() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun restore() {
        scene.close()
        app.close()
        pickedDir.delete()
        Locale.setDefault(realLocale)
    }

    private fun resource(name: String): String =
        String(javaClass.getResourceAsStream("/import/pdf/$name")!!.readBytes(), Charsets.UTF_8)

    private suspend fun exportedPdfOf(name: String, title: String, text: String): ByteArray {
        val (folder, notes) = app.folder("Source $name", title to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.fileSaver.files.clear()
        app.noteeManager.snackbars.clear()
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsPdf) }
        app.waitUntil("the export preview opens") { app.sharedComponentViewModel.exportPreviewStateFlow.value != null }
        app.ui { app.sharedComponentViewModel.confirmNoteExport() }
        app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
        return app.fileSaver.files.single().bytes
    }

    private suspend fun importedNoteOf(name: String, pdf: ByteArray): Pair<String, String> {
        val (folder, _) = app.folder("Import $name")
        app.ui { app.clickFolder(folder) }
        app.waitUntil("the folder is open") { app.selectedFolderId == folder.id }
        val file = PlatformFile(File(pickedDir.root, "$name.pdf").apply { writeBytes(pdf) })
        app.filePicker.answer = { listOf(file) }
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ImportNote) }
        app.waitUntil("the note is imported") {
            app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().size == 1
        }
        // The italic line of what was not kept (« tableaux, lus ligne par ligne » for the menu) is the app's, not the page's
        val lostLine = Regex("\n\n\\*Non repris du fichier d'origine : [^\n]*\\*$")
        return app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().single()
            .let { it.title to it.content.replace(lostLine, "") }
    }

    private val word = Regex("\\p{L}[\\p{L}'’-]*")

    private fun wordsOf(text: String): List<String> = word.findAll(text).map { it.value }.toList()

    // The words the page shows: no link target, no check box mark
    private fun shownWordsOf(source: String): List<String> = wordsOf(
        source.replace(Regex("\\]\\([^)]*\\)"), "]").replace(Regex("- \\[[ x]]"), "-")
    )

    @Test
    fun theNotesTheAppExportsComeBackWithAllTheirWordsInOrder() = runBlocking {
        for (name in listOf("essai", "menu", "marche")) {
            val source = resource("app-$name.md")
            val title = source.lineSequence().first().removePrefix("# ")
            val pdf = exportedPdfOf(name, title, source)
            val (importedTitle, imported) = importedNoteOf(name, pdf)

            assertEquals(title, importedTitle, "the title of $name")
            assertEquals(shownWordsOf(source), wordsOf(imported), "the words of $name, in order\n$imported")
            assertTrue(imported.startsWith("# $title"), "$name starts with its title: $imported")
        }
    }

    @Test
    fun theExportedEssayComesBackAsAHeadingTwoListsAndItsParagraphs() = runBlocking {
        val source = resource("app-essai.md")
        val (_, imported) = importedNoteOf("essai", exportedPdfOf("essai", "Un été à Lisbonne", source))
        val blocks = imported.split("\n\n")
        assertEquals("# Un été à Lisbonne", blocks.first())
        assertTrue("## À emporter" in blocks, imported)
        assertTrue("## Le programme" in blocks, imported)
        assertTrue(blocks.any { it.startsWith("- Des chaussures de marche confortables\n- ") }, imported)
        assertTrue(blocks.any { it.startsWith("1. Matin : le quartier de Belém et ses pastéis\n2. ") }, imported)
        assertTrue(blocks.any { it == "> « On ne voit bien qu’avec le cœur. »" }, imported)
    }
}
