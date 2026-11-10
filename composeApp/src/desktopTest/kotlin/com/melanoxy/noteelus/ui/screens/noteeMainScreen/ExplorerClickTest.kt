package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test

// A click on a row of the explorer counts at once. A double-click handler on the rows made every
// click wait out the double-click timeout (300 ms) first, which the owner felt as latency
class ExplorerClickTest {

    private val app = EditorTestApp()
    private lateinit var tree: Tree<ExplorerElement>
    // The double-click timeout stretched to a minute: with a double-click handler on the rows, a
    // click would not count before the test gives up, whatever the machine's load
    private val screen = TestScene {
        val platform = LocalViewConfiguration.current
        CompositionLocalProvider(LocalViewConfiguration provides object : ViewConfiguration by platform {
            override val doubleTapTimeoutMillis: Long get() = 60_000
        }) {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    ExplorerContent(app.sharedComponentViewModel.actionBarUiState) { tree = it }
                }
            }
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private fun names(read: () -> List<String>): List<String> {
        var names = emptyList<String>()
        app.ui { names = read() }
        return names
    }

    private fun clickRow(name: String) {
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true }
    }

    @Test
    fun aClickOnARowSelectsItWithoutWaitingForASecondClick() = runBlocking {
        app.folder("Work", "Report" to "one", "Budget" to "two")
        app.waitUntil("the folder is shown") { names { tree.nodes.map { it.name } } == listOf("Work") }
        clickRow("Work")
        app.waitUntil("the notes are shown") { names { tree.nodes.map { it.name } } == listOf("Work", "Report", "Budget") }

        clickRow("Budget")

        app.waitUntil("Budget is selected") { names { tree.selectedNodes.map { it.name } } == listOf("Budget") }
    }
}
