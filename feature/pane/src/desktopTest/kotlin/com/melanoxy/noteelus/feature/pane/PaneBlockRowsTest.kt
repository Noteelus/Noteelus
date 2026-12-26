package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeList
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeListUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaneBlockRowsTest {

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    private fun linkedText(prefix: String, label: String, url: String) = buildAnnotatedString {
        append(prefix)
        val start = length
        append(label)
        addLink(
            LinkAnnotation.Url(
                url = url,
                styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)),
            ),
            start = start,
            end = length,
        )
    }

    @Test
    fun listWithLinksDeactivatesAndForgetsItemsWithoutMeasureCrash() = runBlocking {
        val blocks = PaneBlocks(isTouch = true)
        var listItems by mutableStateOf(
            listOf(
                NoteeListItemUiState(
                    level = 0,
                    number = null,
                    isChecked = null,
                    text = linkedText("First ", "Noteelus", "https://noteelus.github.io"),
                ),
                NoteeListItemUiState(
                    level = 0,
                    number = null,
                    isChecked = null,
                    text = linkedText("Second ", "Docs", "https://noteelus.github.io/guide/"),
                ),
                NoteeListItemUiState(
                    level = 1,
                    number = null,
                    isChecked = null,
                    text = linkedText("Third ", "GitHub", "https://github.com/Noteelus/noteelus.github.io"),
                ),
            ),
        )
        var scrollTarget by mutableStateOf(0)

        TestScene(width = 400, height = 300, density = 1f) {
            NoteeTheme {
                CompositionLocalProvider(
                    LocalPaneBlocks provides blocks,
                    LocalPaneIsTouch provides true,
                ) {
                    val listState = rememberLazyListState()
                    androidx.compose.runtime.LaunchedEffect(scrollTarget) {
                        if (scrollTarget > 0) listState.scrollToItem(scrollTarget)
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    ) {
                        item(key = "list-block") {
                            PaneBlockFrame(
                                key = "list-block",
                                groupId = "root",
                                group = listOf("list-block", "link-paragraph"),
                                index = 0,
                            ) {
                                NoteeList(uiState = NoteeListUiState(items = listItems))
                            }
                        }
                        item(key = "link-paragraph") {
                            PaneBlockFrame(
                                key = "link-paragraph",
                                groupId = "root",
                                group = listOf("list-block", "link-paragraph"),
                                index = 1,
                            ) {
                                NoteeInlineText(
                                    text = linkedText("See ", "changelog", "https://noteelus.github.io/release-notes/"),
                                    style = NoteeStyle(),
                                )
                            }
                        }
                        items(count = 40, key = { "filler-$it" }) { idx ->
                            Box(Modifier.fillMaxWidth().height(80.dp))
                        }
                    }
                }
            }
        }.use { scene ->
            scene.stepFrames(5)

            val rows = blocks.rows["list-block"]
            assertTrue(rows != null, "Expected PaneRows registered for list-block")
            assertEquals(3, rows.rows.size, "Expected all 3 list rows to be measured")
            rows.rows.forEachIndexed { idx, row ->
                assertTrue(
                    row.lineCenter >= row.top && row.lineCenter < row.bottom,
                    "Row $idx lineCenter=${row.lineCenter} must fall in [${row.top}, ${row.bottom})",
                )
            }
            assertEquals(2, rows.rows[1].last, "Nested item 2 should belong to item 1")

            // Direct forgetItem outside measureAndLayout while sibling link items stay attached
            rows.forgetItem(2, null)
            rows.update()

            // Remove the last item while earlier items with links remain attached
            listItems = listItems.dropLast(1)
            scene.stepFrames(5)
            assertEquals(2, blocks.rows["list-block"]?.rows?.size)

            // Scroll the LazyColumn so both the list-with-links and paragraph-with-link deactivate
            scrollTarget = 30
            scene.stepFrames(10)
        }
    }
}
