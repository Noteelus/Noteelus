package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.CompositionLocalProvider
import com.melanoxy.noteelus.data.services.AudioWaveform
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_stream_hint
import noteelus.composeapp.generated.resources.note_details_action_download_local
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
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
        val texts = textsOf(1_000, inAnExport = false)
        assertTrue("0:01 / 0:02" in texts)
        assertFalse("0:01" in texts, "playhead should not display a permanent timestamp badge at rest/playing: $texts")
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

    @Test
    fun aSoundAtRestShowsWaveformDurationWhenAvailable() {
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Audio,
            files = listOf(file.copy(sizeBytes = 4_618_237L)),
            waveformOf = {
                AudioWaveform(
                    peaks = FloatArray(160) { 0.5f },
                    rms = FloatArray(160) { 0.3f },
                    durationMillis = 222_000L,
                )
            },
        )
        TestScene(500, 260) {
            NoteeTheme { NoteeAttachment(uiState = uiState) }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val texts = scene.texts.map { it.first }
            assertEquals(1, texts.count { it == "3:42" }, "expected resting duration 3:42 exactly once in $texts")
        }
    }

    @Test
    fun anOnlineOnlyAudioShowsCleanIdleCardWithWaveformAndDownloadAction() = runBlocking {
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.OnlineOnly,
            files = listOf(
                NoteeAttachedFile(
                    alt = "Starting From Zero",
                    name = "track.mp3",
                    path = "",
                    hasIgnoredAttributes = false,
                    sizeBytes = 4_618_237L,
                ),
            ),
            waveformOf = {
                AudioWaveform(
                    peaks = FloatArray(160) { 0.55f },
                    rms = FloatArray(160) { 0.35f },
                    durationMillis = 222_000L,
                )
            },
            onPlayStream = {},
            onDownloadLocal = {},
        )
        val suppressedHint = getString(Res.string.composition_audio_stream_hint)
        val expectedDownloadDesc = getString(Res.string.note_details_action_download_local)
        TestScene(520, 260) {
            NoteeTheme { NoteeAttachment(uiState = uiState) }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val texts = scene.texts.map { it.first }
            assertFalse(suppressedHint in texts, "idle cloud card should not cover waveform with stream hint pill: $texts")
            assertEquals(1, texts.count { it == "3:42" }, "expected duration 3:42 exactly once in $texts")
            assertTrue(expectedDownloadDesc in texts, "expected keep-local pill '$expectedDownloadDesc' in $texts")
            assertTrue(texts.any { "MP3" in it }, "expected MP3 subtitle in $texts")
            assertTrue(scene.boundsOf { node ->
                androidx.compose.ui.semantics.SemanticsProperties.ContentDescription.let { prop ->
                    node.config.contains(prop) && node.config[prop].contains(expectedDownloadDesc)
                }
            } != null, "expected download local button")
        }
    }
}
