package com.melanoxy.noteelus.feature.editor.items.noteFilesGallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

class NoteFilesGalleryTouchLongPressTest {

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    @Test
    fun touchLongPressOpensContextMenuWithoutSelectingOrOpeningFile() = runBlocking {
        var openCalled = false
        val file = GalleryFile(
            storedName = "lecture.md",
            path = "/tmp/lecture.md",
            kind = GalleryKind.Other,
            name = "LECTURE.md",
            description = null,
            legends = emptyList(),
            size = 1006L,
            noteCount = 1,
            addedAtMillis = 1_700_000_000_000L,
            isSealed = false,
            notes = listOf(GalleryNote(1L, "Notes")),
            isLocal = true,
        )
        val state = NoteFilesGalleryState(
            load = { GallerySide.Library(listOf(file)) },
            legend = MutableStateFlow("All Files"),
        )
        val library = GalleryLibrary(
            onGoToNote = {},
            openNote = GalleryLibrary.OpenNote(null),
            onEmailFiles = { openCalled = true },
        )

        TestScene(width = 800, height = 600, density = 1f) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        NoteFilesGalleryDialog(
                            state = remember { state },
                            onBack = {},
                            onClose = {},
                            onAdd = {},
                            onNewFiles = {},
                            hasAPointer = false,
                            takesKeysAtOnce = true,
                            library = library,
                        )
                    }
                }
            }
        }.use { scene ->
            scene.stepFrames(15, 30L)
            val bounds = scene.texts.first { it.first == "LECTURE.md" }.second
            val target = Offset(bounds.center.x, bounds.center.y)

            scene.touch(listOf(target), isLongPress = true)
            scene.stepFrames(8, 30L)

            assertTrue(
                scene.popupTexts.isNotEmpty(),
                "Expected context menu popup on touch long-press in NoteFilesGallery",
            )
            assertTrue(state.chosen.isEmpty(), "Touch long-press must not select the tile, got ${state.chosen}")
            assertTrue(!openCalled, "Touch long-press must not invoke email/open side actions")
        }
    }
}
