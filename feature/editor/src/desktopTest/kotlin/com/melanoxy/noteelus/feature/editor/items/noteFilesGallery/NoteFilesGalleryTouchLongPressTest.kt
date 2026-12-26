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
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_open
import com.melanoxy.noteelus.core.resources.gallery_library_title
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryKind
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAudioState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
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
        val openLabel = getString(Res.string.composition_attachment_open)
        val titleLabel = getString(Res.string.gallery_library_title)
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
        )
        val media = GalleryMediaActions(
            playback = MutableStateFlow(null),
            audio = MutableStateFlow(NoteeAudioState()),
            playsVideoItself = { false },
            playsSoundItself = { false },
            posterOf = { _, _ -> null },
            waveformOf = { null },
            onPlayOrPause = {},
            onSeek = { _, _ -> },
            onVolumeChange = {},
            onToggleMute = {},
            onToggleLoop = {},
            onPauseIfPlaying = {},
            onFullWindow = {},
            onOpenFile = { openCalled = true },
            onStop = {},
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
                            media = media,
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
                scene.popupTexts.any { it.first == openLabel },
                "Expected context menu popup containing '$openLabel' on touch long-press in NoteFilesGallery, got ${scene.popupTexts.map { it.first }}",
            )
            assertTrue(state.chosen.isEmpty(), "Touch long-press must not select the tile, got ${state.chosen}")
            assertTrue(!openCalled, "Touch long-press must not open the file")

            // Dismiss only the context menu (keeping the gallery dialog open), then verify short tap selects
            val headerCenter = scene.popupTexts.first { it.first == titleLabel }.second.center
            scene.clickAt(headerCenter.x, headerCenter.y)
            scene.stepFrames(10, 50L)
            assertTrue(
                scene.popupTexts.none { it.first == openLabel },
                "Expected context menu to close, got ${scene.popupTexts.map { it.first }}",
            )

            scene.touch(listOf(target), isLongPress = false)
            scene.stepFrames(5, 30L)
            assertTrue(file.storedName in state.chosen, "Short tap should select the tile, got ${state.chosen}")
            assertTrue(!openCalled, "Short tap should select rather than open the file")
        }
    }
}
