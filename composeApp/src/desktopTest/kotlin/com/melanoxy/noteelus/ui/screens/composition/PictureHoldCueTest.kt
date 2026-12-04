package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.ViewConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NOTEE_MOUSE_HOLD_MILLIS
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeEntry
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeView
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeHoldCueProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeHoldMillis
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeLargeEntriesOf
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_frame_tile
import noteelus.composeapp.generated.resources.composition_large_view
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The press held on a picture that opens it large (docs/design/pictures-large.md, « The held
// press »): a mouse's is held 350 ms and opens at its end, the button still down, the release doing
// nothing more; a finger's is the system's long press and opens when it lifts; while it is
// held a cue shows how far along it is, in either of its two looks. The cue shows only a moment
// after the press, so that a click and a double click never show it; it goes at once when the
// press lifts too early or moves, and after the large view has opened
class PictureHoldCueTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-hold").toFile()

    // How far the cue showed, each time it changed: -1 when it went
    private val shown = CopyOnWriteArrayList<Float>()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png" to java.awt.Color(200, 40, 40), "r.png" to java.awt.Color(40, 120, 200)).forEach { (name, colour) ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { color = colour; fillRect(0, 0, 400, 200); dispose() }
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
        noteeHoldCueProbe = { shown += it }
    }

    private val handler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private var scene: TestScene? = null

    private fun scene(width: Int = 800, isTouch: Boolean = false): TestScene = TestScene(width = width) {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch) }
        }
    }.also { scene = it }

    @AfterTest
    fun close() {
        noteeHoldCueProbe = null
        scene?.close()
        app.close()
        folder.deleteRecursively()
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pictures are read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        repeat(3) { app.settle(); scene?.renderFrame(); Thread.sleep(80) }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.isLarge(): Boolean {
        renderFrame()
        return boundsOf(described(LARGE)) != null
    }

    // Frames drawn for so long, as a window draws them
    private fun TestScene.frames(millis: Long) {
        val end = System.nanoTime() + millis * 1_000_000
        while (System.nanoTime() < end) {
            renderFrame()
            Thread.sleep(10)
        }
    }

    private val isShowing get() = shown.lastOrNull()?.let { it >= 0f } == true
    private val noteText get() = session.editorStateFlow.value.textFieldValue.text

    // In the picture at the top of the pane, or the left tile of two
    private val onThePicture = Offset(200f, 120f)

    @Test
    fun aMousesHoldIs350MsAndAFingersTheSystemsLongPress() {
        val system = object : ViewConfiguration {
            override val longPressTimeoutMillis get() = 500L
            override val doubleTapTimeoutMillis get() = 300L
            override val doubleTapMinTimeMillis get() = 40L
            override val touchSlop get() = 8f
        }
        assertEquals(350L, NOTEE_MOUSE_HOLD_MILLIS)
        assertEquals(350L, system.noteeHoldMillis(PointerType.Mouse))
        assertEquals(500L, system.noteeHoldMillis(PointerType.Touch), "a finger's drag of a picture starts on the system's long press: the same moment")
    }

    @Test
    fun theCueShowsWhileAMousesPressIsHeldAndAtItsEndItOpensTheButtonStillDownAndTheReleaseDoesNothing() = runBlocking {
        for (which in listOf("the expand badge")) {
            shown.clear()
            // A small picture over two lines of text: dragged down, its block would go under them
            val note = "![a](q.png){w=33%}\n\nTexte\n\nFin"
            val beside = Offset(30f, 400f)
            val screen = scene()
            openNote(note)
            screen.press(onThePicture)
            screen.frames(20)
            assertTrue(shown.isEmpty(), "$which: no cue in the first moment of a press: $shown")
            app.waitUntil("$which: the cue shows while the press is held") { screen.renderFrame(); isShowing }
            app.waitUntil("$which: the cue is whole at the end of the hold") { screen.renderFrame(); shown.contains(1f) }
            val grew = shown.takeWhile { it >= 0f }
            assertTrue(grew.zipWithNext().all { (before, after) -> after >= before }, "$which: the cue only grows: $shown")
            assertTrue(grew.size > 3, "$which: the cue grows frame after frame: $shown")
            app.waitUntil("$which: it opens at the end of the hold, the button still down") { screen.isLarge() }
            app.waitUntil("$which: the cue goes once the large view is open") { screen.renderFrame(); shown.last() == -1f }
            // The rest of the press is no one's: moved, it drags nothing in the pane; lifted beside
            // the large picture, it is no click there and closes nothing
            screen.moveHeld(onThePicture, beside)
            screen.release(beside)
            screen.frames(500)
            assertTrue(screen.isLarge(), "$which: the release that follows the hold does nothing in the large view")
            // A click there, after it, closes it as ever
            screen.clickAt(beside.x, beside.y)
            app.waitUntil("$which: a click beside the picture closes it") { !screen.isLarge() }
            app.settle()
            assertEquals(note, noteText, "$which: the note is as it was")
            screen.close()
            scene = null
        }
    }

    @Test
    fun aPressThatLiftsTooEarlyOrMovesTakesTheCueAwayAndAClickOrADoubleClickNeverShowsIt() = runBlocking {
        val note = "![a](q.png) ![b](r.png)"
        val screen = scene()
        openNote(note)
        // Lifted before its time: the cue goes at once and nothing opens
        screen.press(onThePicture)
        app.waitUntil("the cue shows") { screen.renderFrame(); isShowing }
        screen.release(onThePicture)
        assertEquals(-1f, shown.last(), "a press that lifts too early takes the cue away at once")
        screen.frames(600)
        assertFalse(screen.isLarge(), "and opens nothing")
        // Moved: a drag moves the picture, the cue goes at once and nothing opens
        shown.clear()
        screen.press(onThePicture)
        app.waitUntil("the cue shows again") { screen.renderFrame(); isShowing }
        val aside = onThePicture + Offset(60f, 0f)
        screen.moveHeld(onThePicture, aside)
        assertEquals(-1f, shown.last(), "a press that moves takes the cue away at once")
        screen.frames(500)
        assertEquals(-1f, shown.last(), "and it does not come back while the drag goes on")
        screen.release(aside)
        screen.frames(300)
        assertFalse(screen.isLarge(), "a drag opens nothing")
        // A click, then a double click, which frames the tile: never a cue
        shown.clear()
        screen.clickAt(onThePicture.x, onThePicture.y)
        screen.frames(300)
        assertTrue(shown.isEmpty(), "a click never shows the cue: $shown")
        screen.doubleClickAt(onThePicture.x, onThePicture.y)
        app.waitUntil("the double click frames the tile") { screen.renderFrame(); screen.boundsOf(described(FRAMED)) != null }
        screen.frames(300)
        assertTrue(shown.isEmpty(), "a double click never shows the cue: $shown")
        // A tile being framed opens nothing: a press held on it shows no cue, and is still the framing's
        screen.press(onThePicture)
        screen.frames(450)
        assertFalse(screen.isLarge(), "a press held on a tile being framed opens nothing")
        screen.release(onThePicture)
        screen.frames(200)
        assertTrue(shown.isEmpty(), "a press held on a tile being framed shows no cue: $shown")
        assertFalse(screen.isLarge())
        assertEquals(note, noteText, "the note is as it was")
    }

    @Test
    fun aFingersDoubleTapOpensLargeWithNoCueAndLongPressOpensMenu() = runBlocking {
        val note = "![a](q.png)"
        val screen = scene(width = 400, isTouch = true)
        openNote(note)
        val at = Offset(100f, 80f)
        // Finger long press shows no hold cue and opens the picture's submenu (not large view)
        screen.touchDown(at, isLongPress = true)
        screen.frames(100)
        assertTrue(shown.isEmpty(), "finger hold shows no large-view cue: $shown")
        assertFalse(screen.isLarge(), "finger hold does not open large view")
        screen.touchUp(at)
        app.waitUntil("finger long press opens picture menu") { screen.renderFrame(); screen.popupCount == 1 }
        assertFalse(screen.isLarge(), "finger long press opens submenu, never large view")
        assertTrue(shown.isEmpty(), "finger long press never shows large-view cue: $shown")
        screen.back()
        app.waitUntil("Back closes menu") { screen.renderFrame(); screen.popupCount == 0 }

        // Finger double-tap opens the large view immediately with no cue and no menu
        screen.touch(listOf(at, at))
        screen.touch(listOf(at, at))
        app.waitUntil("double tap opens large view") { screen.isLarge() }
        assertEquals(1, screen.popupCount, "only large view popup on double tap")
        assertTrue(shown.isEmpty(), "double tap never shows the hold cue: $shown")
        screen.back()
        app.waitUntil("Back closes it") { !screen.isLarge() }
        app.settle()
        assertEquals(note, noteText, "the note is as it was")
    }

    // A finger held then moved drags the picture: no cue, no menu, no large view.
    // A subsequent finger double-tap opens the large view cleanly.
    @Test
    fun aFingerThatMovesAfterItsLongPressOpensNothingAndDoubleTapOpensLarge() = runBlocking {
        val note = "![a](q.png)"
        val screen = scene(width = 400, isTouch = true)
        openNote(note)
        val at = Offset(100f, 80f)
        screen.touchDown(at, isLongPress = true)
        screen.touchMove(at, at + Offset(0f, 40f))
        screen.frames(300)
        screen.touchUp(at + Offset(0f, 40f))
        screen.frames(300)
        assertFalse(screen.isLarge(), "a finger's long press then a move opens no large view")
        assertEquals(0, screen.popupCount, "a finger's long press then a move opens no menu")
        assertTrue(shown.isEmpty(), "finger drag shows no large-view cue: $shown")
        app.settle()
        // Double-tap after drag opens the large view cleanly
        screen.touch(listOf(at, at))
        screen.touch(listOf(at, at))
        app.waitUntil("double tap opens large view after drag") { screen.isLarge() }
        screen.back()
        app.waitUntil("Back closes it") { !screen.isLarge() }
        assertEquals(note, noteText, "the note is as it was")
    }

    @Test
    fun anOnlineOnlyVideoLongPressOpensLargeViewAndStreamsInside() = runBlocking {
        var streamCalls = 0
        val file = NoteeAttachedFile(alt = "Drive clip", name = "clip.mp4", path = "", hasIgnoredAttributes = false)
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.OnlineOnly,
            files = listOf(file),
            onPlayStream = { streamCalls++ },
        )
        val screen = TestScene(width = 600) {
            val viewer = remember { NoteeLargeViewer().apply { update(noteeLargeEntriesOf(listOf("vid" to uiState))) } }
            NoteeTheme {
                CompositionLocalProvider(LocalNoteeLargeViewer provides viewer, LocalPaneIsTouch provides false) {
                    Box(Modifier.fillMaxSize()) {
                        NoteeAttachment(uiState = uiState, itemKey = "vid")
                        if (viewer.isOpen) NoteeLargeView(viewer, isTouch = false)
                    }
                }
            }
        }.also { scene = it }

        val target = Offset(200f, 100f)
        screen.renderFrame()
        // Quick click plays the online-only stream without opening the large view
        screen.clickAt(target.x, target.y)
        app.waitUntil("quick click calls onPlayStream") { streamCalls == 1 }
        assertFalse(screen.isLarge(), "quick click does not open large view")

        // Long press shows the cue and opens the large view without triggering another play call
        shown.clear()
        screen.press(target)
        app.waitUntil("cue shows on online-only video") { screen.renderFrame(); isShowing }
        app.waitUntil("long press opens online-only video large") { screen.isLarge() }
        assertEquals(1, streamCalls, "long press must not trigger onPlayStream")
        screen.release(target)
        app.waitUntil("cue disappears after opening") { screen.renderFrame(); shown.lastOrNull() == -1f }

        // Clicking Play inside the large view streams the online-only video
        val playBounds = screen.boundsOf(described(PLAY))
        assertTrue(playBounds != null, "play button should be visible inside large view")
        screen.clickAt(playBounds.center.x, playBounds.center.y)
        app.waitUntil("play inside large view calls onPlayStream") { streamCalls == 2 }
    }

    @Test
    fun anOnlineOnlyVideoOnTouchOpensLargeOnDoubleTapAndNotOnLongPress() = runBlocking {
        var streamCalls = 0
        val file = NoteeAttachedFile(alt = "Drive clip", name = "clip.mp4", path = "", hasIgnoredAttributes = false)
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.OnlineOnly,
            files = listOf(file),
            onPlayStream = { streamCalls++ },
        )
        val screen = TestScene(width = 400) {
            val viewer = remember { NoteeLargeViewer().apply { update(noteeLargeEntriesOf(listOf("vid" to uiState))) } }
            NoteeTheme {
                CompositionLocalProvider(LocalNoteeLargeViewer provides viewer, LocalPaneIsTouch provides true) {
                    Box(Modifier.fillMaxSize()) {
                        NoteeAttachment(uiState = uiState, itemKey = "vid")
                        if (viewer.isOpen) NoteeLargeView(viewer, isTouch = true)
                    }
                }
            }
        }.also { scene = it }

        val target = Offset(80f, 60f)
        screen.renderFrame()
        // Long press on touch must NOT open large view (reserved for submenu)
        screen.touch(listOf(target, target), isLongPress = true)
        screen.frames(300)
        assertFalse(screen.isLarge(), "touch long press on online-only video does not open large view")
        assertTrue(shown.isEmpty(), "touch long press shows no hold cue: $shown")
        assertEquals(0, streamCalls, "touch long press must not start streaming")

        // Double tap on touch opens large view immediately
        screen.touch(listOf(target, target))
        screen.touch(listOf(target, target))
        app.waitUntil("touch double tap opens online-only video large") { screen.isLarge() }
        assertEquals(0, streamCalls, "opening large via double tap must not double-trigger play")
    }

    @Test
    fun aVideoPlayedInLargeViewLoopsAtEndStaysOpenAndCanReopenAfterEsc() = runBlocking {
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
        val screen = scene()
        openNote("![film](v.mp4)")

        val posterSpot = Offset(140f, 100f)
        screen.press(posterSpot)
        app.waitUntil("cue shows on video") { screen.renderFrame(); isShowing }
        app.waitUntil("long press opens video large") { screen.isLarge() }
        screen.release(posterSpot)
        app.waitUntil("cue disappears") { screen.renderFrame(); shown.lastOrNull() == -1f }

        // Start playback inside the large view
        screen.clickAt(400f, 250f)
        app.waitUntil("video starts playing in large view") {
            app.videoPlayer.loaded.singleOrNull()?.isPlaying == true
        }
        val video = app.videoPlayer.loaded.single()

        // Simulate reaching end of media: stays in large view and auto-loops from 0
        video.seekTo(video.durationMillis)
        video.pause()
        app.waitUntil("video auto-loops from start while staying in large view") {
            screen.renderFrame()
            video.isPlaying && video.positionMillis == 0L
        }
        assertTrue(screen.isLarge(), "large view must stay open when video loops")

        // Closing with Esc pauses the video, and long pressing again reopens the large view
        screen.pressKey(Key.Escape)
        app.waitUntil("Esc closes large view") { !screen.isLarge() }
        app.waitUntil("closed video is paused") { !video.isPlaying }
        app.settle()

        shown.clear()
        screen.press(posterSpot)
        app.waitUntil("cue shows on second long press") { screen.renderFrame(); isShowing }
        app.waitUntil("second long press reopens large view") { screen.isLarge() }
        screen.release(posterSpot)
    }

    @Test
    fun noteeLargeViewerUpdatePreservesOpenEntryWhenItemKeyShifts() {
        val file = NoteeAttachedFile(alt = "clip", name = "clip.mp4", path = "", hasIgnoredAttributes = false)
        val uiState = NoteeAttachmentUiState(kind = NoteeAttachmentKind.OnlineOnly, files = listOf(file))
        val viewer = NoteeLargeViewer()
        viewer.update(listOf(NoteeLargeEntry("item-1", 0, file, NoteeLargeKind.Video, uiState)))
        viewer.open("item-1", 0)
        assertTrue(viewer.isOpen)

        viewer.update(listOf(NoteeLargeEntry("item-2", 0, file, NoteeLargeKind.Video, uiState)))
        assertTrue(viewer.isOpen, "viewer must stay open when itemKey shifts for the same file name")
        assertEquals("item-2", viewer.shownEntry?.itemKey)

        viewer.update(emptyList())
        assertFalse(viewer.isOpen, "viewer must close when the media is removed from the note")
    }

    @Test
    fun onStopAndStopPlaybackSignalImmediatelyStopPlayingVideoWithoutAutoLooping() = runBlocking {
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
        val lifecycleOwner = object : LifecycleOwner {
            private val registry = LifecycleRegistry(this)
            override val lifecycle get() = registry
        }
        app.ui { lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
        val screen = TestScene(width = 800) {
            CompositionLocalProvider(LocalUriHandler provides handler, LocalLifecycleOwner provides lifecycleOwner) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = false) }
            }
        }.also { scene = it }

        openNote("![film](v.mp4)")
        val posterSpot = Offset(140f, 100f)
        screen.press(posterSpot)
        app.waitUntil("long press opens video large") { screen.isLarge() }
        screen.release(posterSpot)

        // Start playback in large view, then verify ON_STOP stops it and does not auto-loop
        screen.clickAt(400f, 250f)
        app.waitUntil("video plays in large view") { app.videoPlayer.loaded.singleOrNull()?.isPlaying == true }
        val firstVideo = app.videoPlayer.loaded.single()
        app.ui { lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
        app.waitUntil("ON_STOP stops playing video") { !firstVideo.isPlaying && firstVideo.isReleased }
        screen.frames(150)
        assertEquals(1, app.videoPlayer.loaded.size, "ON_STOP must not auto-restart playback")

        // Resume, play again, and verify global requestStopPlayback() stops it cleanly too
        app.ui { lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
        screen.clickAt(400f, 250f)
        app.waitUntil("video resumes on click after ON_RESUME") { app.videoPlayer.loaded.size == 2 && app.videoPlayer.loaded[1].isPlaying }
        val secondVideo = app.videoPlayer.loaded[1]
        app.ui { app.noteeManager.requestStopPlayback() }
        app.waitUntil("requestStopPlayback stops video") { !secondVideo.isPlaying && secondVideo.isReleased }
        screen.frames(150)
        assertEquals(2, app.videoPlayer.loaded.size, "requestStopPlayback must not auto-restart playback")
    }

    @Test
    fun pausePlaybackAndSiblingItemKeyShiftDoNotResetLargeViewVideo() = runBlocking {
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
        val screen = TestScene(width = 800) {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = false) }
            }
        }.also { scene = it }

        // Video sits below a missing image in the same paragraph; when that image arrives later,
        // the video's itemKey shifts, yet playback in NoteeLargeView must not reset or stop.
        openNote("![photo](missing.png)\n![film](v.mp4)")
        val videoCenter = screen.findVideoCardCenter()
        screen.press(videoCenter)
        app.waitUntil("long press opens video large") { screen.isLarge() }
        screen.release(videoCenter)

        screen.clickAt(400f, 250f)
        app.waitUntil("video plays in large view") { app.videoPlayer.loaded.singleOrNull()?.isPlaying == true }
        val video = app.videoPlayer.loaded.single()
        video.positionMillis = 4_200L
        screen.frames(100)

        // 1. Switching desktop app focus calls requestPausePlayback() -> pauses WITHOUT releasing or resetting to 0
        app.ui { app.noteeManager.requestPausePlayback() }
        app.waitUntil("requestPausePlayback pauses video without releasing") { !video.isPlaying }
        assertFalse(video.isReleased, "requestPausePlayback must not release or reset video")
        assertEquals(4_200L, video.positionMillis, "requestPausePlayback must preserve playback position")

        // Clicking resumes the very same video player without reloading
        screen.clickAt(400f, 250f)
        app.waitUntil("video resumes on same player") { video.isPlaying }
        assertEquals(1, app.videoPlayer.loaded.size, "resuming after pause must reuse the same video instance")

        // 2. Sibling itemKey shift inside NoteeLargeViewer (e.g. image above merging into gallery)
        // must keep video open, playing, and at the exact same playback position.
        app.fileStorageManager.files["${folder.path}/missing.png"] = app.fileStorageManager.files.getValue("${folder.path}/q.png")
        app.ui {
            val state = session.editorStateFlow.value
            session.edit(state.bufferId) { it.copy(text = "updated\n${it.text}") }
        }
        screen.frames(250)
        assertTrue(screen.isLarge(), "large view must remain open when sibling attachment changes itemKey")
        assertTrue(video.isPlaying, "video must keep playing when sibling itemKey shifts")
        assertFalse(video.isReleased, "video must not be released on sibling itemKey shift")
        assertEquals(1, app.videoPlayer.loaded.size, "sibling itemKey shift must not reload video")
        assertEquals(4_200L, video.positionMillis, "sibling itemKey shift must not reset playback position")
    }

    private fun TestScene.findVideoCardCenter(): Offset {
        renderFrame()
        val playBounds = checkNotNull(boundsOf(described(PLAY))) { "play button not found" }
        return Offset(playBounds.center.x + 80f, (playBounds.top - 60f).coerceAtLeast(20f))
    }

    private val LARGE = words(Res.string.composition_large_view)
    private val FRAMED = words(Res.string.composition_frame_tile)
    private val PLAY = words(Res.string.composition_audio_play)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
