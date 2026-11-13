@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.GIF_COLOURS
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.LocalNoteeAnimatesGifs
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeGifFramesHeld
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.writeColourGif
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_menu_crop
import noteelus.composeapp.generated.resources.composition_menu_reset
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_small
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// How long the tests watch a frame that must not change, in real time: the gif sleeps between two
// frames by the clock of the machine, then reads the frames' clock, which the test moves
private const val STILL_MILLIS = 400L

// An animated gif in the rendered pane: a picture as the others whose frames play with the frames'
// clock, here moved by hand, each for its delay; never in an export, off the screen, with Réglages'
// switch off, without the window's focus or under the lock. The gif is written by the test: three
// frames of one colour each, of 100, 200 and 300 ms
class GifPaneTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("gif-pane").toFile()
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }

    // What the gifs did, in order: « opened », « decoded 0 », « shown 0 », « closed »
    private val events = CopyOnWriteArrayList<String>()

    // The window as the gifs see it, with or without the focus
    private var isFocused by mutableStateOf(true)
    // Its size is the scenes': a menu is as high as its window lets it
    private val window = object : WindowInfo {
        override val isWindowFocused get() = isFocused
        override val containerSize get() = IntSize(800, 600)
    }

    init {
        app.fileStorageManager.folder = folder.path
        listOf("anim.gif" to 0, "once.gif" to null).forEach { (name, loops) ->
            val file = File(folder, name)
            writeColourGif(file, loops = loops)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
        // A grey picture, for a mosaic
        val still = File(folder, "q.png")
        ImageIO.write(BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply { color = java.awt.Color(0x808080); fillRect(0, 0, 160, 90); dispose() }
        }, "png", still)
        app.fileStorageManager.files["${folder.path}/q.png"] = still.readBytes()
        noteeGifProbe = object : NoteeGifProbe {
            override fun opened(path: String) {
                everOpened.incrementAndGet()
                events += "opened"
                threads += Thread.currentThread().name
                onOpened?.invoke()
            }
            override fun decoded(path: String, frame: Int) {
                events += "decoded $frame"
                threads += Thread.currentThread().name
                mostHeld = maxOf(mostHeld, noteeGifFramesHeld.get())
            }
            override fun shown(path: String, frame: Int) { events += "shown $frame" }
            override fun closed(path: String) {
                everClosed.incrementAndGet()
                events += "closed"
            }
        }
    }

    // The threads that opened a gif's file or decoded one of its frames
    private val threads = CopyOnWriteArrayList<String>()
    private var mostHeld = 0
    private var onOpened: (() -> Unit)? = null

    // The gifs open now, whatever a test cleared of the events
    private val everOpened = AtomicInteger()
    private val everClosed = AtomicInteger()
    private fun open() = everOpened.get() - everClosed.get()

    // The pane of the scenes, taken away at the end of a test: a scene that closes runs nothing more,
    // so the gifs are seen closed while it still runs
    private var isPaneShown by mutableStateOf(true)

    // A scene of the pane for the test, then the pane left: every gif the test opened is closed,
    // and none holds a frame
    private suspend fun played(isTouch: Boolean = false, test: suspend (TestScene) -> Unit) = pane(isTouch).use { scene ->
        test(scene)
        leave(scene)
    }

    private suspend fun leave(scene: TestScene) {
        isPaneShown = false
        app.waitUntil("every gif is closed with the pane: $events", 5_000) { scene.renderFrame(); open() == 0 }
        assertEquals(0, noteeGifFramesHeld.get(), "frames held once the pane is left")
    }

    @AfterTest
    fun close() {
        noteeGifProbe = null
        app.close()
        folder.deleteRecursively()
    }

    private fun pane(isTouch: Boolean = false) = TestScene {
        CompositionLocalProvider(
            LocalUriHandler provides handler,
            LocalWindowInfo provides window,
            LocalNoteeAnimatesGifs provides app.userPreferencesRepository.animateGifsFlow,
        ) {
            NoteeTheme { if (isPaneShown) CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch) }
        }
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the gif is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private fun frame(scene: TestScene): BufferedImage = ImageIO.read(ByteArrayInputStream(scene.png()))

    private fun isNear(pixel: Int, colour: Int) = (0..16 step 8).all { abs((pixel shr it and 0xFF) - (colour shr it and 0xFF)) < 24 }

    // Where the picture of the first frame is on the scene, once Coil has drawn it
    private suspend fun pictureOn(scene: TestScene): Rect {
        var found: Rect? = null
        app.waitUntil("the first frame is drawn", 5_000) {
            scene.renderFrame()
            found = boxOf(frame(scene), GIF_COLOURS[0])
            found != null
        }
        return requireNotNull(found)
    }

    private fun boxOf(image: BufferedImage, colour: Int): Rect? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in 0 until image.height) for (x in 0 until image.width) if (isNear(image.getRGB(x, y), colour)) {
            left = minOf(left, x); top = minOf(top, y); right = maxOf(right, x); bottom = maxOf(bottom, y)
        }
        return if (right < 0) null else Rect(left.toFloat(), top.toFloat(), right + 1f, bottom + 1f)
    }

    // The index of the gif's colour at that point now, -1 for none of them
    private fun shownAt(scene: TestScene, at: Rect): Int {
        val pixel = scene.colorAt(at.center.x.toInt(), at.center.y.toInt()).toArgb()
        return GIF_COLOURS.indexOfFirst { isNear(pixel, it) }
    }

    // The frames' clock at that time, and the frame there comes within a moment
    private suspend fun becomes(scene: TestScene, at: Rect, clock: Long, expected: Int) {
        scene.clockMillis = clock
        app.waitUntil("frame $expected shows at $clock ms", 3_000) { shownAt(scene, at) == expected }
    }

    // The frames' clock at that time, and the frame there stays what it was a while
    private suspend fun stays(scene: TestScene, at: Rect, clock: Long, expected: Int) {
        scene.clockMillis = clock
        val end = System.currentTimeMillis() + STILL_MILLIS
        while (System.currentTimeMillis() < end) {
            assertEquals(expected, shownAt(scene, at), "the frame at $clock ms")
            delay(20)
        }
    }

    private fun shownFrames() = events.filter { it.startsWith("shown") }.map { it.substringAfter(' ').toInt() }
    private fun decodedFrames() = events.filter { it.startsWith("decoded") }.map { it.substringAfter(' ').toInt() }

    // ---- PLAYING ----

    @Test
    fun theFramesShowInOrderEachForItsDelayOnTheFramesClockAndComposeNothing() = runBlocking {
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            val start = scene.clockMillis
            // From here on every frame is drawn again only
            val composed = AtomicInteger()
            Composer.setTracer(object : CompositionTracer {
                override fun isTraceInProgress() = true
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                    if (info.startsWith("com.melanoxy")) composed.incrementAndGet()
                }
                override fun traceEventEnd() {}
            })
            try {
                stays(scene, at, start + 99, 0)
                becomes(scene, at, start + 100, 1)
                stays(scene, at, start + 299, 1)
                becomes(scene, at, start + 300, 2)
                stays(scene, at, start + 599, 2)
                // It loops for ever, as its file says
                becomes(scene, at, start + 600, 0)
                becomes(scene, at, start + 700, 1)
            } finally {
                Composer.setTracer(object : CompositionTracer {
                    override fun isTraceInProgress() = false
                    override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                    override fun traceEventEnd() {}
                })
            }
            assertEquals(0, composed.get(), "the frames composed something again")
            assertEquals(listOf(0, 1, 2, 0, 1), shownFrames())
            // Each one decoded once, in order, one ahead of the one shown
            assertEquals(listOf(0, 1, 2, 0, 1), decodedFrames().take(5))
            assertTrue(decodedFrames().size <= 6, "frames decoded ahead: ${decodedFrames()}")
            // The file is read and its frames decoded off the thread that draws, which keeps two
            // frames at most: the one shown and the next
            assertTrue(threads.isNotEmpty() && threads.all { it.startsWith("DefaultDispatcher-worker") }, "read or decoded on $threads")
            assertTrue(mostHeld in 1..2, "frames held at once: $mostHeld")
        }
    }

    // A gif without a loop in its file plays once and stays on its last frame; its button plays it
    // again from the start
    @Test
    fun aGifThatPlaysOnceStopsOnItsLastFrameAndItsButtonPlaysItAgain() = runBlocking {
        openNote("![a](once.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            val start = scene.clockMillis
            becomes(scene, at, start + 100, 1)
            becomes(scene, at, start + 300, 2)
            stays(scene, at, start + 1_000, 2)
            assertEquals(listOf(0, 1, 2), shownFrames())

            val play = getString(Res.string.composition_audio_play)
            scene.hoverAt(at.center.x, at.center.y)
            scene.clockMillis += 1_000
            app.waitUntil("the button says it plays") { scene.renderFrame(); scene.boundsOf(described(play)) != null }
            val again = scene.clockMillis
            scene.clickOn(described(play))
            app.waitUntil("it starts again") { shownFrames().size == 4 }
            assertEquals(0, shownFrames().last())
            becomes(scene, at, again + 100, 1)
        }
    }

    // A tile of a mosaic plays as a picture alone does, filling its tile
    @Test
    fun aGifInAMosaicPlaysInItsTile() = runBlocking {
        openNote("![a](anim.gif) ![b](q.png)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            val start = scene.clockMillis
            becomes(scene, at, start + 100, 1)
            becomes(scene, at, start + 300, 2)
        }
    }

    // Rogner shows the whole first frame, still: the gif of the pane is closed, and none is opened
    // until the crop mode ends
    @Test
    fun theCropModeHoldsTheFirstFrame() = runBlocking {
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            scene.hoverAt(at.center.x, at.center.y)
            val options = getString(Res.string.composition_picture_options)
            app.waitUntil("the picture's options show") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(options)) != null }
            scene.clickOn(described(options))
            val crop = getString(Res.string.composition_menu_crop)
            app.waitUntil("the menu is open") { scene.renderFrame(); scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == crop } == true } != null }
            scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == crop } == true }
            app.waitUntil("the pane's gif is closed") { scene.renderFrame(); "closed" in events }
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(1, events.count { it == "opened" }, "a gif opened in the crop mode: $events")
            val whole = assertNotNull(boxOf(frame(scene), GIF_COLOURS[0]), "the first frame shows")
            assertEquals(null, boxOf(frame(scene), GIF_COLOURS[1]))
            assertTrue(whole.width > 100f)
            assertEquals(0, noteeGifFramesHeld.get(), "frames held in the crop mode")
            // Esc leaves the crop mode: the pane's gif is opened again and plays
            events.clear()
            scene.pressKey(Key.Escape)
            app.waitUntil("it plays again", 5_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            assertEquals(1, events.count { it == "opened" })
        }
    }

    // ---- THE BUTTON ----

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    @Test
    fun theButtonShowsUnderThePointerAndPausesAndPlays() = runBlocking {
        val pause = getString(Res.string.composition_audio_pause)
        val play = getString(Res.string.composition_audio_play)
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            // Nothing at rest
            scene.renderFrame()
            assertEquals(null, scene.boundsOf(described(pause)))
            scene.hoverAt(at.center.x, at.center.y)
            app.waitUntil("the button shows") { scene.renderFrame(); scene.boundsOf(described(pause)) != null }
            val button = assertNotNull(scene.boundsOf(described(pause)))
            // At the top left of the picture, inside it
            assertTrue(button.left >= at.left && button.top >= at.top && button.left - at.left < 20 && button.top - at.top < 20, "the button at $button, the picture at $at")

            val start = scene.clockMillis
            becomes(scene, at, start + 100, 1)
            scene.clickOn(described(pause))
            app.waitUntil("the button says it plays") { scene.renderFrame(); scene.boundsOf(described(play)) != null }
            // Paused, the frame holds whatever the clock does
            stays(scene, at, start + 2_000, 1)
            assertEquals(listOf(0, 1), shownFrames())
            scene.clickOn(described(play))
            app.waitUntil("the button says it pauses") { scene.renderFrame(); scene.boundsOf(described(pause)) != null }
            // It goes on from the frame it holds, which shows its whole delay again
            val resumed = scene.clockMillis
            stays(scene, at, resumed + 150, 1)
            becomes(scene, at, resumed + 200, 2)

            // The pointer gone, the button goes
            scene.hoverAt(at.center.x, at.bottom + 40f)
            app.waitUntil("the button goes") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) == null }
        }
    }

    // ---- WHERE IT DOES NOT PLAY ----

    @Test
    fun anExportDrawsTheFirstFrameAndOpensNoGif(): Unit = runBlocking {
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            becomes(scene, at, scene.clockMillis + 150, 1)
            TestScene { NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf) }.use {
                app.fileSaver.files.clear()
                app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ExportCurrentNoteAsImage) }
                app.waitUntil("a file is given to the save dialog", 10_000) { app.fileSaver.files.isNotEmpty() }
                val image = ImageIO.read(ByteArrayInputStream(app.fileSaver.files.single().bytes))
                assertNotNull(boxOf(image, GIF_COLOURS[0]), "the export draws the first frame")
                assertEquals(null, boxOf(image, GIF_COLOURS[1]), "and not the frame the pane shows")
                val pdf = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf = true)
                assertNotNull(boxOf(BufferedImage(pdf.raster.width, pdf.raster.height, BufferedImage.TYPE_INT_ARGB).apply {
                    setRGB(0, 0, pdf.raster.width, pdf.raster.height, pdf.raster.pixels, 0, pdf.raster.width)
                }, GIF_COLOURS[0]), "the PDF draws the first frame too")
            }
            assertEquals(1, events.count { it == "opened" }, "only the pane's gif is opened: $events")
        }
    }

    // A picture drawn for an export, on the screen of a window in front, opens no gif however long
    // the export takes: the picture exported is the first frame, never the one of the moment
    @Test
    fun aPictureDrawnForAnExportOpensNoGif(): Unit = runBlocking {
        TestScene {
            CompositionLocalProvider(LocalWindowInfo provides window, LocalPictureLoads provides MutableStateFlow(0)) {
                NoteeTheme {
                    Box(Modifier.width(320.dp)) { NoteePicture(path = "${folder.path}/anim.gif", look = NoteePictureLook(), fill = false) }
                }
            }
        }.use { scene ->
            app.waitUntil("the first frame is drawn", 5_000) { scene.renderFrame(); boxOf(frame(scene), GIF_COLOURS[0]) != null }
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(emptyList(), events, "a gif in a picture drawn for an export")
            assertNotNull(boxOf(frame(scene), GIF_COLOURS[0]))
        }
    }

    // Composed but out of the window, below a tall column, a gif reads nothing; scrolled in, it plays
    @Test
    fun aGifOffTheScreenReadsNothing() = runBlocking {
        val scroll = androidx.compose.foundation.ScrollState(0)
        TestScene {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        Spacer(Modifier.height(2_000.dp))
                        Box(Modifier.width(320.dp)) {
                            if (isPaneShown) NoteePicture(path = "${folder.path}/anim.gif", look = NoteePictureLook(), fill = false)
                        }
                    }
                }
            }
        }.use { scene ->
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(emptyList(), events, "a gif off the screen")
            app.ui { scroll.dispatchRawDelta(10_000f) }
            app.waitUntil("the gif plays once on the screen") {
                scene.clockMillis += 50
                scene.renderFrame()
                "shown 1" in events
            }
            app.ui { scroll.dispatchRawDelta(-10_000f) }
            // Off the screen again it is closed: its file and its frames are let go
            app.waitUntil("it is closed off the screen") { scene.renderFrame(); "closed" in events }
            assertEquals(0, noteeGifFramesHeld.get(), "frames held off the screen")
            val decodedThen = decodedFrames().size
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(decodedThen, decodedFrames().size, "frames decoded once it left the screen")
            // Back on the screen it is opened again, and plays from its start
            events.clear()
            app.ui { scroll.dispatchRawDelta(10_000f) }
            app.waitUntil("it plays again") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            assertEquals(listOf(0, 1), shownFrames().take(2))
            leave(scene)
        }
    }

    // A gif paused, then scrolled away, is closed as any other: back on the screen it plays, its
    // pause forgotten, or nothing could play it again before its button shows
    @Test
    fun aGifPausedThenScrolledAwayPlaysWhenItComesBack() = runBlocking {
        val pause = getString(Res.string.composition_audio_pause)
        val play = getString(Res.string.composition_audio_play)
        val scroll = androidx.compose.foundation.ScrollState(0)
        TestScene {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        Spacer(Modifier.height(2_000.dp))
                        Box(Modifier.width(320.dp)) {
                            if (isPaneShown) NoteePicture(path = "${folder.path}/anim.gif", look = NoteePictureLook(), fill = false)
                        }
                    }
                }
            }
        }.use { scene ->
            app.ui { scroll.dispatchRawDelta(10_000f) }
            app.waitUntil("the gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            // The picture is at the bottom of the scene, 180 high
            scene.hoverAt(100f, 520f)
            app.waitUntil("its button shows") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) != null }
            scene.clickOn(described(pause))
            app.waitUntil("it is paused") { scene.renderFrame(); scene.boundsOf(described(play)) != null }
            scene.hoverAt(600f, 100f)
            app.ui { scroll.dispatchRawDelta(-10_000f) }
            app.waitUntil("it is closed off the screen") { scene.renderFrame(); open() == 0 }
            events.clear()
            app.ui { scroll.dispatchRawDelta(10_000f) }
            app.waitUntil("it plays again", 5_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            leave(scene)
        }
    }

    @Test
    fun withTheSettingOffAGifIsItsFirstFrameAndReadsNothing() = runBlocking {
        app.userPreferencesRepository.setAnimateGifs(false)
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            stays(scene, at, scene.clockMillis + 1_000, 0)
            stays(scene, at, scene.clockMillis + 1_000, 0)
            assertEquals(emptyList(), events, "a gif with the switch off")
            scene.hoverAt(at.center.x, at.center.y)
            scene.renderFrame()
            assertEquals(null, scene.boundsOf(described(getString(Res.string.composition_audio_pause))), "no button")
            // On again, it plays
            app.userPreferencesRepository.setAnimateGifs(true)
            app.waitUntil("it plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            // And off while it plays, it is closed
            app.userPreferencesRepository.setAnimateGifs(false)
            app.waitUntil("it is closed") { scene.renderFrame(); "closed" in events }
            assertEquals(0, shownAt(scene, at))
        }
    }

    @Test
    fun aGifPlaysOnlyWhileTheWindowHasTheFocus() = runBlocking {
        isFocused = false
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            stays(scene, at, scene.clockMillis + 1_000, 0)
            assertEquals(emptyList(), events, "a gif in a window without the focus")
            isFocused = true
            app.waitUntil("it plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            isFocused = false
            delay(100)
            val shown = shownFrames()
            val held = shownAt(scene, at)
            stays(scene, at, scene.clockMillis + 2_000, held)
            assertEquals(shown, shownFrames(), "frames shown without the focus")
            // It holds the frame it showed, still open: closed, it would jump back to its first
            assertTrue(held > 0 && "closed" !in events, "the frame held is $held, $events")
            // The focus back, it goes on from that frame
            isFocused = true
            app.waitUntil("it goes on") { scene.clockMillis += 50; scene.renderFrame(); shownFrames().size > shown.size }
            assertEquals((held + 1) % 3, shownFrames().last())
        }
    }

    // The app gives Réglages' switch to its gifs: turned off while a note's gif plays, the gif is
    // closed; on again, it plays
    @Test
    fun theAppsGifsFollowTheSwitchOfRéglages() = runBlocking {
        val (_, notes) = app.folder("Projets", "Gif" to "![a](anim.gif)\n\nAprès")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.settle()
        TestScene { if (isPaneShown) App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            app.waitUntil("the gif plays", 10_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            app.userPreferencesRepository.setAnimateGifs(false)
            app.waitUntil("the gif is closed", 5_000) { scene.renderFrame(); open() == 0 }
            val decoded = decodedFrames().size
            repeat(10) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(decoded, decodedFrames().size, "frames decoded with the switch off")
            events.clear()
            app.userPreferencesRepository.setAnimateGifs(true)
            app.waitUntil("it plays again", 5_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            leave(scene)
        }
    }

    // Locked, the window composes the lock screen alone: the gif is closed, and decodes nothing more
    @Test
    fun theLockClosesTheGif() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
            loadKoinModules(module { single { lock } })
            val (_, notes) = app.folder("Projets", "Gif" to "![a](anim.gif)\n\nAprès")
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.settle()
            TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
                app.waitUntil("the gif plays", 10_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
                assertTrue(lock.setPassword("lait-secret-4242", lockNow = true))
                app.waitUntil("the gif is closed", 5_000) { scene.renderFrame(); "closed" in events }
                val decoded = decodedFrames().size
                repeat(20) {
                    scene.clockMillis += 100
                    scene.renderFrame()
                    delay(25)
                }
                assertEquals(decoded, decodedFrames().size, "frames decoded under the lock")
                assertEquals(0, noteeGifFramesHeld.get(), "frames held under the lock")
                // Nothing of the gif is there to answer: no play, no pause
                val pause = getString(Res.string.composition_audio_pause)
                val play = getString(Res.string.composition_audio_play)
                scene.hoverAt(300f, 250f)
                scene.renderFrame()
                assertEquals(null, scene.boundsOf(described(pause)))
                assertEquals(null, scene.boundsOf(described(play)))
            }
        } finally {
            scope.cancel()
        }
    }

    // ---- OPENED AND CLOSED ----

    // The note is left, or Réglages' switch turned off, while the gif's file is being opened: the
    // gif just opened is closed all the same
    @Test
    fun aGifCancelledWhileItOpensIsClosed() = runBlocking {
        val opening = CountDownLatch(1)
        val goOn = CountDownLatch(1)
        onOpened = {
            opening.countDown()
            goOn.await(10, TimeUnit.SECONDS)
        }
        openNote("![a](anim.gif)\n\nAprès")
        played { scene ->
            app.waitUntil("the gif opens", 5_000) { scene.renderFrame(); opening.count == 0L }
            // Still held by the thread that opens it
            app.userPreferencesRepository.setAnimateGifs(false)
            repeat(5) { scene.renderFrame(); delay(20) }
            assertEquals(1, open())
            goOn.countDown()
            app.waitUntil("the gif opened meanwhile is closed", 5_000) { scene.renderFrame(); open() == 0 }
            assertEquals(0, noteeGifFramesHeld.get(), "frames held by the gif cancelled")
            assertEquals(emptyList(), shownFrames())
        }
    }

    // Thirty gifs down a note: the wheel takes them past, and only those near the screen are open
    @Test
    fun thirtyGifsScrolledByAreClosedAsTheyLeave() = runBlocking {
        val text = (1..30).joinToString("\n\n") { "![g$it](anim.gif)\n\nLigne $it" }
        openNote(text)
        played { scene ->
            pictureOn(scene)
            app.waitUntil("the first gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            var mostOpen = 0
            var turns = 0
            while (scene.texts.none { it.first == "Ligne 30" }) {
                scene.wheelAt(400f, 300f, deltaY = 3f)
                scene.clockMillis += 16
                scene.renderFrame()
                delay(4)
                mostOpen = maxOf(mostOpen, open())
                assertTrue(++turns < 3_000, "the wheel never reached the last line")
            }
            app.waitUntil("the gifs passed are closed") { scene.clockMillis += 16; scene.renderFrame(); open() <= 3 }
            val opened = events.count { it == "opened" }
            assertTrue(opened >= 15, "gifs opened on the way: $opened")
            // A picture is 450 high in a pane of 600: two on the screen, and what the list keeps ready
            assertTrue(mostOpen <= 4, "gifs open at once: $mostOpen")
            assertTrue(noteeGifFramesHeld.get() <= 2 * open(), "frames held: ${noteeGifFramesHeld.get()} for ${open()} gifs open")
        }
    }

    // The same file twice in a note is two gifs, each with its own button
    @Test
    fun theSameGifTwiceInANoteIsTwoGifs() = runBlocking {
        openNote("![a](anim.gif){w=40%}\n\nEntre\n\n![b](anim.gif){w=40%}\n\nAprès")
        played { scene ->
            pictureOn(scene)
            app.waitUntil("both play") { scene.clockMillis += 20; scene.renderFrame(); events.count { it == "opened" } == 2 && shownFrames().count { it == 0 } == 2 }
            val between = scene.texts.first { it.first == "Entre" }.second
            val first = Rect(100f, between.top - 60f, 140f, between.top - 20f)
            val second = Rect(100f, between.bottom + 20f, 140f, between.bottom + 60f)
            assertEquals(0, shownAt(scene, first))
            assertEquals(0, shownAt(scene, second))
            // The first one paused, the second plays on
            scene.hoverAt(first.center.x, first.center.y)
            val pause = getString(Res.string.composition_audio_pause)
            app.waitUntil("the first one's button shows") { scene.renderFrame(); scene.allBoundsOf(described(pause)).size == 1 }
            scene.clickOn(described(pause))
            val held = shownAt(scene, first)
            val start = scene.clockMillis
            app.waitUntil("the second one plays on") { scene.clockMillis += 50; scene.renderFrame(); shownAt(scene, second) != held && scene.clockMillis - start > 400 }
            assertEquals(held, shownAt(scene, first), "the first one moved")
            assertEquals(2, open())
        }
    }

    // ---- A TILE FRAMED OR DRAGGED ----

    // The picture being framed in its tile holds still on its first frame; Esc, and it plays again
    @Test
    fun aGifFramedInItsTileHoldsItsFirstFrame() = runBlocking {
        openNote("![a](anim.gif) ![b](q.png)\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            scene.doubleClickAt(at.center.x, at.center.y)
            app.waitUntil("the gif framed is closed", 5_000) { scene.renderFrame(); "closed" in events }
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(1, events.count { it == "opened" }, "a gif opened while it is framed: $events")
            assertNotNull(boxOf(frame(scene), GIF_COLOURS[0]), "the first frame shows")
            assertEquals(null, boxOf(frame(scene), GIF_COLOURS[1]))
            assertEquals(0, noteeGifFramesHeld.get())
            events.clear()
            scene.pressKey(Key.Escape)
            app.waitUntil("it plays again", 5_000) { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
        }
    }

    // A gif dragged to the other end of its mosaic goes on playing there, and the one it was is closed
    @Test
    fun aGifDraggedInItsMosaicPlaysWhereItLands() = runBlocking {
        val note = "![a](anim.gif) ![b](q.png)\n\nAprès"
        openNote(note)
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            val from = at.center
            val to = Offset(at.right + at.width / 2, at.center.y)
            scene.press(from)
            scene.moveHeld(from, from + Offset(30f, 0f), steps = 5)
            scene.moveHeld(from + Offset(30f, 0f), to, steps = 15)
            // Held over the other tile, it has no button and still plays
            repeat(5) { scene.clockMillis += 50; scene.renderFrame(); delay(10) }
            assertEquals(null, scene.boundsOf(described(getString(Res.string.composition_audio_pause))))
            assertEquals(1, open(), "while it is dragged: $events")
            scene.release(to)
            app.waitForEditorText("![b](q.png) ![a](anim.gif)\n\nAprès")
            events.clear()
            app.waitUntil("it plays where it landed", 5_000) { scene.clockMillis += 50; scene.renderFrame(); shownFrames().size >= 2 }
            val landed = assertNotNull(GIF_COLOURS.firstNotNullOfOrNull { boxOf(frame(scene), it) })
            assertTrue(landed.left > at.left + at.width / 2, "the gif at $landed, it was at $at")
            assertEquals(1, open())
            // Annuler brings it back, playing
            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
            app.waitForEditorText(note)
            events.clear()
            app.waitUntil("it plays where it was", 5_000) { scene.clockMillis += 50; scene.renderFrame(); shownFrames().size >= 2 }
            assertEquals(1, open())
        }
    }

    // A gif with a crop plays in the part kept; Réinitialiser gives the whole of it back, still
    // playing, and Annuler the part again
    @Test
    fun aGifCroppedPlaysInItsPartThroughRéinitialiserAndAnnuler() = runBlocking {
        val note = "![a](anim.gif){w=40% crop=0,0,50,100}\n\nAprès"
        val whole = "![a](anim.gif)\n\nAprès"
        fun text(value: String): (SemanticsNode) -> Boolean = { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == value } == true }
        openNote(note)
        played { scene ->
            val cropped = pictureOn(scene)
            app.waitUntil("the gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            // The left half of 160 by 90: higher than wide
            assertTrue(cropped.height > cropped.width, "the cropped gif at $cropped")
            scene.hoverAt(cropped.center.x, cropped.top + 100f)
            val options = getString(Res.string.composition_picture_options)
            app.waitUntil("the picture's options show") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(options)) != null }
            scene.clickOn(described(options))
            val reset = getString(Res.string.composition_menu_reset)
            app.waitUntil("the menu is open") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(text(reset)) != null }
            // Open to its full size, so that the click lands where the entry is
            repeat(5) { scene.clockMillis += 100; scene.renderFrame() }
            scene.clickOn(text(reset))
            app.waitForEditorText(whole)
            events.removeAll { it.startsWith("shown") }
            app.waitUntil("it plays whole") { scene.clockMillis += 50; scene.renderFrame(); shownFrames().size >= 2 }
            val shown = GIF_COLOURS.firstNotNullOf { boxOf(frame(scene), it) }
            assertTrue(shown.width > shown.height, "the whole gif at $shown")
            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
            app.waitForEditorText(note)
            events.removeAll { it.startsWith("shown") }
            app.waitUntil("it plays in its part again") { scene.clockMillis += 50; scene.renderFrame(); shownFrames().size >= 2 }
            val again = GIF_COLOURS.firstNotNullOf { boxOf(frame(scene), it) }
            assertTrue(again.height > again.width, "the gif cropped again at $again")
            // The same gif all along, or one closed for each one opened
            assertEquals(1, open())
        }
    }

    // ---- THE BUTTON AND ITS NEIGHBOURS ----

    // In the pane the play and pause shows with its picture's « ··· » and goes with it: while the
    // pointer is on the pictures or on the pill of the sizes beside them
    @Test
    fun theButtonShowsAndGoesWithThePicturesOptions() = runBlocking {
        val pause = getString(Res.string.composition_audio_pause)
        val options = getString(Res.string.composition_picture_options)
        openNote("![a](anim.gif){w=40%}\n\nAprès")
        played { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            scene.hoverAt(at.center.x, at.center.y)
            app.waitUntil("both show") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) != null && scene.boundsOf(described(options)) != null }
            val button = assertNotNull(scene.boundsOf(described(pause)))
            val dots = assertNotNull(scene.boundsOf(described(options)))
            // The same size, on the same line, as far from their corners
            assertEquals(dots.size, button.size)
            assertEquals(dots.top, button.top)
            assertEquals(at.right - dots.right, button.left - at.left, 1f)
            // The pointer on the pill, beside the picture: the « ··· » stays, and the button with it
            val small = getString(Res.string.composition_picture_small)
            val pill = assertNotNull(scene.texts.firstOrNull { it.first == small }?.second, "no pill")
            assertTrue(pill.left > at.right, "the pill at $pill is not beside the picture at $at")
            scene.hoverAt(pill.center.x, pill.center.y)
            repeat(10) { scene.clockMillis += 100; scene.renderFrame() }
            assertNotNull(scene.boundsOf(described(options)), "the « ··· » went")
            assertNotNull(scene.boundsOf(described(pause)), "the play and pause went while the « ··· » stays")
            // Away from both, both go
            scene.hoverAt(at.center.x, at.bottom + 200f)
            app.waitUntil("both go") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) == null && scene.boundsOf(described(options)) == null }
        }
    }

    // A finger: a tap on the gif selects its block, and the button stays as long as the « ··· »
    // does, in a target of 44 dp as its neighbours; it is lit while held; a tap elsewhere takes
    // them all away
    @Test
    fun aFingersTapShowsTheButtonInATargetOf44DpUntilATapElsewhere() = runBlocking {
        val pause = getString(Res.string.composition_audio_pause)
        val play = getString(Res.string.composition_audio_play)
        val options = getString(Res.string.composition_picture_options)
        openNote("![a](anim.gif)\n\nAprès")
        played(isTouch = true) { scene ->
            val at = pictureOn(scene)
            app.waitUntil("the gif shows its first frame") { "shown 0" in events }
            scene.touch(listOf(at.center, at.center))
            // The tap opened it large (docs/design/pictures-large.md): Back, and its block is selected
            val large = getString(Res.string.composition_large_view)
            app.waitUntil("the large view opens") { scene.renderFrame(); scene.boundsOf(described(large)) != null }
            scene.back()
            app.waitUntil("both show") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) != null && scene.boundsOf(described(options)) != null }
            // What answers a finger: the disc of 32 in its target of 44, as the « ··· »
            val button = assertNotNull(scene.boundsOf(described(pause)))
            val dots = assertNotNull(scene.boundsOf(described(options)))
            assertEquals(Size(44f, 44f), button.size)
            assertEquals(dots.size, button.size)
            assertEquals(dots.top, button.top)
            assertEquals(at.right - dots.right, button.left - at.left, 1f)
            // Well after the three seconds a gif without controls shows its button for
            delay(3_300)
            repeat(5) { scene.clockMillis += 100; scene.renderFrame() }
            assertNotNull(scene.boundsOf(described(pause)), "the button went while the « ··· » stays")
            assertNotNull(scene.boundsOf(described(options)))

            // 20 px from its middle: out of the disc of 32, in the target of 44
            val edge = Offset(button.center.x - 20f, button.center.y)
            scene.touchDown(edge, isLongPress = false)
            // A finger's press is told a moment after it, in case it scrolls
            repeat(6) { delay(40); scene.clockMillis += 100; scene.renderFrame() }
            val lit = scene.colorAt((button.left + 10).toInt(), button.center.y.toInt())
            scene.touchUp(edge)
            app.waitUntil("the tap in the target pauses it") { scene.renderFrame(); scene.boundsOf(described(play)) != null }
            repeat(5) { scene.clockMillis += 100; scene.renderFrame() }
            val rest = scene.colorAt((button.left + 10).toInt(), button.center.y.toInt())
            assertTrue(lit != rest, "held, the button is drawn as at rest: $lit")
            // 26 px from its middle is the picture again: the tap is the picture's, and opens it large
            val out = Offset(button.center.x + 26f, button.center.y)
            scene.touch(listOf(out, out))
            app.waitUntil("a tap out of the target opens the picture large, the button at $button") {
                scene.renderFrame(); scene.boundsOf(described(large)) != null
            }
            scene.back()
            app.waitUntil("Back closes it") { scene.renderFrame(); scene.boundsOf(described(large)) == null }

            val after = scene.texts.first { it.first == "Après" }.second
            scene.touch(listOf(after.center, after.center))
            app.waitUntil("a tap elsewhere takes them away") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(play)) == null && scene.boundsOf(described(options)) == null }
        }
    }

    // A picture with no controls, as outside the pane: the pointer shows the button, a finger's tap
    // shows it for three seconds
    @Test
    fun withoutControlsTheButtonShowsUnderThePointerOrThreeSecondsAfterATap() = runBlocking {
        val pause = getString(Res.string.composition_audio_pause)
        TestScene {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NoteeTheme {
                    Box(Modifier.width(320.dp)) { if (isPaneShown) NoteePicture(path = "${folder.path}/anim.gif", look = NoteePictureLook(), fill = false) }
                }
            }
        }.use { scene ->
            app.waitUntil("the gif plays") { scene.clockMillis += 50; scene.renderFrame(); "shown 1" in events }
            assertEquals(null, scene.boundsOf(described(pause)))
            scene.hoverAt(100f, 60f)
            app.waitUntil("the pointer shows it") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) != null }
            scene.hoverAt(600f, 500f)
            app.waitUntil("the pointer gone, it goes") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) == null }
            val tapped = System.currentTimeMillis()
            scene.touch(listOf(Offset(100f, 60f), Offset(100f, 60f)))
            app.waitUntil("a tap shows it") { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) != null }
            app.waitUntil("it goes by itself", 6_000) { scene.clockMillis += 100; scene.renderFrame(); scene.boundsOf(described(pause)) == null }
            val stayed = System.currentTimeMillis() - tapped
            assertTrue(stayed >= 2_900, "the button stayed $stayed ms after the tap")
            // A finger that slides is no tap
            scene.touch(listOf(Offset(100f, 60f), Offset(100f, 160f)))
            repeat(5) { scene.clockMillis += 100; scene.renderFrame() }
            assertEquals(null, scene.boundsOf(described(pause)), "a slide showed the button")
            leave(scene)
        }
    }
}
