package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Esc empties the explorer search only while its field has the focus. Any other Esc goes on to Back,
// which leaves the full screen, as before the search existed. A search bar does not empty itself on
// an Esc pressed elsewhere
class ExplorerSearchEscapeTest {

    private val app = EditorTestApp()
    private lateinit var tree: Tree<ExplorerElement>
    private val actionBarUiState = app.sharedComponentViewModel.actionBarUiState

    // The find bar of the editor: a search bar that does not ask for Esc to empty it
    private val findQuery = MutableStateFlow("budget")

    // A Back that nothing on the screen took, as the full screen would get it
    private val backsLeftToTheRest = AtomicInteger()

    private val screen = TestScene {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { backsLeftToTheRest.incrementAndGet() }
        )
        NoteeTheme {
            Column(Modifier.fillMaxSize()) {
                ExplorerContent(actionBarUiState) { tree = it }
                NoteeSearchBar(
                    noteeSearchBarUiState = NoteeSearchBarUiState(
                        searchFieldValueStateFlow = findQuery,
                        onSearchBarTextFieldValueChange = { findQuery.value = it },
                    )
                )
                Box(Modifier.size(10.dp).semantics { contentDescription = "Elsewhere" }.focusable())
            }
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private val rows: List<String>
        get() {
            var names = emptyList<String>()
            app.ui { names = tree.nodes.map { it.name } }
            return names
        }

    private suspend fun waitForRows(vararg names: String) {
        app.waitUntil("the rows are ${names.toList()}, they are $rows") { rows == names.toList() }
    }

    // The explorer search comes first on the screen, the find bar second
    private val explorerSearchText get() = screen.textFields.first().first

    private fun focusExplorerSearch() {
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
    }

    private fun focusFindBar() {
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "budget" }
    }

    private fun focusElsewhere() {
        screen.requestFocus {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Elsewhere") == true &&
                SemanticsActions.RequestFocus in it.config
        }
    }

    @Test
    fun escWithTheFocusElsewhereLeavesTheSearchAndGoesBack() = runBlocking {
        app.folder("Work", "Report" to "one")
        app.folder("Home", "Shopping" to "two")
        waitForRows("Work", "Home")

        focusExplorerSearch()
        screen.typeText("shop")
        waitForRows("Home", "Shopping")

        // The user is somewhere else, the search still filters the tree: Esc is not for it
        focusElsewhere()
        app.settle()
        screen.pressKey(Key.Escape)
        app.settle()

        assertEquals(listOf("Home", "Shopping"), rows)
        assertEquals("shop", explorerSearchText)
        assertEquals("budget", findQuery.value)
        assertEquals(1, backsLeftToTheRest.get())

        // Back in the field, Esc empties it and goes no further
        focusExplorerSearch()
        app.settle()
        screen.pressKey(Key.Escape)
        waitForRows("Work", "Home")
        assertEquals("", explorerSearchText)
        assertEquals(1, backsLeftToTheRest.get())
    }

    @Test
    fun escInASearchBarThatDoesNotAskForItKeepsItsText() = runBlocking {
        focusFindBar()
        app.settle()
        screen.pressKey(Key.Escape)
        app.settle()

        assertEquals("budget", findQuery.value)
        assertEquals(1, backsLeftToTheRest.get())
    }
}
