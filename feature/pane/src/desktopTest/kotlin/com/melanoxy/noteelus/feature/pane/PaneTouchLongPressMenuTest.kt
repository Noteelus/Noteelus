package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardActions
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardPreview
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaneTouchLongPressMenuTest {

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    @Test
    fun fileAttachmentTouchLongPressOpensMenuWithoutOpeningFile() = runBlocking {
        val editInEditor = getString(Res.string.composition_menu_edit_in_editor)
        var openCount = 0
        val file = NoteeAttachedFile(
            alt = "LECTURE.md",
            name = "LECTURE.md",
            path = "/tmp/LECTURE.md",
            hasIgnoredAttributes = false,
            sizeBytes = 1006L,
        )
        val item = CompositionItem.Attachment(
            key = "att-md",
            uiState = NoteeAttachmentUiState(
                kind = NoteeAttachmentKind.File,
                files = listOf(file),
                onOpen = { openCount++ },
            ),
        )

        TestScene(width = 600, height = 400, density = 1f) {
            NoteeTheme {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    val menus = remember { ItemMenuState() }
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        NoteeItemMenu(
                            item = item,
                            onEditInEditor = {},
                            menus = menus,
                            depth = 0,
                        ) {
                            NoteeAttachment(uiState = item.uiState)
                        }
                    }
                }
            }
        }.use { scene ->
            scene.stepFrames(5, 16L)
            val bounds = scene.texts.first { it.first == "LECTURE.md" }.second
            val target = Offset(bounds.center.x, bounds.center.y)

            // Long press opens the context menu and consumes the finger lift so the file is not opened
            scene.touch(listOf(target), isLongPress = true)
            scene.stepFrames(5, 16L)
            assertTrue(
                scene.popupTexts.any { it.first == editInEditor },
                "Expected context menu containing '$editInEditor', got ${scene.popupTexts.map { it.first }}",
            )
            assertEquals(0, openCount, "Long press must not open the attached file")

            // Dismiss menu, then a short tap still opens the file
            scene.clickAt(580f, 380f)
            scene.stepFrames(10, 50L)
            assertTrue(scene.popupTexts.isEmpty(), "Expected context menu to close")

            scene.touch(listOf(target), isLongPress = false)
            scene.stepFrames(5, 16L)
            assertEquals(1, openCount, "Short tap should open the attached file")
        }
    }

    @Test
    fun whiteboardPreviewTouchLongPressOpensMenuWithoutOpeningFullscreen() = runBlocking {
        val editInEditor = getString(Res.string.composition_menu_edit_in_editor)
        var saved = 0
        val item = CompositionItem.Whiteboard(
            key = "wb-1",
            uiState = NoteeWhiteboardUiState(
                itemKey = "wb-1",
                isStandalone = true,
                title = "Board",
                storedFileName = "board.json",
                linkedNoteUuid = null,
                document = WhiteboardDocument(),
                actions = NoteeWhiteboardActions(
                    onSaveDocument = { saved++ },
                    onStoreImage = { _, _ -> null },
                ),
            ),
        )

        TestScene(width = 600, height = 500, density = 1f) {
            NoteeTheme {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    val menus = remember { ItemMenuState() }
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        NoteeItemMenu(
                            item = item,
                            onEditInEditor = {},
                            menus = menus,
                            depth = 0,
                        ) {
                            NoteeWhiteboardPreview(uiState = item.uiState)
                        }
                    }
                }
            }
        }.use { scene ->
            scene.stepFrames(5, 16L)
            val center = Offset(200f, 120f)
            scene.touch(listOf(center), isLongPress = true)
            scene.stepFrames(5, 16L)

            assertTrue(
                scene.popupTexts.any { it.first == editInEditor },
                "Expected context menu on whiteboard preview containing '$editInEditor', got ${scene.popupTexts.map { it.first }}",
            )
            assertEquals(1, scene.popupCount, "Only the context menu popup should open, not the fullscreen dialog")
            assertEquals(0, saved, "Long press must not save/modify whiteboard")
        }
    }
}
