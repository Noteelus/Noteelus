package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.writeColourGif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.PasswordCheck
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import androidx.compose.ui.text.TextRange
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_crop_frame
import noteelus.composeapp.generated.resources.composition_frame_tile
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_previous
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_menu_crop
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_rotate
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_picture_large
import noteelus.composeapp.generated.resources.composition_picture_medium
import noteelus.composeapp.generated.resources.composition_picture_open_large
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_resize
import noteelus.composeapp.generated.resources.composition_picture_small
import noteelus.composeapp.generated.resources.composition_picture_ratio_mosaic
import noteelus.composeapp.generated.resources.composition_picture_ratio_original
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// The large view of the pane's pictures, gifs and videos (docs/design/pictures-large.md): a single
// click opens nothing, a long press opens it on lift with no menu, a double click on a mosaic's
// tile frames it and never opens it, Esc, Back, a click beside and the close button close it, ← and
// → go through the note's in its order, and it closes at the lock of a container. On a finger's
// pane a tap shows the controls and opens nothing, and « Agrandir » or a long press opens it.
// The note's text is never touched. Real pictures decoded by Coil, the whole pane
class PictureLargeViewTest {

    private val app = EditorTestApp(withVault = true)
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-large").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        listOf("q.png" to java.awt.Color(200, 40, 40), "r.png" to java.awt.Color(40, 120, 200)).forEach { (name, colour) ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { color = colour; fillRect(0, 0, 400, 200); dispose() }
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
        app.fileStorageManager.files["${folder.path}/v.mp4"] = byteArrayOf(1)
        // A portrait and a panorama, for the original proportions: green and violet
        listOf(Triple("p.png", 200 to 400, java.awt.Color(40, 170, 60)), Triple("s.png", 600 to 100, java.awt.Color(150, 60, 200))).forEach { (name, size, colour) ->
            val image = BufferedImage(size.first, size.second, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply { color = colour; fillRect(0, 0, size.first, size.second); dispose() }
            val file = File(folder, name)
            ImageIO.write(image, "png", file)
            app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
        }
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

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun TestScene.isLarge(): Boolean {
        renderFrame()
        return boundsOf(described(LARGE)) != null
    }

    private suspend fun TestScene.waitLarge(what: String = "the large view opens") = app.waitUntil(what) { isLarge() }
    private suspend fun TestScene.waitClosed(what: String = "the large view closes") = app.waitUntil(what) { !isLarge() }

    private suspend fun TestScene.openLarge(at: Offset) {
        longPressAt(at.x, at.y)
        waitLarge()
        assertEquals(1, popupCount, "only the large view popup is open, no menu")
    }

    // Past the double click's time, real time: what waits for it has had all of it
    private fun TestScene.pastTheDoubleClick() {
        repeat(6) { renderFrame(); Thread.sleep(100) }
    }

    private val noteText get() = session.editorStateFlow.value.textFieldValue.text

    // Inside the picture at the top of the pane, a 16:9 tile across it or the left tile of two
    private val onThePicture = Offset(200f, 120f)

    // ---- A CLICK OPENS NOTHING; A LONG PRESS OPENS, ESC CLOSES ----

    @Test
    fun aSingleClickOpensNothingAndALongPressOpensLargeViewAndEscClosesIt() = runBlocking {
        val note = "Avant\n\n![Le reçu](q.png)\n\nAprès"
        val screen = scene()
        openNote(note)
        val avant = screen.texts.first { it.first == "Avant" }.second
        val target = Offset(300f, avant.bottom + 100f)
        screen.clickAt(target.x, target.y)
        Thread.sleep(700)
        assertFalse(screen.isLarge(), "a single click on a picture alone never opens the large view")
        assertEquals(0, screen.popupCount, "no menu opens on a single click")
        screen.openLarge(target)
        assertNotNull(screen.boundsOf(text("Le reçu")), "the legend shows under it")
        screen.pressKey(Key.Escape)
        screen.waitClosed()
        app.settle()
        assertEquals(note, noteText, "opening and closing it changes no byte of the note")
    }

    @Test
    fun aClickBesideThePictureAndTheCloseButtonCloseIt() = runBlocking {
        val screen = scene()
        openNote("![a](q.png)")
        screen.openLarge(onThePicture)
        // A click on the picture itself keeps it
        screen.clickAt(400f, 300f)
        screen.pastTheDoubleClick()
        assertTrue(screen.isLarge(), "a click on the picture keeps it open")
        // Beside it, in the scrim at the left
        screen.clickAt(30f, 300f)
        screen.waitClosed("a click beside the picture closes it")
        screen.openLarge(onThePicture)
        screen.clickOn(described(CLOSE))
        screen.waitClosed("the close button closes it")
        screen.openLarge(onThePicture)
        screen.back()
        screen.waitClosed("Back closes it")
    }

    // ---- THE DOUBLE CLICK STAYS THE FRAMING ----

    @Test
    fun aDoubleClickOnATileFramesItAndNeverOpensTheLargeView() = runBlocking {
        val note = "![a](q.png) ![b](r.png)"
        val screen = scene()
        openNote(note)
        screen.doubleClickAt(onThePicture.x, onThePicture.y)
        app.waitUntil("the tile is framed") { screen.renderFrame(); screen.boundsOf(described(FRAMED)) != null }
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a double click never opens the large view, even past the double click's time")
        assertEquals(note, noteText)
    }

    @Test
    fun aSingleClickOnATileOpensNothingEvenAfter700Ms() = runBlocking {
        val screen = scene()
        openNote("![a](q.png) ![b](r.png)")
        screen.clickAt(onThePicture.x, onThePicture.y)
        Thread.sleep(700)
        assertFalse(screen.isLarge(), "a single click on a tile opens nothing even after 700 ms")
        assertNull(screen.boundsOf(described(FRAMED)), "and frames nothing")
        assertEquals(0, screen.popupCount, "and opens no menu")
    }

    // ---- ← AND → ----

    @Test
    fun theArrowsAndTheKeysGoThroughThePicturesGifsAndVideosInTheNotesOrder() = runBlocking {
        val note = "![un](q.png)\n\nTexte\n\n![deux](r.png) ![trois](q.png)\n\n![quatre](v.mp4)\n\n:::details Plus\n![cinq](r.png)\n:::"
        val screen = scene()
        openNote(note)
        screen.openLarge(onThePicture)
        assertNotNull(screen.boundsOf(text("1 / 5")))
        assertNull(screen.boundsOf(described(PREVIOUS)), "no arrow before the first")
        val order = mutableListOf<String>()
        for (step in 1..5) {
            screen.renderFrame()
            order += listOf("un", "deux", "trois", "quatre", "cinq").first { screen.boundsOf(text(it)) != null }
            assertNotNull(screen.boundsOf(text("$step / 5")))
            if (step < 5) {
                when {
                    step == 4 -> screen.pressKey(Key.DirectionRight, withShift = true)
                    step % 2 == 0 -> screen.pressKey(Key.DirectionRight)
                    else -> screen.clickOn(described(NEXT))
                }
                app.waitUntil("the next one shows") { screen.renderFrame(); screen.boundsOf(text("${step + 1} / 5")) != null }
            }
        }
        assertEquals(listOf("un", "deux", "trois", "quatre", "cinq"), order)
        assertNull(screen.boundsOf(described(NEXT)), "no arrow after the last")
        screen.pressKey(Key.DirectionRight)
        screen.renderFrame()
        assertNotNull(screen.boundsOf(text("5 / 5")), "→ at the last stays there")
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("← goes back") { screen.renderFrame(); screen.boundsOf(text("4 / 5")) != null }
        assertEquals(note, noteText)
    }

    // ---- A VIDEO ----

    @Test
    fun aLongPressOnAVideosPictureOpensItLargeItsMarkPlaysInPlaceAndTheLargeViewPausesWhatItLeaves() = runBlocking {
        val screen = scene()
        openNote("![film](v.mp4)\n\n![b](r.png)")
        screen.hoverAt(onThePicture.x, onThePicture.y)
        screen.renderFrame()
        screen.clockMillis += 1_000
        screen.renderFrame()
        // The picture of the card: from a little above its « ··· » down to its bar
        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        val bar = screen.allBoundsOf(described(PLAY)).maxBy { it.top }
        val centre = Offset((bar.left + options.right + 8f) / 2, (options.top - 8f + bar.top) / 2)
        // A click on its poster opens nothing
        screen.clickAt(onThePicture.x, onThePicture.y)
        Thread.sleep(700)
        assertFalse(screen.isLarge(), "a click on the video's poster opens nothing")
        assertEquals(0, screen.popupCount, "and opens no menu")
        // The round mark in its middle plays it in the pane, as before, and opens nothing
        screen.clickAt(centre.x, centre.y)
        app.waitUntil("the mark plays it in the pane") { app.videoPlayer.loaded.any { it.isPlaying } }
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "the mark plays in place")
        app.videoPlayer.loaded.forEach { it.pause() }
        // A long press anywhere else on its poster opens it large, with no menu
        screen.openLarge(onThePicture)
        // There a click on it plays it, and going to the next pauses it
        screen.clickAt(400f, 250f)
        app.waitUntil("a click on the video in the large view plays it") { app.videoPlayer.loaded.any { it.isPlaying } }
        screen.pressKey(Key.DirectionRight, withShift = true)
        app.waitUntil("the video it leaves is paused") { app.videoPlayer.loaded.none { it.isPlaying } }
    }

    // The pane built again while the large view shows a video playing (a key typed in the editor
    // beside it, a sync): the view stays on it and the video plays on
    @Test
    fun theNoteBuiltAgainKeepsTheViewOpenAndItsVideoPlaying() = runBlocking {
        val note = "![film](v.mp4)\n\nTexte"
        val screen = scene()
        openNote(note)
        screen.openLarge(onThePicture)
        screen.clickAt(400f, 250f)
        app.waitUntil("it plays in the large view") { app.videoPlayer.loaded.any { it.isPlaying } }
        app.type("$note encore")
        app.waitForEditorText("$note encore")
        app.settle()
        screen.pastTheDoubleClick()
        assertTrue(screen.isLarge(), "the view closed when the note was built again")
        assertTrue(app.videoPlayer.loaded.any { it.isPlaying }, "the video stopped when the note was built again")
        screen.pressKey(Key.Escape)
        screen.waitClosed()
        app.waitUntil("closed, the video it showed is paused") { app.videoPlayer.loaded.none { it.isPlaying } }
    }

    // ---- A GIF ----

    // It plays in the large view, its frames following each other there, while the pane's gif under
    // it is closed as off the screen; back in the pane it plays again
    @Test
    fun aGifPlaysInTheLargeViewAndThePanesOneHoldsStillUnderIt() = runBlocking {
        val gif = File(folder, "anim.gif")
        writeColourGif(gif)
        app.fileStorageManager.files["${folder.path}/anim.gif"] = gif.readBytes()
        val opened = java.util.concurrent.atomic.AtomicInteger()
        val closed = java.util.concurrent.atomic.AtomicInteger()
        val shown = java.util.concurrent.CopyOnWriteArrayList<Int>()
        noteeGifProbe = object : NoteeGifProbe {
            override fun opened(path: String) { opened.incrementAndGet() }
            override fun closed(path: String) { closed.incrementAndGet() }
            override fun shown(path: String, frame: Int) { shown += frame }
        }
        try {
            val focused = object : WindowInfo {
                override val isWindowFocused get() = true
                override val containerSize get() = IntSize(800, 600)
            }
            val screen = TestScene {
                CompositionLocalProvider(LocalUriHandler provides handler, LocalWindowInfo provides focused) {
                    NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
                }
            }.also { scene = it }
            openNote("![g](anim.gif)")
            app.waitUntil("the pane's gif plays") { screen.clockMillis += 50; screen.renderFrame(); opened.get() == 1 }
            screen.openLarge(onThePicture)
            app.waitUntil("the pane's gif is closed and the large view's opened") { screen.clockMillis += 50; screen.renderFrame(); closed.get() == 1 && opened.get() == 2 }
            shown.clear()
            app.waitUntil("its frames follow each other in the large view: $shown") { screen.clockMillis += 50; screen.renderFrame(); shown.toSet().size >= 2 }
            screen.pressKey(Key.Escape)
            screen.waitClosed()
            app.waitUntil("back in the pane it plays again, the large view's closed") { screen.clockMillis += 50; screen.renderFrame(); opened.get() == 3 && closed.get() == 2 }
        } finally {
            noteeGifProbe = null
        }
    }

    // ---- READ-ONLY ----

    @Test
    fun aReadOnlyNoteOpensItToo() = runBlocking {
        val note = "::notee{v=2}\n\n![a](q.png) ![b](r.png)"
        val screen = scene()
        openNote(note)
        screen.clickAt(onThePicture.x, onThePicture.y)
        Thread.sleep(700)
        assertFalse(screen.isLarge(), "a single click on a read-only picture opens nothing")
        assertEquals(0, screen.popupCount, "and opens no menu")
        screen.openLarge(onThePicture)
        screen.pressKey(Key.Escape)
        screen.waitClosed()
        assertEquals(note, noteText)
    }

    // ---- A FINGER ----

    // The finger's tap at the middle of the bounds
    private fun TestScene.tapOn(bounds: Rect) = touch(listOf(bounds.center, bounds.center))

    // The finger's tap on the picture drawn in that colour (q.png is red, r.png blue), where it is now
    private fun TestScene.tapOnThe(colour: Int) {
        val box = assertNotNull(boxOf(colour), "no picture of that colour")
        touch(listOf(box.center, box.center))
    }

    private suspend fun TestScene.waitShown(what: String, vararg values: String) {
        try {
            app.waitUntil("$what shows") { clockMillis += 100; renderFrame(); values.all { boundsOf(described(it)) != null } }
        } catch (e: AssertionError) {
            throw AssertionError("$what: missing ${values.filter { boundsOf(described(it)) == null }}", e)
        }
    }

    // The tap of a finger on a picture selects its block and shows its controls, the « Agrandir » button
    // among them, and opens nothing; the button opens the large view, a swipe goes to the next, Back closes
    // it and the controls are there as they were left
    @Test
    fun onAPhoneATapShowsTheControlsAndOpensNothingTheButtonOpensItASwipeGoesToTheNextAndBackCloses() = runBlocking {
        val note = "![un](q.png)\n\n![deux](r.png)"
        val screen = scene(width = 400, isTouch = true)
        openNote(note)
        screen.tapOnThe(RED)
        screen.waitShown("the controls", OPTIONS, OPEN)
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a tap never opens the large view")
        // A target of 44, as the « ··· »'s
        val button = assertNotNull(screen.boundsOf(described(OPEN)))
        assertEquals(44f, button.width, 1f)
        // On the top row, left of the « ··· » and in the same band
        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        assertTrue(button.right <= options.left + 1f && abs(button.center.y - options.center.y) < 2f, "the button $button is left of the « ··· » $options")
        screen.tapOn(button)
        screen.waitLarge("the button opens it")
        assertNotNull(screen.boundsOf(text("1 / 2")))
        screen.touch(listOf(Offset(330f, 300f), Offset(60f, 300f)), steps = 12)
        app.waitUntil("a swipe to the left shows the next") { screen.renderFrame(); screen.boundsOf(text("2 / 2")) != null }
        screen.back()
        screen.waitClosed()
        assertNotNull(screen.boundsOf(described(OPTIONS)), "Back leaves the block selected, its controls there")
        assertEquals(note, noteText)
    }

    // On a tile of a mosaic the button is the tile's own
    @Test
    fun onAPhoneTheButtonOfATileOpensThatTile() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![un](q.png) ![deux](r.png)")
        screen.tapOnThe(RED)
        screen.waitShown("the first tile's button", OPEN)
        screen.pastTheDoubleClick()
        val first = assertNotNull(screen.boundsOf(described(OPEN)))
        assertEquals(1, screen.allBoundsOf(described(OPEN)).size, "one button, the pointed tile's")
        screen.tapOnThe(BLUE)
        screen.pastTheDoubleClick()
        screen.waitShown("the second tile's button", OPEN)
        val second = assertNotNull(screen.boundsOf(described(OPEN)))
        assertTrue(second.left > first.right, "the second tile's button is at the second tile: $first, $second")
        screen.tapOn(second)
        screen.waitLarge()
        assertNotNull(screen.boundsOf(text("2 / 2")), "the second picture opens")
        Unit
    }

    @Test
    fun onAPhoneADoubleTapOpensLargeAndALongPressOpensThePictureMenu() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![a](q.png) ![b](r.png)")
        screen.touch(listOf(Offset(60f, 60f), Offset(60f, 60f)))
        screen.touch(listOf(Offset(60f, 60f), Offset(60f, 60f)))
        screen.waitLarge("a finger's double tap opens the large view")
        assertNull(screen.boundsOf(described(FRAMED)), "a finger's double tap opens large, not framing")
        assertNull(screen.boundsOf(text(ROTATE)), "no picture menu on double tap")
        assertEquals(1, screen.popupCount, "only the large view popup on double tap")
        screen.back()
        screen.waitClosed()
        screen.pastTheDoubleClick()
        // Finger long press opens the picture's submenu (including framing/rotation), never the large view
        screen.touch(listOf(Offset(60f, 60f), Offset(60f, 60f)), isLongPress = true)
        app.waitUntil("a finger's long press opens the picture menu") { screen.renderFrame(); screen.boundsOf(text(ROTATE)) != null }
        assertFalse(screen.isLarge(), "a finger's long press never opens the large view")
        assertEquals(1, screen.popupCount, "only the picture submenu popup on long press")
        screen.back()
        app.waitUntil("Back closes submenu") { screen.renderFrame(); screen.popupCount == 0 }
    }

    // A mouse's pane: a long press opens it, and the button is never there, hovered or not
    @Test
    fun aMouseNeverShowsTheOpenButton() = runBlocking {
        val screen = scene()
        openNote("![a](q.png)")
        screen.hoverAt(onThePicture.x, onThePicture.y)
        screen.waitShown("the « ··· »", OPTIONS)
        repeat(5) { screen.clockMillis += 200; screen.renderFrame() }
        assertNull(screen.boundsOf(described(OPEN)), "a long press opens it: no button under a mouse")
        screen.openLarge(onThePicture)
    }

    // A note that cannot change: no selection, no controls; a tap shows « Agrandir » for a moment,
    // and a long press opens it directly too
    @Test
    fun aReadOnlyNoteOnAPhoneShowsOnlyTheOpenButtonAfterATap() = runBlocking {
        val note = "::notee{v=2}\n\n![a](q.png) ![b](r.png)"
        val screen = scene(width = 400, isTouch = true)
        openNote(note)
        assertNull(screen.boundsOf(described(OPEN)), "nothing shows before a tap")
        screen.tapOnThe(RED)
        screen.waitShown("the button", OPEN)
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a tap opens nothing")
        assertNull(screen.boundsOf(described(OPTIONS)), "a note that cannot change has no « ··· »")
        assertNull(screen.boundsOf(text(SMALL)), "nor its pill")
        screen.tapOn(assertNotNull(screen.boundsOf(described(OPEN))))
        screen.waitLarge("the button opens it")
        screen.back()
        screen.waitClosed()
        // It goes by itself
        app.waitUntil("the button goes after a moment") { screen.clockMillis += 500; screen.renderFrame(); screen.boundsOf(described(OPEN)) == null }
        val target = assertNotNull(screen.boxOf(RED)).center
        screen.touch(listOf(target, target), isLongPress = true)
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a finger's long press does not open a read-only picture large")
        if (screen.popupCount > 0) {
            screen.back()
            app.waitUntil("submenu closes before double tap") { screen.renderFrame(); screen.popupCount == 0 }
        }
        screen.touch(listOf(target, target))
        screen.touch(listOf(target, target))
        screen.waitLarge("a finger's double tap opens a read-only picture too")
        assertEquals(1, screen.popupCount, "only the large view popup on a read-only picture's double tap")
        screen.back()
        screen.waitClosed()
        assertEquals(0, screen.popupCount, "no menu lingering after closing large view")
        assertEquals(note, noteText)
    }

    // The pill and the grip go along the bottom row, « Agrandir » on the top row by the « ··· »: never under
    // the pill, whatever the picture's width and side
    @Test
    fun onAPhoneThePillNeverCoversTheOpenButton() = runBlocking {
        val cases = listOf("", "{w=80%}", "{w=75%}", "{w=66%}", "{w=50%}", "{w=33%}", "{w=66% align=right}", "{w=100% align=right}")
        for (look in cases) {
            val screen = scene(width = 400, isTouch = true)
            openNote("![a](q.png)$look")
            screen.tapOnThe(RED)
            screen.waitShown("the controls $look", OPTIONS, OPEN, GRIP)
            repeat(3) { screen.clockMillis += 500; screen.renderFrame() }
            val button = assertNotNull(screen.boundsOf(described(OPEN)), "the button $look")
            val grip = assertNotNull(screen.boundsOf(described(GRIP)), "the grip $look")
            val words = listOf(SMALL, MEDIUM, LARGE_SIZE).map { assertNotNull(screen.boundsOf(text(it)), "the pill's $it $look") }
            val pill = words.reduce { all, it -> Rect(minOf(all.left, it.left), minOf(all.top, it.top), maxOf(all.right, it.right), maxOf(all.bottom, it.bottom)) }
            assertFalse(pill.overlaps(button), "the pill $pill covers the button $button, $look")
            assertFalse(pill.overlaps(grip), "the pill $pill covers the grip $grip, $look")
            assertFalse(button.overlaps(grip), "the button $button is over the grip $grip, $look")
            screen.close()
            scene = null
        }
    }

    // The owner's phone, 14 November, two pictures in a row: tapped to show the controls, the pill
    // is inside the tile of its grip, or outside the mosaic, never over the picture beside
    @Test
    fun onAPhoneThePillNeverCoversThePictureBesideTheOneItSizes() = runBlocking {
        val green = 0x28AA3C
        for ((note, colours) in listOf("![a](q.png) ![b](r.png)" to listOf(RED, BLUE), "![a](q.png) ![b](r.png) ![c](p.png)" to listOf(RED, BLUE, green))) {
            val screen = scene(width = 411, isTouch = true)
            openNote(note)
            val tiles = colours.map { assertNotNull(screen.boxOf(it), "the tile of $it") }
            val tap = tiles.first().center
            screen.touch(listOf(tap, tap))
            app.waitUntil("the pill shows") { screen.clockMillis += 100; screen.renderFrame(); screen.boundsOf(text(SMALL)) != null }
            repeat(3) { screen.clockMillis += 500; screen.renderFrame() }
            val words = listOf(SMALL, MEDIUM, LARGE_SIZE).map { assertNotNull(screen.boundsOf(text(it)), "the pill's $it") }
            val card = words.reduce { all, it -> Rect(minOf(all.left, it.left), minOf(all.top, it.top), maxOf(all.right, it.right), maxOf(all.bottom, it.bottom)) }
            val pill = Rect(card.left - 8f, card.top - 8f, card.right + 8f, card.bottom + 8f)
            val own = tiles.last()
            for ((index, tile) in tiles.withIndex()) {
                if (tile != own) assertFalse(pill.overlaps(tile), "the pill $pill covers the picture ${index + 1}, $tile, in $note")
            }
            assertTrue(!pill.overlaps(own) || (pill.left >= own.left && pill.right <= own.right), "the pill $pill is half over the grip's own picture $own, in $note")
            screen.close()
            scene = null
        }
    }

    // A gif's own button keeps playing and pausing, and opens nothing; « Agrandir » sits apart from it
    // and from the « ··· »
    @Test
    fun onAPhoneAGifKeepsItsButtonsAndTheOpenButtonSitsApart() = runBlocking {
        val gif = File(folder, "anim.gif")
        writeColourGif(gif)
        app.fileStorageManager.files["${folder.path}/anim.gif"] = gif.readBytes()
        val focused = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize(400, 600)
        }
        val screen = TestScene(width = 400) {
            CompositionLocalProvider(LocalUriHandler provides handler, LocalWindowInfo provides focused) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = true) }
            }
        }.also { scene = it }
        openNote("![g](anim.gif){w=66%}")
        // A tap on the gif itself shows its controls: it neither pauses it (the button says « Pause »,
        // so it plays still) nor opens it large
        screen.touch(listOf(Offset(100f, 60f), Offset(100f, 60f)))
        screen.waitShown("the controls", PAUSE, OPEN, OPTIONS)
        assertNull(screen.boundsOf(described(PLAY)), "a tap on the gif paused it")
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a tap on the gif opened the large view")
        val pause = assertNotNull(screen.boundsOf(described(PAUSE)))
        val open = assertNotNull(screen.boundsOf(described(OPEN)))
        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        assertFalse(pause.overlaps(open) || open.overlaps(options) || pause.overlaps(options), "three buttons apart: $pause, $open, $options")
        screen.tapOn(pause)
        app.waitUntil("its button pauses it") { screen.clockMillis += 100; screen.renderFrame(); screen.boundsOf(described(PLAY)) != null }
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "the gif's button opens nothing")
        screen.tapOn(open)
        screen.waitLarge()
    }

    // A video: a tap on its picture shows the controls, « Agrandir » among them; its round mark and its bar
    // still play it in place; the button opens it large
    @Test
    fun onAPhoneAVideoKeepsItsMarkAndItsBarAndTheButtonOpensItLarge() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![film](v.mp4)")
        screen.touch(listOf(Offset(60f, 60f), Offset(60f, 60f)))
        screen.waitShown("the controls", OPTIONS, OPEN)
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "a tap on the picture opens nothing")
        // Its play mark, in the middle of its picture
        val open = assertNotNull(screen.boundsOf(described(OPEN)))
        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        val bar = screen.allBoundsOf(described(PLAY)).maxBy { it.top }
        val mark = Offset((bar.left + options.right + 8f) / 2, (options.top - 8f + bar.top) / 2)
        screen.touch(listOf(mark, mark))
        app.waitUntil("the mark plays it in the pane") { app.videoPlayer.loaded.any { it.isPlaying } }
        screen.pastTheDoubleClick()
        assertFalse(screen.isLarge(), "the mark plays in place")
        screen.tapOn(assertNotNull(screen.boundsOf(described(OPEN))))
        screen.waitLarge("the button opens it large")
    }

    private suspend fun TestScene.waitHidden(what: String, vararg values: String) {
        try {
            app.waitUntil("$what hides") { clockMillis += 100; renderFrame(); values.none { boundsOf(described(it)) != null } }
        } catch (e: AssertionError) {
            throw AssertionError("$what: still showing ${values.filter { boundsOf(described(it)) != null }}", e)
        }
    }

    @Test
    fun onAPhoneAQuickTapOnAVideoTogglesItsOverlayControlsOffAndOn() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![film](v.mp4)\n\nAprès")
        assertNull(screen.boundsOf(described(OPTIONS)), "controls hidden at rest")
        assertNull(screen.boundsOf(described(OPEN)), "open button hidden at rest")

        // First quick tap shows all overlay controls
        val pictureSpot = Offset(60f, 60f)
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitShown("video overlay controls", OPTIONS, OPEN, GRIP)
        app.waitUntil("size pill shows") { screen.renderFrame(); screen.boundsOf(text(MEDIUM)) != null }

        // Separate single tap (past double-tap window) hides all overlay controls
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitHidden("video overlay controls", OPTIONS, OPEN, GRIP)
        assertNull(screen.boundsOf(text(MEDIUM)), "size pill hidden after second tap")

        // Third separate single tap shows them again
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitShown("video overlay controls", OPTIONS, OPEN, GRIP)

        // Tapping outside hides them, then separate taps toggle them off and on
        val after = screen.texts.first { it.first == "Après" }.second
        screen.tapOn(after)
        screen.waitHidden("video overlay controls after tap outside", OPTIONS, OPEN, GRIP)
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitShown("video overlay controls after tap outside", OPTIONS, OPEN, GRIP)
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitHidden("video overlay controls after toggle", OPTIONS, OPEN, GRIP)

        // Rapid double-tap on the video opens it large
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitLarge("double tap on video opens large view")
        screen.back()
        screen.waitClosed()
    }

    @Test
    fun onAPhoneCenterPlayMarkDoesNotShowOverlaysAndQuickTapTogglesThemWhilePlaying() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("![film](v.mp4)")
        val mark = assertNotNull(
            screen.boundsOf { SemanticsActions.OnClick in it.config && abs(it.boundsInRoot.width - 52f) < 2f },
            "center play mark",
        )
        // Tapping center play mark while overlays are hidden plays without showing overlays
        screen.tapOn(mark)
        app.waitUntil("the mark plays the video") { app.videoPlayer.loaded.any { it.isPlaying } }
        repeat(5) { screen.clockMillis += 100; screen.renderFrame() }
        assertNull(screen.boundsOf(described(OPTIONS)), "center play mark does not show options")
        assertNull(screen.boundsOf(described(OPEN)), "center play mark does not show open button")
        assertNull(screen.boundsOf(described(GRIP)), "center play mark does not show grip")
        assertNull(screen.boundsOf(text(MEDIUM)), "center play mark does not show size pill")

        // Quick tap on playing video shows overlays without stopping playback
        val pictureSpot = Offset(60f, 60f)
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitShown("video overlay controls while playing", OPTIONS, OPEN, GRIP)
        assertTrue(app.videoPlayer.loaded.any { it.isPlaying }, "video keeps playing when showing controls")

        // Separate single tap hides overlays without stopping playback
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitHidden("video overlay controls while playing", OPTIONS, OPEN, GRIP)
        assertNull(screen.boundsOf(text(MEDIUM)), "size pill hidden while playing")
        assertTrue(app.videoPlayer.loaded.any { it.isPlaying }, "video keeps playing when hiding controls")
    }

    @Test
    fun onAPhoneAReadOnlyVideoTogglesOpenButtonImmediatelyOnSecondQuickTap() = runBlocking {
        val screen = scene(width = 400, isTouch = true)
        openNote("::notee{v=2}\n\n![film](v.mp4)")
        assertNull(screen.boundsOf(described(OPEN)), "open button hidden at rest")
        val mark = assertNotNull(
            screen.boundsOf { SemanticsActions.OnClick in it.config && abs(it.boundsInRoot.width - 52f) < 2f },
            "center play mark",
        )
        val pictureSpot = Offset(60f, mark.center.y)
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitShown("read-only open button", OPEN)

        // Separate single tap hides Agrandir right away without waiting 3s
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        repeat(5) { screen.clockMillis += 100; screen.renderFrame() }
        assertNull(screen.boundsOf(described(OPEN)), "open button hides immediately on second quick tap")

        // Rapid double-tap opens the read-only video large
        screen.pastTheDoubleClick()
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.touch(listOf(pictureSpot, pictureSpot))
        screen.waitLarge("double tap opens read-only video large")
    }

    // ---- THE LOCK OF A CONTAINER ----

    @Test
    fun theLockOfAContainerClosesIt() = runBlocking {
        val vault = checkNotNull(app.vault)
        val repository = app.noteRepository
        val coffre = repository.createContainer("Coffre", ContainerColor.Violet)
        val inside = repository.createFolder(FolderEntity(name = "Dedans", containerId = coffre))
        repository.createNote(NotePlace.Folder(inside), "Codes", "texte", Uuid.random().toString())
        vault.encrypt(coffre, "pain-et-lait".toCharArray())
        val screen = scene()
        openNote("![a](q.png)")
        screen.openLarge(onThePicture)
        vault.lock(coffre)
        screen.waitClosed("the lock of a container closes the large view")
        assertEquals(0, screen.allBoundsOf(described(LARGE)).size)
    }

    // ---- THE ORIGINAL PROPORTIONS ----

    // The box of the pixels near that colour in the frame
    private fun TestScene.boxOf(colour: Int): Rect? {
        val frame = ImageIO.read(java.io.ByteArrayInputStream(png()))
        var box: Rect? = null
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val rgb = frame.getRGB(x, y)
            val isNear = (0..16 step 8).all { abs((rgb shr it and 0xFF) - (colour shr it and 0xFF)) < 16 }
            if (isNear) box = box?.let { Rect(minOf(it.left, x.toFloat()), minOf(it.top, y.toFloat()), maxOf(it.right, x + 1f), maxOf(it.bottom, y + 1f)) } ?: Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f)
        }
        return box
    }

    // A portrait and a panorama: the mosaic cuts the panorama to 2:1; « Proportions d'origine » writes
    // ratio=original on the first picture, read back as one row where each keeps its own proportions;
    // « Recadrer en mosaïque » takes it out
    @Test
    fun theOriginalProportionsAreWrittenOnTheFirstPictureAndShowEachPictureWhole() = runBlocking {
        val note = "![a](p.png) ![b](s.png)"
        val screen = scene()
        openNote(note)
        val violet = 0x963CC8
        val green = 0x28AA3C
        val cut = assertNotNull(screen.boxOf(violet))
        assertTrue(cut.width / cut.height < 2.2f, "the mosaic cuts the panorama to 2:1 at most: $cut")
        screen.hoverAt(cut.center.x, cut.center.y)
        screen.renderFrame()
        screen.clockMillis += 1_000
        app.waitUntil("the « ··· » shows") { screen.renderFrame(); screen.boundsOf(described(OPTIONS)) != null }
        screen.clickOn(described(OPTIONS))
        app.waitUntil("the menu opens") { screen.renderFrame(); screen.boundsOf(text(ORIGINAL)) != null }
        screen.clickOn(text(ORIGINAL))
        val written = "![a](p.png){ratio=original} ![b](s.png)"
        app.waitForEditorText(written)
        app.settle()
        repeat(4) { screen.renderFrame(); Thread.sleep(100) }
        val gallery = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState
        assertTrue(gallery.files.first().look.isOriginalRatio, "read back on the first picture")
        val panorama = assertNotNull(screen.boxOf(violet))
        val portrait = assertNotNull(screen.boxOf(green))
        assertEquals(6f, panorama.width / panorama.height, 0.15f, "the panorama whole: $panorama")
        assertEquals(0.5f, portrait.width / portrait.height, 0.03f, "the portrait whole: $portrait")
        assertEquals(portrait.height, panorama.height, 1f, "one row, one height")
        screen.hoverAt(panorama.center.x, panorama.center.y)
        screen.clockMillis += 1_000
        app.waitUntil("the « ··· » shows") { screen.renderFrame(); screen.boundsOf(described(OPTIONS)) != null }
        screen.clickOn(described(OPTIONS))
        app.waitUntil("the menu opens") { screen.renderFrame(); screen.boundsOf(text(MOSAIC)) != null }
        screen.clickOn(text(MOSAIC))
        app.waitForEditorText(note)
    }

    // ---- THE APP LOCK ----

    @Test
    fun theAppLockClosesItLeavesNothingComposedAndItDoesNotComeBack() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
            loadKoinModules(module { single { lock } })
            val secret = "recu-secret-4242"
            val (_, notes) = app.folder("Projets", "Courses" to "Avant\n\n![$secret](q.png)")
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.settle()
            assertTrue(lock.setPassword("bon", lockNow = false))
            TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
                scene = null
                fun holding(text: String) = screen.allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size
                app.waitUntil("the pane shows the paragraph", 10_000) { screen.renderFrame(); screen.texts.any { it.first == "Avant" } }
                repeat(3) { app.settle(); screen.renderFrame(); Thread.sleep(100) }
                val avant = screen.texts.last { it.first == "Avant" }.second
                screen.longPressAt(avant.left + 60f, avant.bottom + 60f)
                app.waitUntil("the large view shows the legend") { screen.renderFrame(); holding(LARGE) > 0 && screen.texts.any { it.first == secret } }
                lock.lock()
                app.waitUntil("the lock screen", 10_000) { screen.renderFrame(); holding(LARGE) == 0 }
                app.settle()
                screen.renderFrame()
                assertEquals(0, holding(LARGE), "the large view is still in a layer under the lock")
                assertEquals(0, holding(secret), "its legend is still composed under the lock")
                assertEquals(PasswordCheck.Right, lock.unlock("bon"))
                app.waitUntil("the note is back", 10_000) { screen.renderFrame(); screen.texts.any { it.first == "Avant" } }
                app.settle()
                screen.renderFrame()
                assertEquals(0, holding(LARGE), "the large view came back after the unlock")
            }
        } finally {
            scope.cancel()
        }
    }

    // ---- THE PROBE & THE LONG PRESS ----

    // Probe of the old .clickable: a single click on a picture alone or on a tile opens nothing
    // even after 700 ms, leaves no menu, opens no paragraph, keeps text/caret focus and selection
    @Test
    fun aSingleClickProbeDoesNotSelectBlockMoveCaretOrChangeControls() = runBlocking {
        val note = "Avant\n\n![a](q.png)\n\nAprès"
        val screen = scene()
        openNote(note)
        val avant = screen.texts.first { it.first == "Avant" }.second
        screen.clickAt(avant.center.x, avant.center.y)
        app.waitUntil("Avant has the focus") { screen.renderFrame(); screen.focusedFieldText == "Avant" }
        screen.selectInFocusedField(2, 2)
        assertEquals(TextRange(2, 2), screen.focusedFieldSelection)
        val redBox = assertNotNull(screen.boxOf(RED))
        screen.clickAt(redBox.center.x, redBox.center.y)
        Thread.sleep(700)
        screen.renderFrame()
        assertFalse(screen.isLarge(), "a single click on a picture alone opens nothing even after 700 ms")
        assertEquals(0, screen.popupCount, "no menu opens on click")
        assertNull(screen.boundsOf(described(OPEN)), "no Agrandir button under the mouse")
        assertNull(app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value, "no line opened")
        assertEquals("Avant", screen.focusedFieldText, "focus stayed in Avant: now '${screen.focusedFieldText}'")
        assertEquals(TextRange(2, 2), screen.focusedFieldSelection, "caret stayed at (2, 2): now '${screen.focusedFieldSelection}'")
        assertEquals(note, noteText)
    }

    // Both mouse and finger: the large view opens on lift (not while held past 500 ms), and no
    // picture menu, item menu, or section menu opens with it, including inside :::details
    @Test
    fun aMousesHoldOpensAtItsEndAndAFingersWhenItLiftsWithNoMenuEvenInsideDetails() = runBlocking {
        for (note in listOf("![a](q.png)", "![a](q.png) ![b](r.png)", ":::details Plus\n![a](q.png)\n:::")) {
            val desktop = scene()
            openNote(note)
            val target = assertNotNull(desktop.boxOf(RED)).center
            // A mouse's hold opens it at its end, the button still down, and the release does nothing more
            desktop.press(target)
            Thread.sleep(120)
            assertFalse(desktop.isLarge(), "a mouse's press opens nothing before the end of its hold: $note")
            assertEquals(0, desktop.popupCount, "no menu while mouse held on $note: ${desktop.popupTexts}")
            desktop.waitLarge("a mouse's hold opens large at its end, the button still down: $note")
            assertEquals(1, desktop.popupCount, "only the large view popup, no menu after mouse long press on $note: ${desktop.popupTexts}")
            desktop.release(target)
            desktop.pastTheDoubleClick()
            assertTrue(desktop.isLarge(), "the release that follows the hold closes nothing: $note")
            assertEquals(1, desktop.popupCount, "and opens no menu: $note: ${desktop.popupTexts}")
            assertNull(desktop.boundsOf(text(EDIT_IN_EDITOR)), "no block menu on $note")
            desktop.pressKey(Key.Escape)
            desktop.waitClosed()
            assertEquals(0, desktop.popupCount, "no menu behind large view on $note")
            desktop.close()
            scene = null

            val phone = scene(width = 400, isTouch = true)
            openNote(note)
            val finger = assertNotNull(phone.boxOf(RED)).center
            // On a phone, long press opens the picture's submenu (not large view)
            phone.touchDown(finger, isLongPress = true)
            assertFalse(phone.isLarge(), "finger held 800 ms must not open large: $note")
            assertEquals(0, phone.popupCount, "no menu while finger held on $note: ${phone.popupTexts}")
            phone.touchUp(finger)
            app.waitUntil("finger lift opens submenu: $note") { phone.renderFrame(); phone.popupCount == 1 }
            assertFalse(phone.isLarge(), "finger long press opens submenu, never large view: $note")
            phone.back()
            app.waitUntil("Back closes submenu: $note") { phone.renderFrame(); phone.popupCount == 0 }
            phone.pastTheDoubleClick()
            // Double tap opens large view with no menu, including inside :::details
            phone.touch(listOf(finger, finger))
            phone.touch(listOf(finger, finger))
            phone.waitLarge("finger double tap opens large: $note")
            assertEquals(1, phone.popupCount, "only the large view popup, no menu after finger double tap on $note: ${phone.popupTexts}")
            phone.back()
            phone.waitClosed()
            assertEquals(0, phone.popupCount, "no menu behind large view on finger $note")
            phone.close()
            scene = null
        }
        // Video on mouse (long press) & phone (double tap opens large, long press opens submenu)
        for (isTouch in listOf(false, true)) {
            val s = scene(width = if (isTouch) 400 else 800, isTouch = isTouch)
            openNote("![film](v.mp4)")
            val target = Offset(100f, 60f)
            if (isTouch) {
                s.touchDown(target, isLongPress = true)
                assertFalse(s.isLarge(), "video finger held opens nothing before lift")
                s.touchUp(target)
                app.waitUntil("video finger long press opens submenu") { s.renderFrame(); s.popupCount == 1 }
                assertFalse(s.isLarge(), "video finger long press opens submenu, not large")
                s.back()
                app.waitUntil("video submenu closes") { s.renderFrame(); s.popupCount == 0 }
                s.pastTheDoubleClick()
                s.touch(listOf(target, target))
                s.touch(listOf(target, target))
            } else {
                s.press(target)
                s.waitLarge("a mouse's hold on a video's picture opens large at its end, the button still down")
                s.release(target)
                s.pastTheDoubleClick()
            }
            s.waitLarge("video opens large (isTouch=$isTouch)")
            assertEquals(1, s.popupCount, "only the large view popup, no menu on video (isTouch=$isTouch): ${s.popupTexts}")
            if (isTouch) s.back() else s.pressKey(Key.Escape)
            s.waitClosed()
            assertEquals(0, s.popupCount, "no menu behind large view on video (isTouch=$isTouch)")
            s.close()
            scene = null
        }
    }

    // A drag on a mouse press or after a finger's long press moves instead of opening large, and a
    // long press while framing or cropping opens neither large nor a menu
    @Test
    fun aMouseDragAndFingerLongPressDragOpenNothingAndFramingOrCroppingBlocksLongPress() = runBlocking {
        val gallery = "![a](q.png)\n![b](r.png)"
        val desktop = scene()
        openNote(gallery)
        val first = assertNotNull(desktop.boxOf(RED)).center
        val second = assertNotNull(desktop.boxOf(BLUE)).center
        desktop.drag(listOf(first, first + Offset(40f, 0f), second), steps = 12)
        app.waitForEditorText("![b](r.png)\n![a](q.png)")
        Thread.sleep(700)
        assertFalse(desktop.isLarge(), "mouse drag reorders and never opens large")
        // Framing blocks long press and menus
        val firstAfter = assertNotNull(desktop.boxOf(BLUE)).center
        desktop.doubleClickAt(firstAfter.x, firstAfter.y)
        app.waitUntil("framing active") { desktop.renderFrame(); desktop.boundsOf(described(FRAMED)) != null }
        desktop.longPressAt(firstAfter.x, firstAfter.y)
        assertFalse(desktop.isLarge(), "long press while framing opens nothing")
        assertEquals(0, desktop.popupCount, "no menu while framing")
        desktop.pressKey(Key.Escape)
        desktop.renderFrame()
        // Cropping blocks long press and menus
        desktop.hoverAt(firstAfter.x, firstAfter.y)
        desktop.waitShown("options", OPTIONS)
        desktop.clickOn(described(OPTIONS))
        app.waitUntil("crop entry") { desktop.renderFrame(); desktop.boundsOf(text(CROP)) != null }
        desktop.clickOn(text(CROP))
        app.waitUntil("crop mode") { desktop.renderFrame(); desktop.boundsOf(described(FRAME)) != null }
        desktop.longPressAt(firstAfter.x, firstAfter.y)
        assertFalse(desktop.isLarge(), "long press while cropping opens nothing")
        assertEquals(0, desktop.popupCount, "no menu while cropping")
        desktop.close()
        scene = null

        val phone = scene(width = 400, isTouch = true)
        openNote(gallery)
        val phoneFirst = assertNotNull(phone.boxOf(RED)).center
        val phoneSecond = assertNotNull(phone.boxOf(BLUE)).center
        phone.touchDown(phoneFirst, isLongPress = true)
        phone.touchMove(phoneFirst, phoneSecond, steps = 12)
        phone.touchUp(phoneSecond)
        app.waitForEditorText("![b](r.png)\n![a](q.png)")
        Thread.sleep(700)
        assertFalse(phone.isLarge(), "finger long press then drag reorders and never opens large")
        assertEquals(0, phone.popupCount, "no menu on drag")
    }

    // Long press does nothing on inner controls: grip, pill, « ··· », gif's round button, video's
    // round mark and bar
    @Test
    fun aLongPressOnGripPillOptionsGifButtonOrVideoControlsOpensNothing() = runBlocking {
        val screen = scene()
        openNote("![a](q.png)")
        val box = assertNotNull(screen.boxOf(RED))
        screen.hoverAt(box.center.x, box.center.y)
        screen.waitShown("controls", OPTIONS, GRIP)
        app.waitUntil("pill shows") { screen.renderFrame(); screen.boundsOf(text(SMALL)) != null }
        val grip = assertNotNull(screen.boundsOf(described(GRIP)))
        val small = assertNotNull(screen.boundsOf(text(SMALL)))
        val options = assertNotNull(screen.boundsOf(described(OPTIONS)))
        screen.longPressAt(grip.center.x, grip.center.y)
        assertFalse(screen.isLarge(), "long press on grip opens nothing")
        assertEquals(0, screen.popupCount)
        screen.longPressAt(small.center.x, small.center.y)
        assertFalse(screen.isLarge(), "long press on pill opens nothing")
        assertEquals(0, screen.popupCount)
        screen.longPressAt(options.center.x, options.center.y)
        assertFalse(screen.isLarge(), "long press on options button opens nothing")
        if (screen.popupCount > 0) screen.pressKey(Key.Escape)
        screen.close()
        scene = null

        val gif = File(folder, "anim.gif")
        writeColourGif(gif)
        app.fileStorageManager.files["${folder.path}/anim.gif"] = gif.readBytes()
        val focused = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize(800, 600)
        }
        val gifScene = TestScene {
            CompositionLocalProvider(LocalUriHandler provides handler, LocalWindowInfo provides focused) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
            }
        }.also { scene = it }
        openNote("![g](anim.gif)")
        gifScene.hoverAt(onThePicture.x, onThePicture.y)
        gifScene.waitShown("gif button", PAUSE)
        val pause = assertNotNull(gifScene.boundsOf(described(PAUSE)))
        gifScene.longPressAt(pause.center.x, pause.center.y)
        assertFalse(gifScene.isLarge(), "long press on gif's button opens nothing")
        assertEquals(0, gifScene.popupCount)
        gifScene.close()
        scene = null

        val videoScene = scene()
        openNote("![film](v.mp4)")
        videoScene.hoverAt(onThePicture.x, onThePicture.y)
        videoScene.waitShown("options", OPTIONS)
        val videoOptions = assertNotNull(videoScene.boundsOf(described(OPTIONS)))
        val barPlay = videoScene.allBoundsOf(described(PLAY)).maxBy { it.top }
        val mark = Offset((barPlay.left + videoOptions.right + 8f) / 2, (videoOptions.top - 8f + barPlay.top) / 2)
        videoScene.longPressAt(mark.x, mark.y)
        assertFalse(videoScene.isLarge(), "long press on video's round mark opens nothing")
        assertEquals(0, videoScene.popupCount)
        val barText = assertNotNull(videoScene.boundsOf(text("film")))
        videoScene.longPressAt(barText.center.x, barText.center.y)
        assertFalse(videoScene.isLarge(), "long press on video's bar opens nothing")
        assertEquals(0, videoScene.popupCount)
    }

    private val RED = 0xC82828
    private val BLUE = 0x2878C8
    private val CROP = words(Res.string.composition_menu_crop)
    private val EDIT_IN_EDITOR = words(Res.string.composition_menu_edit_in_editor)
    private val FRAME = words(Res.string.composition_crop_frame)
    private val MOVE = words(Res.string.composition_move_block)
    private val LARGE = words(Res.string.composition_large_view)
    private val CLOSE = words(Res.string.composition_large_close)
    private val NEXT = words(Res.string.composition_large_next)
    private val PREVIOUS = words(Res.string.composition_large_previous)
    private val FRAMED = words(Res.string.composition_frame_tile)
    private val PLAY = words(Res.string.composition_audio_play)
    private val PAUSE = words(Res.string.composition_audio_pause)
    private val OPEN = words(Res.string.composition_picture_open_large)
    private val GRIP = words(Res.string.composition_picture_resize)
    private val SMALL = words(Res.string.composition_picture_small)
    private val MEDIUM = words(Res.string.composition_picture_medium)
    private val LARGE_SIZE = words(Res.string.composition_picture_large)
    private val ROTATE = words(Res.string.composition_menu_rotate)
    private val OPTIONS = words(Res.string.composition_picture_options)
    private val ORIGINAL = words(Res.string.composition_picture_ratio_original)
    private val MOSAIC = words(Res.string.composition_picture_ratio_mosaic)

    private fun words(resource: StringResource) = runBlocking { getString(resource) }
}
