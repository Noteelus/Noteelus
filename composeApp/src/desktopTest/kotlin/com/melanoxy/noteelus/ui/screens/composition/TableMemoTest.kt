package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

// The tables of the open note are styled once while they do not change, however many they are
class TableMemoTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        waitForPane(text)
    }

    private suspend fun waitForPane(text: String) {
        app.waitUntil("the pane shows the text") {
            app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.text == text
        }
    }

    private suspend fun type(text: String) {
        app.type(text)
        waitForPane(text)
    }

    private fun tablesOf(items: List<CompositionItem>) = items.filterIsInstance<CompositionItem.Table>().map { it.uiState }

    private fun paneTables() = tablesOf(app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value)

    // An export makes every item again but for the tables it finds styled: those are the very rows
    // of the last build of the pane
    private suspend fun exportedTables() = tablesOf(
        app.compositionViewModel.exportItemsOf(
            app.noteRepository.noteEditorSession.editorStateFlow.value, app.appearanceState.colorsStateFlow.value,
        )
    )

    private fun tables(count: Int) = (1..count).joinToString("\n\n") { "| Name $it | Price |\n|---|---|\n| **row** $it | $it |" }

    @Test
    fun aNoteOfManyTablesStylesNoneAgainWhenAnotherPartChanges() = runBlocking {
        openNote("Text\n\n${tables(12)}")
        val first = paneTables()
        assertEquals(12, first.size)

        type("Text typed\n\n${tables(12)}")
        type("Text typed again\n\n${tables(12)}")

        // The pane keeps the items of its first build while they show the same: rows made again
        // since would be other ones
        val exported = exportedTables()
        first.indices.forEach { assertSame(first[it].rows, exported[it].rows, "table ${it + 1} was styled again") }
    }

    @Test
    fun anExportInOtherColoursLeavesTheTablesOfThePaneStyled() = runBlocking {
        openNote("Text\n\n${tables(12)}")
        val first = paneTables()

        app.compositionViewModel.exportItemsOf(
            app.noteRepository.noteEditorSession.editorStateFlow.value, com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors(com.melanoxy.noteelus.core.database.model.DarkBackground.Graphite),
        )

        val exported = exportedTables()
        first.indices.forEach { assertSame(first[it].rows, exported[it].rows, "table ${it + 1} was styled again") }
    }

    // The table itself does not change: only the files its pictures name come and go
    @Test
    fun aPictureThatComesOrGoesShowsAtTheNextBuild() = runBlocking {
        val names = listOf("first.png", "second.png")
        val table = "| Picture | Name |\n|---|---|\n" + names.joinToString("\n") { "| ![Alt]($it) | **x** |" }
        fun paths() = paneTables().single().cellImages.map { it[0]!!.file.path }
        val files = app.fileStorageManager
        openNote("Text\n\n$table")
        assertEquals(listOf("", ""), paths())

        names.forEach { files.saveFileNamed(it, byteArrayOf(1)) }
        type("Text 2\n\n$table")
        assertEquals(names.map { "${files.getStoragePath()}/$it" }, paths())

        files.deleteFile("${files.getStoragePath()}/${names[0]}")
        type("Text 3\n\n$table")
        assertEquals(listOf("", "${files.getStoragePath()}/${names[1]}"), paths())
    }

    @Test
    fun aFileOfAnotherNoteLeavesATableOfPicturesStyled() = runBlocking {
        val table = "| Picture | Name |\n|---|---|\n| ![Alt](first.png) | **x** |"
        app.fileStorageManager.saveFileNamed("first.png", byteArrayOf(1))
        openNote("Text\n\n$table")
        val first = paneTables().single()

        app.fileStorageManager.saveFileNamed("other.png", byteArrayOf(1))
        type("Text 2\n\n$table")

        assertSame(first.rows, exportedTables().single().rows)
    }
}
