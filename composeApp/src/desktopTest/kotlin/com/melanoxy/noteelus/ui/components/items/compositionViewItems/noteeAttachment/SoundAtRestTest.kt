package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.CompositionLocalProvider
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// A sound shows where it is while it is paused, its length once it played to its end, and an export
// draws it at rest whatever was last played
class SoundAtRestTest {

    private val file = NoteeAttachedFile(alt = "a", name = "a.m4a", path = "/tmp/a.m4a", hasIgnoredAttributes = false)

    private fun textsOf(positionMillis: Long, inAnExport: Boolean): List<String> {
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Audio,
            files = listOf(file),
            playback = MutableStateFlow(NoteePlayback(file.path, isPlaying = false, positionMillis = positionMillis, durationMillis = 2_000)),
        )
        return TestScene(400, 200) {
            NoteeTheme {
                if (inAnExport) {
                    CompositionLocalProvider(LocalPictureLoads provides MutableStateFlow(0)) { NoteeAttachment(uiState = uiState) }
                } else {
                    NoteeAttachment(uiState = uiState)
                }
            }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            scene.texts.map { it.first }
        }
    }

    @Test
    fun aPausedSoundShowsWhereItIs() {
        assertTrue("0:01 / 0:02" in textsOf(1_000, inAnExport = false))
    }

    @Test
    fun aSoundPlayedToItsEndShowsItsLength() {
        val texts = textsOf(2_000, inAnExport = false)
        assertTrue("0:02" in texts, "the length is not shown: $texts")
        assertFalse(texts.any { " / " in it }, "the end is shown as a place: $texts")
    }

    @Test
    fun anExportDrawsTheSoundAtRest() {
        val texts = textsOf(1_000, inAnExport = true)
        assertFalse(texts.any { ":0" in it }, "the export shows the last play: $texts")
    }
}
