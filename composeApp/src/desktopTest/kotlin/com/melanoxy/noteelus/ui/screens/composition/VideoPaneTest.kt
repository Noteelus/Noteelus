package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveAttachmentInfo
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_ONLINE_ONLY
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.FakeVideoPlayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Clock
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.ATTACHMENT_NAME_FIELD_TEST_TAG
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteePlayback
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_crop_apply
import noteelus.composeapp.generated.resources.composition_crop_cancel
import noteelus.composeapp.generated.resources.composition_crop_reset
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_menu_choose_preview
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_video_full_window
import noteelus.composeapp.generated.resources.composition_video_mute
import noteelus.composeapp.generated.resources.composition_video_poster_picker
import noteelus.composeapp.generated.resources.composition_video_seek
import noteelus.composeapp.generated.resources.composition_video_unmute
import noteelus.composeapp.generated.resources.composition_video_volume
import noteelus.composeapp.generated.resources.note_details_action_save_copy
import noteelus.composeapp.generated.resources.snackbar_media_export_saved
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// A video in a note (4.14, docs/design/video.md): a player at the video's proportions and at the
// size and side a picture would take, playing one video or sound at a time, with fakes that draw
// one colour for the first picture and another while playing. The scene is 800 pixels wide at
// density 1
class VideoPaneTest {

    private val app = EditorTestApp()
    private val storage get() = app.fileStorageManager.getStoragePath()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    private fun onTheDevice(vararg names: String) {
        names.forEach { app.fileStorageManager.files["$storage/$it"] = byteArrayOf(1) }
    }

    private suspend fun openNote(text: String, inFolder: String = "Folder") {
        val (folder, notes) = app.folder(inFolder, "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private suspend fun attachmentOf(name: String): NoteeAttachmentUiState {
        withTimeoutOrNull(3_000) { while (find(name) == null) delay(10) }
        return checkNotNull(find(name)) { "No attachment of $name in the pane" }
    }

    private fun find(name: String) = app.renderedItems.filterIsInstance<CompositionItem.Attachment>()
        .map { it.uiState }.firstOrNull { state -> state.files.any { it.name == name } }

    private suspend fun waitUntil(what: String, condition: () -> Boolean) {
        withTimeoutOrNull(3_000) { while (!condition()) delay(10) }
        assertTrue(condition(), what)
    }

    private fun withDescription(text: String): (SemanticsNode) -> Boolean =
        { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true }

    private fun withVisibleDescription(text: String): (SemanticsNode) -> Boolean =
        { node -> withDescription(text)(node) && !node.boundsInRoot.isEmpty }

    // The card of the note's only video, drawn on white in a pane of that width, once its first
    // picture shows
    private suspend fun drawn(note: String, name: String, width: Int = 800): BufferedImage {
        onTheDevice(name)
        openNote(note)
        val state = attachmentOf(name)
        return TestScene {
            NoteeTheme {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Column(Modifier.width(width.dp)) { NoteeAttachment(uiState = state) }
                }
            }
        }.use { scene -> frameOnce(scene) { boxOf(it, FIRST) != null } }
    }

    private suspend fun frameOnce(scene: TestScene, isReady: (BufferedImage) -> Boolean): BufferedImage {
        var frame = ImageIO.read(ByteArrayInputStream(scene.png()))
        withTimeoutOrNull(5_000) {
            while (!isReady(frame)) {
                delay(20)
                frame = ImageIO.read(ByteArrayInputStream(scene.png()))
            }
            // A frame more, once the frame is laid out at the video's proportions
            delay(200)
            frame = ImageIO.read(ByteArrayInputStream(scene.png()))
        }
        return frame
    }

    // ---- HOW IT SHOWS ----

    @Test
    fun theFirstPictureShowsAtTheVideoProportionsWithThePictureWidthAndSide() = runBlocking {
        // 1280 by 720, at half the 800 pixels, in the middle: 400 by 225
        val frame = drawn("![Vacances](v.mp4){w=50% align=center}", "v.mp4")
        assertNear(Box(200, 0, 600, 225), boxOf(frame, FIRST))
        assertTrue(app.videoPlayer.posters.single().second >= 400, "read at least as wide as it shows")
    }

    @Test
    fun onAPhoneItIsHalfOfItsPane() = runBlocking {
        val frame = drawn("![Vacances](v.mp4){w=50% align=center}", "v.mp4", width = 400)
        assertNear(Box(100, 0, 300, 112), boxOf(frame, FIRST))
    }

    // A quarter of a phone's pane would leave no room for its buttons and its time: the card keeps
    // the 200 pixels they need, and the time stays on one line
    @Test
    fun onAPhoneASmallVideoKeepsRoomForItsControls() = runBlocking {
        val frame = drawn("![Court](v.mp4){w=25%}", "v.mp4", width = 400)
        assertNear(Box(0, 0, 200, 112), boxOf(frame, FIRST))
    }

    @Test
    fun aPortraitVideoOfAPhoneStandsUp() = runBlocking {
        app.videoPlayer.size = 1080 to 1920
        // A quarter of 800 wide: 200 by 356
        val frame = drawn("![Debout](v.mov){w=25%}", "v.mov")
        assertNear(Box(0, 0, 200, 356), boxOf(frame, FIRST))
    }

    @Test
    fun aCropOrATurnIsIgnoredAndSaysSo() = runBlocking {
        val frame = drawn("![v](v.mp4){rot=90 crop=0,0,50,50}", "v.mp4")
        // Across the pane, whole, not turned
        assertNear(Box(0, 0, 800, 450), boxOf(frame, FIRST))
        assertTrue(attachmentOf("v.mp4").files.single().hasIgnoredAttributes)
    }

    // A video whose first picture the device cannot read still shows, at the proportions of most
    // videos, and still plays
    @Test
    fun aVideoWhoseFirstPictureCannotBeReadStillShowsAndPlays(): Unit = runBlocking {
        app.videoPlayer.posterFails = true
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        val state = attachmentOf("v.mp4")
        TestScene {
            NoteeTheme {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Column(Modifier.width(800.dp)) { NoteeAttachment(uiState = state) }
                }
            }
        }.use { scene ->
            app.settle()
            delay(300)
            val frame = ImageIO.read(ByteArrayInputStream(scene.png()))
            val bar = lightNoteeColors().inverseBar.toArgb() and 0xFFFFFF
            // 16 by 9 across the 800 pixels: 450 high
            assertTrue(isNear(frame.getRGB(10, 10), bar) && isNear(frame.getRGB(790, 440), bar), "the frame shows")
            assertFalse(isNear(frame.getRGB(10, 470), bar), "16 by 9")
            app.ui { state.onPlayOrPause(state.files.single()) }
            waitUntil("v plays") { app.videoPlayer.playing == listOf("$storage/v.mp4") }
            // The pane still draws: what failed did not stop it
            assertNotNull(boxOf(frameOnce(scene) { boxOf(it, PLAYING) != null }, PLAYING), "its pictures show")
        }
    }

    @Test
    fun portraitVideoWithoutPosterRespectsItsRatioOncePlayed(): Unit = runBlocking {
        app.videoPlayer.posterFails = true
        app.videoPlayer.size = 1080 to 1920
        onTheDevice("portrait.mp4")
        openNote("![Debout](portrait.mp4){w=25%}")
        val state = attachmentOf("portrait.mp4")
        TestScene {
            NoteeTheme {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Column(Modifier.width(800.dp)) { NoteeAttachment(uiState = state) }
                }
            }
        }.use { scene ->
            app.settle()
            app.ui { state.onPlayOrPause(state.files.single()) }
            waitUntil("portrait plays") { app.videoPlayer.playing == listOf("$storage/portrait.mp4") }
            val frame = frameOnce(scene) { box ->
                val rect = boxOf(box, PLAYING) ?: return@frameOnce false
                rect.bottom - rect.top > rect.right - rect.left
            }
            val rect = assertNotNull(boxOf(frame, PLAYING))
            // 25% of 800 is 200 wide; 1080x1920 portrait at 200 wide is ~356 tall
            assertNear(Box(0, 0, 200, 356), rect, slack = 6)
        }
    }

    // ---- SEEK, VOLUME & MUTE ----

    @Test
    fun seekSliderNavigatesWhilePlayingPausedAndUnstarted(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            frameOnce(screen) { boxOf(it, FIRST) != null }
            val seekLabel = getString(Res.string.composition_video_seek)
            waitUntil("seek slider shown") { screen.boundsOf(withDescription(seekLabel)) != null }

            // Seeking an unstarted video loads it, seeks, and plays from there
            screen.setProgress(withDescription(seekLabel), 0.4f)
            waitUntil("video loads and seeks to 40% (30s)") {
                val loaded = app.videoPlayer.loaded.singleOrNull()
                loaded != null && loaded.isPlaying && loaded.positionMillis == (loaded.durationMillis * 0.4f).roundToLong()
            }
            waitUntil("timestamp shows 0:30 / 1:15") {
                screen.boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "0:30 / 1:15" } == true } != null
            }

            // Pause, then seek to 80% (1:00) while paused
            screen.clickOn(withDescription(getString(Res.string.composition_audio_pause)))
            waitUntil("paused") { app.videoPlayer.playing.isEmpty() }
            screen.setProgress(withDescription(seekLabel), 0.8f)
            waitUntil("seeked while paused to 1:00") {
                app.videoPlayer.loaded.single().positionMillis == 60_000L &&
                    screen.boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "1:00 / 1:15" } == true } != null
            }
            assertTrue(app.videoPlayer.playing.isEmpty(), "remains paused after seeking while paused")
        }
    }

    @Test
    fun volumeSliderAndMuteButtonControlAudioAndCarryAcrossVideos(): Unit = runBlocking {
        onTheDevice("v.mp4", "w.mp4")
        openNote("![v](v.mp4)\n![w](w.mp4)")
        val v = attachmentOf("v.mp4")
        attachmentOf("w.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val volumeLabel = getString(Res.string.composition_video_volume)
            val muteLabel = getString(Res.string.composition_video_mute)
            val unmuteLabel = getString(Res.string.composition_video_unmute)

            app.ui { v.onPlayOrPause(v.files.single()) }
            waitUntil("v plays") { app.videoPlayer.loaded.size == 1 && app.videoPlayer.playing.size == 1 }
            val firstVideo = app.videoPlayer.loaded[0]

            // Lower volume to 0.35 -> UI keeps linear slider position 0.35, player gets quadratic gain
            waitUntil("volume slider laid out") { screen.boundsOf(withVisibleDescription(volumeLabel)) != null }
            screen.setProgress(withVisibleDescription(volumeLabel), 0.35f)
            waitUntil("volume updated") {
                abs(v.audio.value.effectiveVolume - 0.35f) < 0.01f &&
                    abs(firstVideo.volume - perceptualVolumeGain(0.35f)) < 0.001f &&
                    !firstVideo.isMuted
            }

            // Click mute icon -> mutes and shows unmute label
            waitUntil("mute button laid out") { screen.boundsOf(withVisibleDescription(muteLabel)) != null }
            screen.clickOn(withVisibleDescription(muteLabel))
            waitUntil("muted") { firstVideo.isMuted && screen.boundsOf(withVisibleDescription(unmuteLabel)) != null }

            // Click unmute icon -> restores previous 0.35 slider position and tapered gain
            screen.clickOn(withVisibleDescription(unmuteLabel))
            waitUntil("unmuted with restored volume") {
                !firstVideo.isMuted &&
                    abs(v.audio.value.effectiveVolume - 0.35f) < 0.01f &&
                    abs(firstVideo.volume - perceptualVolumeGain(0.35f)) < 0.001f &&
                    screen.boundsOf(withVisibleDescription(muteLabel)) != null
            }

            // Dragging volume to 0 mutes
            screen.setProgress(withVisibleDescription(volumeLabel), 0f)
            waitUntil("volume 0 mutes") { firstVideo.isMuted && screen.boundsOf(withVisibleDescription(unmuteLabel)) != null }

            // Dragging volume back above 0 unmutes
            screen.setProgress(withVisibleDescription(volumeLabel), 0.6f)
            waitUntil("volume > 0 unmutes") {
                !firstVideo.isMuted &&
                    abs(v.audio.value.effectiveVolume - 0.6f) < 0.01f &&
                    abs(firstVideo.volume - perceptualVolumeGain(0.6f)) < 0.001f &&
                    screen.boundsOf(withVisibleDescription(muteLabel)) != null
            }

            // Mute again and verify next video inherits muted state
            screen.clickOn(withVisibleDescription(muteLabel))
            waitUntil("muted again") { firstVideo.isMuted }
            val w = attachmentOf("w.mp4")
            app.ui { w.onPlayOrPause(w.files.single()) }
            waitUntil("second video loaded and inherits mute + volume") {
                app.videoPlayer.loaded.size == 2 &&
                    app.videoPlayer.loaded[1].isMuted &&
                    abs(app.videoPlayer.loaded[1].volume - perceptualVolumeGain(0.6f)) < 0.001f
            }
        }
    }

    @Test
    fun perceptualVolumeCurveScalesQuadraticallyAndClamps() {
        assertEquals(0f, perceptualVolumeGain(-0.2f))
        assertEquals(0f, perceptualVolumeGain(0f))
        assertEquals(0.25f, perceptualVolumeGain(0.5f))
        assertEquals(1f, perceptualVolumeGain(1f))
        assertEquals(1f, perceptualVolumeGain(1.5f))
        val samples = (0..10).map { perceptualVolumeGain(it / 10f) }
        assertTrue(samples.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun largeViewVideoBarSupportsSeekAndMute(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val poster = assertNotNull(boxOf(frameOnce(screen) { boxOf(it, FIRST) != null }, FIRST))
            // Long press off the central play mark opens the large view
            screen.longPressAt(poster.left + 20f, poster.top + 20f)
            val largeLabel = getString(Res.string.composition_large_view)
            waitUntil("large view open") { screen.boundsOf(withDescription(largeLabel)) != null }

            val seekLabel = getString(Res.string.composition_video_seek)
            val muteLabel = getString(Res.string.composition_video_mute)
            val unmuteLabel = getString(Res.string.composition_video_unmute)

            // Large view is the popup semantics owner (last in allBoundsOf)
            waitUntil("large view seek bar shown") { screen.allBoundsOf(withDescription(seekLabel)).size >= 2 }
            val largeSeekBounds = screen.allBoundsOf(withDescription(seekLabel)).last()
            screen.clickAt(largeSeekBounds.left + largeSeekBounds.width * 0.2f, largeSeekBounds.center.y)
            waitUntil("large view seeked") {
                val loaded = app.videoPlayer.loaded.singleOrNull()
                loaded != null && loaded.positionMillis in 10_000L..20_000L
            }
            // Mute button in large view
            val largeMuteCenter = screen.allBoundsOf(withDescription(muteLabel)).last().center
            screen.clickAt(largeMuteCenter.x, largeMuteCenter.y)
            waitUntil("muted from large view") {
                app.videoPlayer.loaded.single().isMuted && screen.allBoundsOf(withDescription(unmuteLabel)).size >= 2
            }
        }
    }

    @Test
    fun largeViewVideoSupportsKeyboardPlayPauseSeekVolumeAndMute(): Unit = runBlocking {
        onTheDevice("v.mp4", "w.mp4")
        openNote("![Vacances](v.mp4)\n\n![Autre](w.mp4)")
        val v = attachmentOf("v.mp4")
        attachmentOf("w.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val poster = assertNotNull(boxOf(frameOnce(screen) { boxOf(it, FIRST) != null }, FIRST))
            screen.longPressAt(poster.left + 20f, poster.top + 20f)
            val largeLabel = getString(Res.string.composition_large_view)
            waitUntil("large view open") { screen.boundsOf(withDescription(largeLabel)) != null }
            screen.renderFrame()

            // Space plays
            screen.pressKey(Key.Spacebar)
            waitUntil("space plays video") { app.videoPlayer.loaded.singleOrNull()?.isPlaying == true }
            val player = app.videoPlayer.loaded.single()

            // Right arrow seeks forward +5s, twice to ~10s, then Left arrow seeks back -5s
            screen.pressKey(Key.DirectionRight)
            waitUntil("right arrow seeks +5s") { player.positionMillis >= 5_000L }
            screen.pressKey(Key.DirectionRight)
            waitUntil("second right arrow seeks +10s") { player.positionMillis >= 10_000L }
            screen.pressKey(Key.DirectionLeft)
            waitUntil("left arrow seeks back -5s") { player.positionMillis in 4_500L..8_000L }

            // Space pauses
            screen.pressKey(Key.Spacebar)
            waitUntil("space pauses video") { !player.isPlaying }

            // Down/Up arrows adjust volume by 5%
            screen.pressKey(Key.DirectionDown)
            waitUntil("down arrow lowers volume") {
                abs(v.audio.value.effectiveVolume - 0.95f) < 0.01f &&
                    abs(player.volume - perceptualVolumeGain(0.95f)) < 0.001f
            }
            screen.pressKey(Key.DirectionUp)
            waitUntil("up arrow raises volume") {
                abs(v.audio.value.effectiveVolume - 1.0f) < 0.01f &&
                    abs(player.volume - 1.0f) < 0.001f
            }

            // M toggles mute
            screen.pressKey(Key.M)
            waitUntil("M mutes video") { player.isMuted }
            screen.pressKey(Key.M)
            waitUntil("M unmutes video") { !player.isMuted }

            // Shift+Right navigates to the next media entry
            screen.pressKey(Key.DirectionRight, withShift = true)
            waitUntil("shift+right moves to second video") {
                screen.renderFrame()
                screen.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "2 / 2" } == true } != null
            }
        }
    }

    // ---- HOW IT PLAYS ----

    @Test
    fun thePlayMarkPlaysTheVideoInThePaneAndTheButtonPausesIt() = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val first = frameOnce(screen) { boxOf(it, FIRST) != null }
            val poster = assertNotNull(boxOf(first, FIRST), "the first picture shows")
            // The round mark in the middle of the picture
            screen.clickAt((poster.left + poster.right) / 2f, (poster.top + poster.bottom) / 2f)
            waitUntil("v plays") { app.videoPlayer.playing == listOf("$storage/v.mp4") }
            val playing = frameOnce(screen) { boxOf(it, PLAYING) != null }
            assertNear(poster, boxOf(playing, PLAYING), slack = 6)

            app.videoPlayer.loaded.single().positionMillis = 12_000
            waitUntil("The player shows where v is, and its length") {
                screen.boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "0:12 / 1:15" } == true } != null
            }
            screen.clickOn(withDescription(getString(Res.string.composition_audio_pause)))
            waitUntil("The button pauses v") { app.videoPlayer.playing.isEmpty() }
            val play = getString(Res.string.composition_audio_play)
            waitUntil("The button can play it again") { screen.boundsOf(withDescription(play)) != null }
        }
    }

    @Test
    fun oneVideoOrSoundPlaysAtATime() = runBlocking {
        onTheDevice("v.mp4", "w.mov", "a.m4a")
        openNote("![v](v.mp4)\n![w](w.mov)\n![a](a.m4a)")
        val v = attachmentOf("v.mp4")
        val w = attachmentOf("w.mov")
        val a = attachmentOf("a.m4a")
        assertEquals(NoteeAttachmentKind.Video, v.kind)
        assertTrue(v.playsItself)

        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("v plays") { app.videoPlayer.playing == listOf("$storage/v.mp4") }
        assertEquals(app.videoPlayer.loaded.single(), v.playback.value?.video)
        app.ui { w.onPlayOrPause(w.files.single()) }
        waitUntil("w plays, and v was let go") { app.videoPlayer.playing == listOf("$storage/w.mov") && app.videoPlayer.loaded[0].isReleased }
        app.ui { a.onPlayOrPause(a.files.single()) }
        waitUntil("a plays, and w was let go") { app.soundPlayer.playing == listOf("$storage/a.m4a") && app.videoPlayer.loaded[1].isReleased }
        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("v plays again, and a was let go") { app.videoPlayer.playing == listOf("$storage/v.mp4") && app.soundPlayer.loaded.single().isReleased }
    }

    // A second video tapped while the first still opens: the first is let go once it has opened,
    // and only the second plays
    @Test
    fun aVideoThatOpensTooLateIsLetGo() = runBlocking {
        app.videoPlayer.loadMillis = 300
        onTheDevice("v.mp4", "w.mov")
        openNote("![v](v.mp4)\n![w](w.mov)")
        val v = attachmentOf("v.mp4")
        val w = attachmentOf("w.mov")
        app.ui { v.onPlayOrPause(v.files.single()) }
        delay(50)
        app.ui { w.onPlayOrPause(w.files.single()) }
        waitUntil("both opened") { app.videoPlayer.loaded.size == 2 }
        waitUntil("only w plays, and v was let go") {
            app.videoPlayer.playing == listOf("$storage/w.mov") && app.videoPlayer.loaded.single { it.path.endsWith("v.mp4") }.isReleased
        }
    }

    @Test
    fun leavingItsNoteStopsTheVideo() = runBlocking {
        onTheDevice("v.mp4")
        openNote("![v](v.mp4)")
        val v = attachmentOf("v.mp4")
        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("v plays") { app.videoPlayer.playing.isNotEmpty() }

        openNote("another note", inFolder = "Other")
        waitUntil("v is let go, and no player shows it") { app.videoPlayer.loaded.single().isReleased && v.playback.value == null }
    }

    // JavaFX's native code might not load on a computer it was never tried on: that is an Error,
    // and the pane neither goes down nor stops, the video opens in the system's player
    @Test
    fun aPlayerWhoseNativeCodeDoesNotLoadOpensTheVideoOutside() = runBlocking {
        app.videoPlayer.fails = UnsatisfiedLinkError("no jfxmedia in java.library.path")
        onTheDevice("v.mp4")
        openNote("![v](v.mp4)")
        val v = attachmentOf("v.mp4")
        assertEquals(null, v.posterOf(v.files.single(), 800), "no first picture, and no Error")
        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("The system's player opens v") { app.fileOpener.opened.toList() == listOf("$storage/v.mp4") }
    }

    // A video that fails to open once its note is left does not open in the system's player then
    @Test
    fun aVideoThatFailsOnceItsNoteIsLeftDoesNotOpenOutside() = runBlocking {
        app.videoPlayer.loadMillis = 400
        app.videoPlayer.fails = IllegalStateException("The video did not open")
        onTheDevice("v.mp4")
        openNote("![v](v.mp4)")
        val v = attachmentOf("v.mp4")
        app.ui { v.onPlayOrPause(v.files.single()) }
        openNote("another note", inFolder = "Other")
        delay(800)
        assertTrue(app.fileOpener.opened.isEmpty(), "nothing opened: ${app.fileOpener.opened}")
    }

    @Test
    fun aVideoTheAppCannotPlayOpensInTheSystemsPlayer() = runBlocking {
        app.videoPlayer.opensOutside += "webm"
        onTheDevice("w.webm")
        openNote("![w](w.webm)")
        val w = attachmentOf("w.webm")
        assertFalse(w.playsItself)

        app.ui { w.onPlayOrPause(w.files.single()) }
        waitUntil("The system's player opens w") { app.fileOpener.opened.toList() == listOf("$storage/w.webm") }
        assertTrue(app.videoPlayer.loaded.isEmpty())
    }

    @Test
    fun fullWindowStopsTheVideoAndShowsItInTheSystemsPlayer() = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        val v = attachmentOf("v.mp4")
        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("v plays") { app.videoPlayer.playing.isNotEmpty() }
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            screen.clickOn(withDescription(getString(Res.string.composition_video_full_window)))
            waitUntil("The system's player shows v, and the pane's stopped") {
                app.fileOpener.opened.toList() == listOf("$storage/v.mp4") && app.videoPlayer.loaded.single().isReleased
            }
        }
    }

    // ---- THE PLAY MARK ----

    // The round mark over the picture, which plays the video, is drawn while the pointer is over the
    // video's card and only then; a finger keeps it, and an export (below) draws it. The bar under the
    // picture keeps its own play button all the while. The mark is read from the picture's middle: the
    // picture's colour where it is not drawn

    // Whether the mark is drawn at the middle of the picture, once its fade is over
    private fun isMarkShown(scene: TestScene, centre: Offset, picture: Int = FIRST): Boolean {
        repeat(10) { scene.clockMillis += 100; scene.renderFrame() }
        return !isNear(scene.colorAt(centre.x.toInt(), centre.y.toInt()).toArgb() and 0xFFFFFF, picture)
    }

    private fun centreOf(poster: Box) = Offset((poster.left + poster.right) / 2f, (poster.top + poster.bottom) / 2f)

    // The pane of the note's only video, once its first picture shows, and where that picture is
    private suspend fun withThePane(isTouch: Boolean = false, test: suspend (TestScene, Box) -> Unit) {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch) }
        }.use { screen ->
            app.settle()
            val poster = assertNotNull(boxOf(frameOnce(screen) { boxOf(it, FIRST) != null }, FIRST), "the first picture shows")
            test(screen, poster)
        }
    }

    // Nobody points at it: no mark, and the bar's button to play. The pointer comes over the picture:
    // the mark. Over the bar under it, still over the video: the mark. Out of the card: no mark
    private suspend fun assertTheMarkFollowsThePointer(screen: TestScene, poster: Box) {
        val centre = centreOf(poster)
        val play = getString(Res.string.composition_audio_play)
        assertFalse(isMarkShown(screen, centre), "no pointer, no mark")
        val bar = assertNotNull(screen.boundsOf(withDescription(play)), "the bar's play button is there without the mark")
        screen.hoverAt(centre.x, centre.y)
        assertTrue(isMarkShown(screen, centre), "the pointer is over the picture")
        screen.hoverAt(centre.x, 580f)
        assertFalse(isMarkShown(screen, centre), "the pointer left the card")
        assertNotNull(screen.boundsOf(withDescription(play)), "the bar's play button stays")
        screen.hoverAt(bar.center.x, bar.center.y)
        assertTrue(isMarkShown(screen, centre), "the pointer is over the bar, under the picture")
        screen.hoverAt(centre.x, 580f)
        assertFalse(isMarkShown(screen, centre), "the pointer left the card again")
    }

    @Test
    fun thePlayMarkShowsOnlyWhileThePointerIsOverTheVideo() = runBlocking {
        withThePane { screen, poster -> assertTheMarkFollowsThePointer(screen, poster) }
    }

    // Outside the pane's controls (no menu of the picture to wait for) it is the same
    @Test
    fun thePlayMarkFollowsThePointerWhereThePaneHasNoControlsToo() = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        val state = attachmentOf("v.mp4")
        TestScene {
            NoteeTheme {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    Column(Modifier.width(800.dp)) { NoteeAttachment(uiState = state) }
                }
            }
        }.use { scene ->
            val poster = assertNotNull(boxOf(frameOnce(scene) { boxOf(it, FIRST) != null }, FIRST), "the first picture shows")
            assertTheMarkFollowsThePointer(scene, poster)
        }
    }

    // A click on the mark plays the video as it did, the mark goes while it plays, and comes back
    // over its picture when it is paused with the pointer still there
    @Test
    fun aClickOnThePlayMarkStillPlaysAndItGoesWhileTheVideoPlays() = runBlocking {
        withThePane { screen, poster ->
            val centre = centreOf(poster)
            screen.hoverAt(centre.x, centre.y)
            assertTrue(isMarkShown(screen, centre), "the pointer is over the picture")
            screen.clickAt(centre.x, centre.y)
            waitUntil("v plays") { app.videoPlayer.playing == listOf("$storage/v.mp4") }
            frameOnce(screen) { boxOf(it, PLAYING) != null }
            assertFalse(isMarkShown(screen, centre, PLAYING), "no mark over a video that plays")
            screen.clickOn(withDescription(getString(Res.string.composition_audio_pause)))
            waitUntil("v is paused") { app.videoPlayer.playing.isEmpty() }
            assertTrue(isMarkShown(screen, centre, PLAYING), "paused with the pointer over it, the mark is back")
            screen.hoverAt(centre.x, 580f)
            assertFalse(isMarkShown(screen, centre, PLAYING), "and goes with the pointer")
        }
    }

    // With a finger there is no pointer to wait for: the mark stays, to tell where to tap
    @Test
    fun withAFingerThePlayMarkStaysAsItWas() = runBlocking {
        withThePane(isTouch = true) { screen, poster ->
            assertTrue(isMarkShown(screen, centreOf(poster)), "no pointer, and the mark shows")
        }
    }

    // A touch on a computer's screen, whose pane is a pointer's: the mark shows after it, until the
    // mouse comes over the video and leaves it
    @Test
    fun aTouchOnTheDesktopShowsThePlayMarkUntilTheMouseComesAndGoes() = runBlocking {
        withThePane { screen, poster ->
            val centre = centreOf(poster)
            assertFalse(isMarkShown(screen, centre), "no pointer, no mark")
            val finger = Offset(poster.left + 20f, centre.y)
            screen.touch(listOf(finger, finger))
            // A finger's tap on a pointer's pane opens nothing; only a long press opens it large
            val large = getString(Res.string.composition_large_view)
            Thread.sleep(700)
            screen.renderFrame()
            assertEquals(null, screen.boundsOf(withDescription(large)), "a tap opens nothing")
            assertTrue(isMarkShown(screen, centre), "a finger touched it")
            screen.hoverAt(centre.x, centre.y)
            assertTrue(isMarkShown(screen, centre), "the mouse comes over it")
            screen.hoverAt(centre.x, 580f)
            assertFalse(isMarkShown(screen, centre), "the mouse left, and no finger is there")
        }
    }

    // Not drawn, the mark is still there for a click and for the keyboard, and drawn when the
    // keyboard has it
    @Test
    fun aPlayMarkNotDrawnIsStillThereAndTheKeyboardShowsIt() = runBlocking {
        withThePane { screen, poster ->
            val centre = centreOf(poster)
            assertFalse(isMarkShown(screen, centre), "no pointer, no mark")
            val isMark = { node: SemanticsNode ->
                SemanticsActions.OnClick in node.config && node.boundsInRoot.contains(centre) && node.boundsInRoot.width < 60f
            }
            val mark = assertNotNull(screen.allBoundsOf(isMark).firstOrNull(), "the mark is not in the tree")
            assertEquals(52f, mark.width, 1f)
            screen.requestFocus(isMark)
            assertTrue(isMarkShown(screen, centre), "the keyboard has the mark, and it shows")
        }
    }

    // ---- IN AN EXPORT ----

    // The image of the note draws the first picture with its play mark and its caption, once the
    // picture is read, however long that takes; the PDF draws it too
    @Test
    fun theExportDrawsTheFirstPictureWithAPlayMarkAndItsCaption(): Unit = runBlocking {
        app.videoPlayer.posterMillis = 1_500
        onTheDevice("v.mp4")
        openNote("Un film\n\n![Vacances](v.mp4){w=50%}")
        TestScene {
            NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf, app.compositionViewModel::exportItemsOf)
        }.use {
            app.fileSaver.files.clear()
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsImage) }
            app.waitUntil("the export preview opens") { app.sharedComponentViewModel.exportPreviewStateFlow.value != null }
            app.ui { app.sharedComponentViewModel.confirmNoteExport() }
            app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
            val image = ImageIO.read(ByteArrayInputStream(app.fileSaver.files.single().bytes))
            // Half of the 736 pixels of the note's content: 368 by 207
            val first = assertNotNull(boxOf(image, FIRST), "the first picture is drawn")
            assertNear(Box(32, first.top, 400, first.top + 207), first)
            // The play mark in its middle is not the picture's colour
            assertFalse(isNear(image.getRGB((first.left + first.right) / 2, (first.top + first.bottom) / 2), FIRST))
            val caption = (first.bottom until first.bottom + 40).sumOf { y -> (32 until 400).count { x -> isInk(image.getRGB(x, y)) } }
            assertTrue(caption > 20, "the caption under it")

            val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
            val pdf = checkNotNull(capture.pdf) { "the PDF fell back to pictures of its pages" }
            val text = String(pdf, Charsets.ISO_8859_1)
            assertTrue("/Subtype /Image" in text && "/Subtype /Type3" in text, "the PDF draws the first picture, and its text as text")
        }
    }

    // A video playing in the pane is still its first picture and play mark in the export, which
    // never takes the pane's player: on Android a second view of it would take its pictures away
    @Test
    fun theExportOfANoteWhoseVideoPlaysDrawsItsFirstPicture(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("Un film\n\n![Vacances](v.mp4){w=50%}")
        val v = attachmentOf("v.mp4")
        app.ui { v.onPlayOrPause(v.files.single()) }
        waitUntil("v plays") { app.videoPlayer.playing.isNotEmpty() }
        TestScene {
            NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf, app.compositionViewModel::exportItemsOf)
        }.use {
            app.fileSaver.files.clear()
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsImage) }
            app.waitUntil("the export preview opens") { app.sharedComponentViewModel.exportPreviewStateFlow.value != null }
            app.ui { app.sharedComponentViewModel.confirmNoteExport() }
            app.waitUntil("a file is given to the save dialog") { app.fileSaver.files.isNotEmpty() }
            val image = ImageIO.read(ByteArrayInputStream(app.fileSaver.files.single().bytes))
            assertEquals(null, boxOf(image, PLAYING), "not the pictures of the pane's player")
            val first = assertNotNull(boxOf(image, FIRST), "the first picture is drawn")
            assertFalse(isNear(image.getRGB((first.left + first.right) / 2, (first.top + first.bottom) / 2), FIRST), "with its play mark")
            assertEquals(listOf("$storage/v.mp4"), app.videoPlayer.playing, "and the pane's video plays on")
        }
    }

    // ---- COLOURS ----

    private data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun boxOf(image: BufferedImage, colour: Int, area: Box = Box(0, 0, image.width, image.height)): Box? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in area.top until minOf(area.bottom, image.height)) for (x in area.left until minOf(area.right, image.width)) {
            if (isNear(image.getRGB(x, y), colour)) {
                left = minOf(left, x); top = minOf(top, y); right = maxOf(right, x + 1); bottom = maxOf(bottom, y + 1)
            }
        }
        return if (right < 0) null else Box(left, top, right, bottom)
    }

    private fun isInk(pixel: Int) = (0..16 step 8).all { (pixel shr it and 0xFF) < 120 }

    private fun isNear(pixel: Int, colour: Int) = (0..16 step 8).all { abs((pixel shr it and 0xFF) - (colour shr it and 0xFF)) < 40 }

    private fun assertNear(expected: Box, actual: Box?, slack: Int = 4) {
        assertNotNull(actual, "nothing of that colour, $expected expected")
        val off = listOf(expected.left - actual.left, expected.top - actual.top, expected.right - actual.right, expected.bottom - actual.bottom)
        assertTrue(off.all { abs(it) <= slack }, "$actual, $expected expected")
    }

    private fun withText(text: String): (SemanticsNode) -> Boolean =
        { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    // ---- PREVIEW FRAME PICKER ----

    @Test
    fun posterAttributeRequestsAndDisplaysCustomFrame(): Unit = runBlocking {
        val frame = drawn("![Vacances](v.mp4){poster=12.5s}", "v.mp4")
        assertTrue(app.videoPlayer.posterTimes.any { it.third == 12_500L })
        assertNotNull(boxOf(frame, CUSTOM), "custom poster frame colour should be drawn")
        assertEquals(null, boxOf(frame, FIRST), "default frame 0 should not be drawn")
    }

    @Test
    fun choosingPreviewWritesPosterUpdatesDisplayAndSupportsUndo(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val pickerLabel = getString(Res.string.composition_video_poster_picker)
        val applyLabel = getString(Res.string.composition_crop_apply)
        val seekLabel = getString(Res.string.composition_video_seek)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val initial = frameOnce(screen) { boxOf(it, FIRST) != null }
            val posterBox = assertNotNull(boxOf(initial, FIRST))

            screen.hoverAt(posterBox.left + 80f, posterBox.top + 80f)
            screen.clockMillis += 1_000
            screen.renderFrame()
            waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
            screen.clickOn(withVisibleDescription(optionsLabel))
            screen.renderFrame()
            waitUntil("choose preview entry shows") { screen.boundsOf(withText(chooseLabel)) != null }
            screen.clickOn(withText(chooseLabel))
            waitUntil("picker opens with duration") {
                screen.boundsOf(withDescription(pickerLabel)) != null &&
                    screen.boundsOf(withText("0:00.0 / 1:15")) != null
            }

            screen.setProgress(withDescription(seekLabel), 0.4f)
            waitUntil("scrubbed to 30s") {
                app.videoPlayer.posterTimes.any { it.third == 30_000L } &&
                    screen.boundsOf(withText("0:30.0 / 1:15")) != null
            }
            screen.clickOn(withText(applyLabel))
            app.waitForEditorText("![Vacances](v.mp4){poster=30s}")
            waitUntil("picker closed") { screen.boundsOf(withDescription(pickerLabel)) == null }
            val chosen = frameOnce(screen) { boxOf(it, CUSTOM) != null }
            assertNotNull(boxOf(chosen, CUSTOM), "chosen frame colour should appear in pane")

            // Undo restores frame 0 even when a cached poster exists on disk
            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }
            app.waitForEditorText("![Vacances](v.mp4)")
            val undone = frameOnce(screen) { boxOf(it, FIRST) != null }
            assertNotNull(boxOf(undone, FIRST), "undo should restore frame 0")
        }
    }

    @Test
    fun cancellingOrPressingEscapeInPosterPickerWritesNothing(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val pickerLabel = getString(Res.string.composition_video_poster_picker)
        val cancelLabel = getString(Res.string.composition_crop_cancel)
        val seekLabel = getString(Res.string.composition_video_seek)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val initial = frameOnce(screen) { boxOf(it, FIRST) != null }
            val posterBox = assertNotNull(boxOf(initial, FIRST))

            suspend fun openPicker() {
                screen.hoverAt(posterBox.left + 80f, posterBox.top + 80f)
                screen.clockMillis += 1_000
                screen.renderFrame()
                waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
                screen.clickOn(withVisibleDescription(optionsLabel))
                screen.renderFrame()
                waitUntil("choose preview entry shows") { screen.boundsOf(withText(chooseLabel)) != null }
                screen.clickOn(withText(chooseLabel))
                waitUntil("picker opens") { screen.boundsOf(withDescription(pickerLabel)) != null }
            }

            openPicker()
            screen.setProgress(withDescription(seekLabel), 0.2f)
            screen.renderFrame()
            screen.clickOn(withText(cancelLabel))
            waitUntil("picker closed on cancel") { screen.boundsOf(withDescription(pickerLabel)) == null }
            app.waitForEditorText("![Vacances](v.mp4)")

            openPicker()
            screen.pressKey(Key.Escape)
            waitUntil("picker closed on Escape") { screen.boundsOf(withDescription(pickerLabel)) == null }
            app.waitForEditorText("![Vacances](v.mp4)")
        }
    }

    @Test
    fun resetInPosterPickerRemovesPosterButKeepsSizeAndAlign(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4){w=50% align=center poster=12.5s}")
        attachmentOf("v.mp4")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val pickerLabel = getString(Res.string.composition_video_poster_picker)
        val resetLabel = getString(Res.string.composition_crop_reset)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val initial = frameOnce(screen) { boxOf(it, CUSTOM) != null }
            val posterBox = assertNotNull(boxOf(initial, CUSTOM))

            screen.hoverAt(posterBox.left + 80f, posterBox.top + 80f)
            screen.clockMillis += 1_000
            screen.renderFrame()
            waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
            screen.clickOn(withVisibleDescription(optionsLabel))
            screen.renderFrame()
            waitUntil("choose preview entry shows") { screen.boundsOf(withText(chooseLabel)) != null }
            screen.clickOn(withText(chooseLabel))
            waitUntil("picker opens") { screen.boundsOf(withDescription(pickerLabel)) != null }

            screen.clickOn(withText(resetLabel))
            app.waitForEditorText("![Vacances](v.mp4){w=50% align=center}")
            waitUntil("picker closed after reset") { screen.boundsOf(withDescription(pickerLabel)) == null }
            val restored = frameOnce(screen) { boxOf(it, FIRST) != null }
            assertNotNull(boxOf(restored, FIRST), "reset should restore frame 0")
        }
    }

    @Test
    fun openingPickerFromPausedVideoStartsAtCurrentPositionAndStopsPlayback(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Vacances](v.mp4)")
        val state = attachmentOf("v.mp4")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val pickerLabel = getString(Res.string.composition_video_poster_picker)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            frameOnce(screen) { boxOf(it, FIRST) != null }
            app.ui { state.onPlayOrPause(state.files.single()) }
            waitUntil("v plays") { app.videoPlayer.playing == listOf("$storage/v.mp4") }
            val playing = frameOnce(screen) { boxOf(it, PLAYING) != null }
            val videoBox = assertNotNull(boxOf(playing, PLAYING))
            app.videoPlayer.loaded.single().positionMillis = 30_000L
            screen.clickOn(withDescription(getString(Res.string.composition_audio_pause)))
            waitUntil("v paused") { app.videoPlayer.playing.isEmpty() }

            screen.hoverAt(videoBox.left + 80f, videoBox.top + 80f)
            screen.clockMillis += 1_000
            screen.renderFrame()
            waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
            screen.clickOn(withVisibleDescription(optionsLabel))
            screen.renderFrame()
            waitUntil("choose preview entry shows") { screen.boundsOf(withText(chooseLabel)) != null }
            screen.clickOn(withText(chooseLabel))
            waitUntil("picker opens at paused position") {
                screen.boundsOf(withDescription(pickerLabel)) != null &&
                    screen.boundsOf(withText("0:30.0 / 1:15")) != null
            }
            assertTrue(app.videoPlayer.loaded.single().isReleased, "playback should stop when picker opens")
        }
    }

    @Test
    fun unplayableVideoDoesNotShowChoosePreviewInMenu(): Unit = runBlocking {
        app.videoPlayer.opensOutside += "webm"
        onTheDevice("clip.webm")
        openNote("![Clip](clip.webm)")
        attachmentOf("clip.webm")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val alignLabel = getString(Res.string.composition_table_column_align)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            screen.renderFrame()
            screen.hoverAt(200f, 120f)
            screen.clockMillis += 1_000
            screen.renderFrame()
            waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
            screen.clickOn(withVisibleDescription(optionsLabel))
            screen.renderFrame()
            waitUntil("align entry shows") { screen.boundsOf(withText(alignLabel)) != null }
            assertEquals(null, screen.boundsOf(withText(chooseLabel)), "outside-played video must not show Choose preview")
        }
    }

    @Test
    fun onlineOnlyDriveVideoCanChoosePreviewViaReusableStreamAndPersistPoster(): Unit = runBlocking {
        app.close()
        val streamOpens = AtomicInteger()
        val streamCloses = AtomicInteger()
        val videoName = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
        val driveSync = object : DriveSync {
            override val state = MutableStateFlow<DriveSyncState>(DriveSyncState.Synced(Clock.System.now()))
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val remoteAttachments = MutableStateFlow(mapOf(videoName to DriveAttachmentInfo(videoName, 12_000_000L)))
            override val tempTransfers = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val localMediaVersion = MutableStateFlow(0L)
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
            override suspend fun openVideoStream(storedName: String, sealedContainerUuid: String?): RandomAccessByteSource? {
                if (storedName != videoName) return null
                streamOpens.incrementAndGet()
                return object : RandomAccessByteSource {
                    override val size: Long = 1024L
                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = 0
                    override fun close() {
                        streamCloses.incrementAndGet()
                    }
                }
            }
        }
        val driveApp = EditorTestApp(driveSync = driveSync)
        try {
            val folderId = driveApp.folderDao.upsert(FolderEntity(name = "Drive"))
            val noteId = driveApp.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Online",
                    content = "![Drive]($videoName)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            val folder = driveApp.liveFolders().single { it.id == folderId }
            val note = driveApp.liveNotes().single { it.id == noteId }
            driveApp.ui { driveApp.clickNote(folder, note) }
            driveApp.waitForEditorText("![Drive]($videoName)")
            driveApp.waitUntil("online video rendered") {
                driveApp.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                    .any { it.uiState.kind == NoteeAttachmentKind.OnlineOnly && it.uiState.files.any { f -> f.name == videoName } }
            }

            val optionsLabel = getString(Res.string.composition_picture_options)
            val chooseLabel = getString(Res.string.composition_menu_choose_preview)
            val pickerLabel = getString(Res.string.composition_video_poster_picker)
            val applyLabel = getString(Res.string.composition_crop_apply)
            val resetLabel = getString(Res.string.composition_crop_reset)
            val seekLabel = getString(Res.string.composition_video_seek)

            TestScene {
                NoteeTheme { CompositionScreen(compositionUiState = driveApp.compositionViewModel.compositionUiState) }
            }.use { screen ->
                driveApp.settle()
                screen.renderFrame()
                screen.hoverAt(240f, 160f)
                screen.clockMillis += 1_000
                screen.renderFrame()
                driveApp.waitUntil("options button shows on online video") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
                screen.clickOn(withVisibleDescription(optionsLabel))
                screen.renderFrame()
                driveApp.waitUntil("choose preview shows") { screen.boundsOf(withText(chooseLabel)) != null }
                screen.clickOn(withText(chooseLabel))
                driveApp.waitUntil("picker opens with duration") {
                    screen.boundsOf(withDescription(pickerLabel)) != null &&
                        screen.boundsOf(withText("0:00.0 / 1:15")) != null
                }

                screen.setProgress(withDescription(seekLabel), 0.4f)
                driveApp.waitUntil("scrubbed to 30s over stream") {
                    driveApp.videoPlayer.posterTimes.any { it.first == "stream:$videoName" && it.third == 30_000L } &&
                        screen.boundsOf(withText("0:30.0 / 1:15")) != null
                }
                screen.clickOn(withText(applyLabel))
                driveApp.waitForEditorText("![Drive]($videoName){poster=30s}")
                driveApp.waitUntil("picker closed and stream closed") {
                    screen.boundsOf(withDescription(pickerLabel)) == null && streamCloses.get() == 1
                }
                assertEquals(1, streamOpens.get(), "picker should reuse a single Range stream across initial frame, thumbnails, and scrub")
                driveApp.waitUntil("poster saved to local video-posters cache") {
                    driveApp.fileStorageManager.posterFileExists(videoName)
                }
                val chosen = frameOnce(screen) { boxOf(it, CUSTOM) != null }
                assertNotNull(boxOf(chosen, CUSTOM), "chosen frame colour should appear on online card")

                // Reset restores frame 0
                screen.hoverAt(240f, 160f)
                screen.clockMillis += 1_000
                screen.renderFrame()
                driveApp.waitUntil("options button shows again") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
                screen.clickOn(withVisibleDescription(optionsLabel))
                screen.renderFrame()
                driveApp.waitUntil("choose preview shows again") { screen.boundsOf(withText(chooseLabel)) != null }
                screen.clickOn(withText(chooseLabel))
                driveApp.waitUntil("picker opens for reset") {
                    screen.boundsOf(withDescription(pickerLabel)) != null &&
                        screen.boundsOf(withText("0:30.0 / 1:15")) != null
                }
                screen.clickOn(withText(resetLabel))
                driveApp.waitForEditorText("![Drive]($videoName)")
                val restored = frameOnce(screen) { boxOf(it, FIRST) != null }
                assertNotNull(boxOf(restored, FIRST), "reset should restore frame 0 on online card")
            }
        } finally {
            driveApp.close()
        }
    }

    @Test
    fun onlineOnlyEncryptedDriveVideoReplacesSealedPosterOnDrive(): Unit = runBlocking {
        app.close()
        val uploadedPosters = CopyOnWriteArrayList<Triple<String, String, Boolean>>()
        val videoName = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4"
        val driveSync = object : DriveSync {
            override val state = MutableStateFlow<DriveSyncState>(DriveSyncState.Synced(Clock.System.now()))
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val remoteAttachments = MutableStateFlow(mapOf(videoName to DriveAttachmentInfo(videoName, 8_000_000L)))
            override val tempTransfers = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val localMediaVersion = MutableStateFlow(0L)
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
            override suspend fun openVideoStream(storedName: String, sealedContainerUuid: String?): RandomAccessByteSource? {
                if (storedName != videoName || sealedContainerUuid == null) return null
                return object : RandomAccessByteSource {
                    override val size: Long = 1024L
                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = 0
                    override fun close() {}
                }
            }
            override suspend fun uploadSealedVideoPoster(containerUuid: String, storedName: String, replace: Boolean) {
                uploadedPosters += Triple(containerUuid, storedName, replace)
            }
        }
        val vaultApp = EditorTestApp(driveSync = driveSync, withVault = true)
        try {
            val coffre = vaultApp.noteRepository.createContainer("Coffre", ContainerColor.Violet)
            val containerFolder = vaultApp.noteRepository.createFolder(FolderEntity(name = "Dedans", containerId = coffre))
            val folder = vaultApp.liveFolders().single { it.id == containerFolder }
            val noteId = vaultApp.noteDao.insertLast(
                NoteEntity(
                    folderId = containerFolder,
                    title = "Secret",
                    content = "![Secret]($videoName)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            val vault = checkNotNull(vaultApp.vault)
            val pass = charArrayOf('a', 'b', 'c', 'd', '1', '2', '3', '4')
            vault.encrypt(coffre, pass)
            vault.unlock(coffre, pass)
            val containerUuid = checkNotNull(vault.containerOf(NotePlace.Container(coffre))?.uuid)
            // Seed an initial sealed poster so replacing it triggers replace = true
            vault.saveSealedPoster(containerUuid, videoName, byteArrayOf(1, 2, 3))

            val note = vaultApp.liveNotes().single { it.id == noteId }
            vaultApp.ui { vaultApp.clickNote(folder, note) }
            vaultApp.waitForEditorText("![Secret]($videoName)")
            vaultApp.waitUntil("sealed online video rendered") {
                vaultApp.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                    .any { it.uiState.kind == NoteeAttachmentKind.OnlineOnly && it.uiState.files.any { f -> f.name == videoName } }
            }

            val optionsLabel = getString(Res.string.composition_picture_options)
            val chooseLabel = getString(Res.string.composition_menu_choose_preview)
            val pickerLabel = getString(Res.string.composition_video_poster_picker)
            val applyLabel = getString(Res.string.composition_crop_apply)
            val seekLabel = getString(Res.string.composition_video_seek)

            TestScene {
                NoteeTheme { CompositionScreen(compositionUiState = vaultApp.compositionViewModel.compositionUiState) }
            }.use { screen ->
                vaultApp.settle()
                screen.renderFrame()
                screen.hoverAt(240f, 160f)
                screen.clockMillis += 1_000
                screen.renderFrame()
                vaultApp.waitUntil("options button shows on sealed online video") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
                screen.clickOn(withVisibleDescription(optionsLabel))
                screen.renderFrame()
                vaultApp.waitUntil("choose preview shows") { screen.boundsOf(withText(chooseLabel)) != null }
                screen.clickOn(withText(chooseLabel))
                vaultApp.waitUntil("picker opens with duration") {
                    screen.boundsOf(withDescription(pickerLabel)) != null &&
                        screen.boundsOf(withText("0:00.0 / 1:15")) != null
                }

                screen.setProgress(withDescription(seekLabel), 0.4f)
                vaultApp.waitUntil("scrubbed to 30s") { screen.boundsOf(withText("0:30.0 / 1:15")) != null }
                screen.clickOn(withText(applyLabel))
                vaultApp.waitForEditorText("![Secret]($videoName){poster=30s}")
                vaultApp.waitUntil("sealed poster replaced on Drive") {
                    uploadedPosters.any { it == Triple(containerUuid, videoName, true) }
                }
            }
        } finally {
            vaultApp.close()
        }
    }

    @Test
    fun videoThreeDotsMenuSavesACopyViaFileSaver(): Unit = runBlocking {
        val videoBytes = byteArrayOf(0, 0, 0, 24, 102, 116, 121, 112)
        app.fileStorageManager.files["$storage/v.mp4"] = videoBytes
        openNote("![Vacances](v.mp4)")
        attachmentOf("v.mp4")
        val optionsLabel = getString(Res.string.composition_picture_options)
        val saveCopyLabel = getString(Res.string.note_details_action_save_copy)

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            val initial = frameOnce(screen) { boxOf(it, FIRST) != null }
            val posterBox = assertNotNull(boxOf(initial, FIRST))

            screen.hoverAt(posterBox.left + 80f, posterBox.top + 80f)
            screen.clockMillis += 1_000
            screen.renderFrame()
            waitUntil("options button shows") { screen.boundsOf(withVisibleDescription(optionsLabel)) != null }
            screen.clickOn(withVisibleDescription(optionsLabel))
            screen.renderFrame()
            waitUntil("save copy entry shows") { screen.boundsOf(withText(saveCopyLabel)) != null }
            screen.clickOn(withText(saveCopyLabel))

            waitUntil("video copy saved") { app.fileSaver.files.size == 1 }
            val saved = app.fileSaver.files.single()
            assertEquals("Vacances", saved.baseName)
            assertEquals("mp4", saved.extension)
            assertTrue(saved.bytes.contentEquals(videoBytes))
            val savedSnack = NativeText.ResourceText(Res.string.snackbar_media_export_saved)
            waitUntil("saved snackbar shown") { app.noteeManager.snackbars.toList() == listOf(savedSnack) }
        }
    }

    // ---- INLINE NAME EDITING ----

    private val renameFieldMatcher: (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.TestTag) == ATTACHMENT_NAME_FIELD_TEST_TAG
    }

    private fun TestScene.doubleClickNameAt(x: Float, y: Float) {
        clickAt(x, y)
        Thread.sleep(80)
        clickAt(x, y)
    }

    @Test
    fun doubleClickOnVideoBarNameOpensInlineFieldAndEnterSaves(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Old Video](v.mp4){w=50%}")
        attachmentOf("v.mp4")

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            waitUntil("video name shows") { screen.boundsOf(withText("Old Video")) != null }
            val nameBounds = checkNotNull(screen.boundsOf(withText("Old Video")))

            screen.doubleClickNameAt(nameBounds.center.x, nameBounds.center.y)
            waitUntil("inline rename field opens with full selection") {
                screen.boundsOf(renameFieldMatcher) != null &&
                    screen.focusedFieldSelection == TextRange(0, "Old Video".length)
            }

            screen.typeText("New Video")
            waitUntil("draft updated") { screen.focusedFieldStyledText?.text == "New Video" }
            screen.pressKey(Key.Enter)

            app.waitForEditorText("![New Video](v.mp4){w=50%}")
            waitUntil("bar shows renamed video") {
                screen.boundsOf(renameFieldMatcher) == null &&
                    screen.boundsOf(withText("New Video")) != null
            }
        }
    }

    @Test
    fun doubleClickOnOnlinePlayingVideoBarNameRenamesWithoutStoppingPlayback(): Unit = runBlocking {
        app.close()
        val videoName = "386874_720p.mp4"
        val driveSync = object : DriveSync {
            override val state = MutableStateFlow<DriveSyncState>(DriveSyncState.Synced(Clock.System.now()))
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val remoteAttachments = MutableStateFlow(mapOf(videoName to DriveAttachmentInfo(videoName, 12_000_000L)))
            override val tempTransfers = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
            override val localMediaVersion = MutableStateFlow(0L)
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        val driveApp = EditorTestApp(driveSync = driveSync)
        try {
            val folderId = driveApp.folderDao.upsert(FolderEntity(name = "Drive"))
            val noteId = driveApp.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Online",
                    content = "![386874_720p]($videoName)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            val folder = driveApp.liveFolders().single { it.id == folderId }
            val note = driveApp.liveNotes().single { it.id == noteId }
            driveApp.ui { driveApp.clickNote(folder, note) }
            driveApp.waitForEditorText("![386874_720p]($videoName)")
            driveApp.waitUntil("online video rendered") {
                driveApp.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                    .any { it.uiState.kind == NoteeAttachmentKind.OnlineOnly && it.uiState.files.any { f -> f.name == videoName } }
            }

            val streamVideo = FakeVideoPlayer.FakeVideo("stream:$videoName", 1280, 720).apply {
                isPlaying = true
                positionMillis = 26_000L
            }
            val playbackFlow = MutableStateFlow<NoteePlayback?>(
                NoteePlayback(
                    path = "stream:$videoName",
                    isPlaying = true,
                    positionMillis = 26_000L,
                    durationMillis = 75_000L,
                    video = streamVideo,
                )
            )

            TestScene {
                NoteeTheme {
                    val items by driveApp.compositionViewModel.compositionUiState.compositionItemListStateFlow.collectAsState()
                    val liveState = items.filterIsInstance<CompositionItem.Attachment>()
                        .map { it.uiState }
                        .firstOrNull { state -> state.files.any { it.name == videoName } }
                        ?.copy(playback = playbackFlow)
                    if (liveState != null) {
                        Box(Modifier.width(640.dp)) {
                            NoteeAttachment(uiState = liveState)
                        }
                    }
                }
            }.use { screen ->
                driveApp.settle()
                driveApp.waitUntil("playing bar shows name") { screen.boundsOf(withText("386874_720p")) != null }
                val nameBounds = checkNotNull(screen.boundsOf(withText("386874_720p")))

                screen.doubleClickNameAt(nameBounds.center.x, nameBounds.center.y)
                driveApp.waitUntil("inline rename field opens in playing bar") {
                    screen.boundsOf(renameFieldMatcher) != null &&
                        screen.focusedFieldSelection == TextRange(0, "386874_720p".length)
                }

                screen.typeText("Renamed Stream")
                driveApp.waitUntil("draft updated") { screen.focusedFieldStyledText?.text == "Renamed Stream" }
                screen.pressKey(Key.Enter)

                driveApp.waitForEditorText("![Renamed Stream]($videoName)")
                driveApp.waitUntil("playing bar shows renamed video") {
                    screen.boundsOf(renameFieldMatcher) == null &&
                        screen.boundsOf(withText("Renamed Stream")) != null
                }
                assertTrue(playbackFlow.value?.isPlaying == true && streamVideo.isPlaying, "playback should stay active after rename")
            }
        } finally {
            driveApp.close()
        }
    }

    @Test
    fun doubleClickNameEscapeCancelsAndBlankKeepsPreviousName(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Old Video](v.mp4)")
        attachmentOf("v.mp4")

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            waitUntil("video name shows") { screen.boundsOf(withText("Old Video")) != null }
            val nameBounds = checkNotNull(screen.boundsOf(withText("Old Video")))

            screen.doubleClickNameAt(nameBounds.center.x, nameBounds.center.y)
            waitUntil("inline rename field opens") { screen.boundsOf(renameFieldMatcher) != null }
            screen.typeText("Discarded")
            waitUntil("draft updated") { screen.focusedFieldStyledText?.text == "Discarded" }
            screen.pressKey(Key.Escape)
            waitUntil("inline rename field closes on Escape") { screen.boundsOf(renameFieldMatcher) == null }
            app.settle()
            assertEquals("![Old Video](v.mp4)", app.editorText)

            val boundsAfterEsc = checkNotNull(screen.boundsOf(withText("Old Video")))
            screen.doubleClickNameAt(boundsAfterEsc.center.x, boundsAfterEsc.center.y)
            waitUntil("inline rename field re-opens") {
                screen.boundsOf(renameFieldMatcher) != null &&
                    screen.focusedFieldSelection == TextRange(0, "Old Video".length)
            }
            screen.typeText("   ")
            waitUntil("blank draft typed") { screen.focusedFieldStyledText?.text == "   " }
            screen.pressKey(Key.Enter)
            waitUntil("inline rename field closes on blank Enter") { screen.boundsOf(renameFieldMatcher) == null }
            app.settle()
            assertEquals("![Old Video](v.mp4)", app.editorText)
            assertNotNull(screen.boundsOf(withText("Old Video")))
        }
    }

    @Test
    fun doubleClickOnAudioPlayerNameRenamesEmbed(): Unit = runBlocking {
        onTheDevice("a.m4a")
        openNote("![Old Audio](a.m4a)")
        attachmentOf("a.m4a")

        TestScene {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }.use { screen ->
            app.settle()
            waitUntil("audio name shows") { screen.boundsOf(withText("Old Audio")) != null }
            val nameBounds = checkNotNull(screen.boundsOf(withText("Old Audio")))

            screen.doubleClickNameAt(nameBounds.center.x, nameBounds.center.y)
            waitUntil("inline rename field opens") {
                screen.boundsOf(renameFieldMatcher) != null &&
                    screen.focusedFieldSelection == TextRange(0, "Old Audio".length)
            }
            screen.typeText("New Audio")
            waitUntil("draft updated") { screen.focusedFieldStyledText?.text == "New Audio" }
            screen.pressKey(Key.Enter)

            app.waitForEditorText("![New Audio](a.m4a)")
            waitUntil("audio bar shows renamed caption") {
                screen.boundsOf(renameFieldMatcher) == null &&
                    screen.boundsOf(withText("New Audio")) != null
            }
        }
    }

    @Test
    fun doubleClickOnReadOnlyAttachmentNameDoesNotOpenField(): Unit = runBlocking {
        onTheDevice("v.mp4")
        openNote("![Locked Video](v.mp4)")
        val readOnlyState = attachmentOf("v.mp4").copy(onRenameCaption = null)

        TestScene {
            NoteeTheme {
                Box(Modifier.width(640.dp)) {
                    NoteeAttachment(uiState = readOnlyState)
                }
            }
        }.use { screen ->
            app.settle()
            waitUntil("read-only video name shows") { screen.boundsOf(withText("Locked Video")) != null }
            val nameBounds = checkNotNull(screen.boundsOf(withText("Locked Video")))

            screen.doubleClickNameAt(nameBounds.center.x, nameBounds.center.y)
            app.settle()
            assertEquals(null, screen.boundsOf(renameFieldMatcher), "read-only attachment must not open inline rename field")
        }
    }

    private companion object {
        val FIRST = FakeVideoPlayer.FIRST_PICTURE.toArgb() and 0xFFFFFF
        val CUSTOM = FakeVideoPlayer.CUSTOM_POSTER.toArgb() and 0xFFFFFF
        val PLAYING = FakeVideoPlayer.PLAYING.toArgb() and 0xFFFFFF
    }
}
