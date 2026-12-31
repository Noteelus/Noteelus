package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_cancel
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoteeImportingAttachmentTest {

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    @Test
    fun importingCardShowsCancelButtonAndInvokesCallback() = runBlocking {
        val cancelLabel = getString(Res.string.composition_attachment_cancel)
        var cancelledFile: NoteeAttachedFile? = null
        val file = NoteeAttachedFile(
            alt = "movie",
            name = "~pending-import-1.mkv",
            path = "",
            hasIgnoredAttributes = false,
        )
        val state = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Importing,
            files = listOf(file),
            onCancelImport = { cancelledFile = it },
        )

        TestScene(width = 600, height = 200, density = 1f) {
            NoteeTheme {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    NoteeAttachment(uiState = state)
                }
            }
        }.use { scene ->
            scene.stepFrames(4)
            val bounds = scene.texts.first { it.first == cancelLabel }.second
            scene.clickAt(bounds.center.x, bounds.center.y)
            scene.stepFrames(4)
            assertEquals(file, cancelledFile)
        }
    }

    @Test
    fun importingCardHidesCancelButtonWhenCallbackIsNull() = runBlocking {
        val cancelLabel = getString(Res.string.composition_attachment_cancel)
        val file = NoteeAttachedFile(
            alt = "movie",
            name = "~pending-import-2.mkv",
            path = "",
            hasIgnoredAttributes = false,
        )
        val state = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Importing,
            files = listOf(file),
            onCancelImport = null,
        )

        TestScene(width = 600, height = 200, density = 1f) {
            NoteeTheme {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    NoteeAttachment(uiState = state)
                }
            }
        }.use { scene ->
            scene.stepFrames(4)
            assertTrue(scene.texts.none { it.first == cancelLabel })
        }
    }
}
