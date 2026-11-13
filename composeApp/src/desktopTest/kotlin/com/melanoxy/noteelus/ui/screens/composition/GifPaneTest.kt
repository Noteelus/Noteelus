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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_menu_crop
import noteelus.composeapp.generated.resources.composition_picture_options
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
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
    private val window = object : WindowInfo { override val isWindowFocused get() = isFocused }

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
            override fun opened(path: String) { events += "opened" }
            override fun decoded(path: String, frame: Int) { events += "decoded $frame" }
            override fun shown(path: String, frame: Int) { events += "shown $frame" }
            override fun closed(path: String) { events += "closed" }
        }
    }

    @AfterTest
    fun close() {
        noteeGifProbe = null
        app.close()
        folder.deleteRecursively()
    }

    private fun pane() = TestScene {
        CompositionLocalProvider(
            LocalUriHandler provides handler,
            LocalWindowInfo provides window,
            LocalNoteeAnimatesGifs provides app.userPreferencesRepository.animateGifsFlow,
        ) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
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
        pane().use { scene ->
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
        }
    }

    // A gif without a loop in its file plays once and stays on its last frame; its button plays it
    // again from the start
    @Test
    fun aGifThatPlaysOnceStopsOnItsLastFrameAndItsButtonPlaysItAgain() = runBlocking {
        openNote("![a](once.gif)\n\nAprès")
        pane().use { scene ->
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
        pane().use { scene ->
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
        pane().use { scene ->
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
        pane().use { scene ->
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
        pane().use { scene ->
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
                            NoteePicture(path = "${folder.path}/anim.gif", look = NoteePictureLook(), fill = false)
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
            scene.renderFrame()
            delay(100)
            val decodedThen = decodedFrames().size
            repeat(20) {
                scene.clockMillis += 100
                scene.renderFrame()
                delay(25)
            }
            assertEquals(decodedThen, decodedFrames().size, "frames decoded once it left the screen")
        }
    }

    @Test
    fun withTheSettingOffAGifIsItsFirstFrameAndReadsNothing() = runBlocking {
        app.userPreferencesRepository.setAnimateGifs(false)
        openNote("![a](anim.gif)\n\nAprès")
        pane().use { scene ->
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
        pane().use { scene ->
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
            }
        } finally {
            scope.cancel()
        }
    }
}
