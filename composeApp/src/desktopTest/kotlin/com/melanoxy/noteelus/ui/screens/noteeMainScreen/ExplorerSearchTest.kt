package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.matchesExplorerQuery
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.explorer_search_no_result
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExplorerSearchTest {

    private val app = EditorTestApp()
    private lateinit var tree: Tree<ExplorerElement>
    private val actionBarUiState = app.sharedComponentViewModel.actionBarUiState
    private val screen = TestScene {
        NoteeTheme {
            Column(Modifier.fillMaxSize()) {
                ExplorerContent(actionBarUiState) { tree = it }
            }
        }
    }

    private val rows get() = onMainThread { tree.nodes.map { it.name } }

    private fun onMainThread(read: () -> List<String>): List<String> {
        var names = emptyList<String>()
        app.ui { names = read() }
        return names
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private suspend fun waitForRows(vararg names: String) {
        app.waitUntil("the rows are ${names.toList()}, they are $rows") { rows == names.toList() }
    }

    private fun focusSearchBar() {
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
    }

    private fun clickClearSearch() {
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Effacer la recherche") == true
        }
    }

    private fun clickRow(name: String) {
        screen.clickOn {
            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true
        }
    }

    @Test
    fun accentAndCaseMatchingFunctionWorks() {
        assertTrue(matchesExplorerQuery("Été", "ete"))
        assertTrue(matchesExplorerQuery("ete", "ÉTÉ"))
        assertTrue(matchesExplorerQuery("Crème brûlée à Noël", "CREME BRULEE A NOEL"))
        assertTrue(matchesExplorerQuery("garçon", "GARCON"))
        assertTrue(matchesExplorerQuery("Île où l'on a reçu", "ile ou l'on a recu"))
        assertTrue(matchesExplorerQuery("Simple Note", ""))
        assertFalse(matchesExplorerQuery("Hiver", "ete"))
    }

    @Test
    fun searchBarDoesNotTakeFocusWithoutUserAction() = runBlocking {
        app.folder("Work", "Report" to "text")
        waitForRows("Work")
        app.settle()

        assertEquals(null, screen.focusedFieldSelection)
    }

    @Test
    fun searchByNoteTitleAndByFolderNameAndAccentsAndNoResultAndRestore() = runBlocking {
        app.folder("Work", "Report" to "one", "Budget" to "two")
        app.folder("Vacances", "Été" to "sun", "ete" to "plain")
        waitForRows("Work", "Vacances")

        // Open Work and leave Vacances closed before searching
        clickRow("Work")
        waitForRows("Work", "Report", "Budget", "Vacances")

        // Search by note title: keeps folder with only the matching note, opened
        focusSearchBar()
        screen.typeText("bud")
        waitForRows("Work", "Budget")

        // Clear restores Work open and Vacances closed
        clickClearSearch()
        waitForRows("Work", "Report", "Budget", "Vacances")

        // Search by folder name: keeps matching folder with all its notes, opened
        focusSearchBar()
        screen.typeText("vac")
        waitForRows("Vacances", "Été", "ete")

        clickClearSearch()
        waitForRows("Work", "Report", "Budget", "Vacances")

        // Accents and case: "ete" finds both "Été" and "ete"
        focusSearchBar()
        screen.typeText("ete")
        waitForRows("Vacances", "Été", "ete")

        clickClearSearch()
        waitForRows("Work", "Report", "Budget", "Vacances")

        // "ÉTÉ" typed finds both "Été" and "ete"
        focusSearchBar()
        screen.typeText("ÉTÉ")
        waitForRows("Vacances", "Été", "ete")

        // No result: shows the one line saying so
        val noResultText = getString(Res.string.explorer_search_no_result)
        screen.typeText("zzz")
        waitForRows()
        app.waitUntil("the no-result line '$noResultText' is shown") {
            screen.texts.any { it.first == noResultText }
        }

        // Clearing restores the tree as it was before the search (Work open, Vacances closed)
        clickClearSearch()
        waitForRows("Work", "Report", "Budget", "Vacances")
        assertFalse(screen.texts.any { it.first == noResultText })
    }

    @Test
    fun escapeClearsTheFieldOnDesktop() = runBlocking {
        app.folder("Work", "Report" to "one")
        app.folder("Home", "Shopping" to "two")
        waitForRows("Work", "Home")

        clickRow("Work")
        waitForRows("Work", "Report", "Home")

        focusSearchBar()
        screen.typeText("shop")
        waitForRows("Home", "Shopping")

        screen.pressKey(Key.Escape)

        waitForRows("Work", "Report", "Home")
        assertEquals("", screen.textFields.single().first)
    }

    @Test
    fun searchByNoteContentRevealsMatchingNoteUnderItsFolder() = runBlocking {
        app.folder("Work", "Report" to "Analyse financière trimestrielle", "Notes" to "Rien de spécial")
        app.folder("Home", "Shopping" to "Lait et café")
        waitForRows("Work", "Home")

        focusSearchBar()
        screen.typeText("financiere")
        waitForRows("Work", "Report")

        clickClearSearch()
        waitForRows("Work", "Home")
    }

    @Test
    fun aNewQueryShowsItsOwnBodyMatchAndNotThePreviousOne() = runBlocking {
        app.folder("Work", "Report" to "Analyse financiere trimestrielle", "Notes" to "Rien de particulier")
        waitForRows("Work")

        focusSearchBar()
        screen.typeText("financiere")
        waitForRows("Work", "Report")

        clickClearSearch()
        waitForRows("Work")
        focusSearchBar()
        screen.typeText("particulier")
        waitForRows("Work", "Notes")
    }
}
