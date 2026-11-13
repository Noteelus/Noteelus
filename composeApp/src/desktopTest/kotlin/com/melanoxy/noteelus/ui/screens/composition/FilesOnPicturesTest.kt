package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_move_block
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Files dragged from the system over the pane's pictures (docs/design/pane-pictures.md): over a
// picture or a gallery the accent line shows where they would join it, on the left or the right
// half of the picture under the pointer, and the drop writes them there; between blocks they land
// where the pane's line shows, consecutive pictures as one mosaic. A test cannot drag from the
// Finder: it moves the drag over the pane's blocks as the system's drop does
class FilesOnPicturesTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("files-on-pictures").toFile()
    private val dropped = Files.createTempDirectory("files-dropped").toFile()

    // Wide pictures, 2:1, each of its own colour
    private val colours = mapOf(
        "q.png" to java.awt.Color(40, 90, 200),
        "r.png" to java.awt.Color(210, 40, 40),
        "s.png" to java.awt.Color(40, 170, 60),
        "t.png" to java.awt.Color(230, 200, 30),
    )

    init {
        app.fileStorageManager.folder = folder.path
        colours.forEach { (name, colour) ->
            val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            graphics.color = colour
            graphics.fillRect(0, 0, 400, 200)
            graphics.dispose()
            ImageIO.write(image, "png", File(dropped, name))
        }
        // q.png is in the note already
        File(dropped, "q.png").copyTo(File(folder, "q.png"))
        app.fileStorageManager.files["${folder.path}/q.png"] = File(folder, "q.png").readBytes()
    }

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private var blocks: PaneBlocks? = null

    // Tall enough for a title, two paragraphs and a mosaic of three wide pictures
    private val scene = TestScene(width = 800, height = 1000) {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler, LocalPaneBlocksTaker provides { blocks = it }) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
        folder.deleteRecursively()
        dropped.deleteRecursively()
    }

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        settled()
    }

    // Decoded and laid out, as a hand finds them
    private suspend fun settled() = repeat(4) { app.settle(); scene.renderFrame(); Thread.sleep(100) }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private fun file(name: String) = PlatformFile(File(dropped, name))

    private suspend fun stored(name: String): String =
        app.joinedFiles().first { it.fileName == name }.filePath.substringAfterLast('/')

    private fun boundsOfText(value: String): Rect = scene.texts.first { it.first == value }.second

    // The blocks of the pane's own list, which the files land between
    private val keys get() = app.renderedItems.filterNot { it.isAnEmptyLine }.map { it.key }

    private val list: LayoutCoordinates get() = requireNotNull(blocks?.listCoordinates)

    // The files dragged to a point of the scene, as the system's drag tells the pane
    private suspend fun dragFilesTo(at: Offset) {
        app.ui { requireNotNull(blocks).dragFilesTo(keys, list.windowToLocal(at)) }
        scene.renderFrame()
    }

    private fun dropFiles(): FilesLanding {
        var landing: FilesLanding? = null
        app.ui { landing = requireNotNull(blocks).dropFiles() }
        return requireNotNull(landing)
    }

    // The pictures of the pane, as targets of a drop, once laid out
    private suspend fun target(): PaneGalleryTarget {
        app.waitUntil("the pictures are a place to drop on") { scene.renderFrame(); blocks?.galleries?.values?.singleOrNull()?.coordinates()?.isAttached == true }
        return requireNotNull(blocks).galleries.values.single()
    }

    // A point of the pictures' box, given in its own pixels, in the scene
    private fun PaneGalleryTarget.inScene(x: Float, y: Float): Offset = requireNotNull(coordinates()).positionInRoot() + Offset(x, y)

    private fun close(a: Color, b: Color) = abs(a.red - b.red) < 0.08f && abs(a.green - b.green) < 0.08f && abs(a.blue - b.blue) < 0.08f

    private val accent = lightNoteeColors().accent

    // ---- OVER A PICTURE ----

    @Test
    fun overAPictureTheAccentLineShowsWhereTheFilesJoinItAndTheDropWritesThemThere() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=30%}\n\nAprès"
        openNote(note)
        val picture = target()
        val size = requireNotNull(picture.coordinates()).size
        val edge = picture.inScene(size.width - 1f, size.height / 2f)
        val blue = scene.colorAt(edge.x.toInt(), edge.y.toInt())
        assertTrue(!close(blue, accent), "the picture's own edge, before any drag")

        // The right half: after it, the accent line at its right edge, no line between the blocks
        dragFilesTo(picture.inScene(size.width * 0.75f, size.height / 2f))
        assertEquals(1, picture.joinAt)
        assertNull(blocks?.drag?.landing, "no landing line while the files are over the picture")
        assertTrue(close(scene.colorAt(edge.x.toInt(), edge.y.toInt()), accent), "the accent line at the picture's right edge")
        // Nor a few frames later, when the pane's scroll under the drag has looked at its line again
        repeat(5) { scene.renderFrame(); Thread.sleep(20) }
        assertNull(blocks?.drag?.landing, "no landing line comes back over the picture")

        // The left half: before it
        dragFilesTo(picture.inScene(size.width * 0.25f, size.height / 2f))
        assertEquals(0, picture.joinAt)

        // Off the picture, in the gap over « Après »: the pane's line again, and none in the picture
        dragFilesTo(Offset(400f, boundsOfText("Après").top - 4f))
        assertNull(picture.joinAt)
        assertEquals(keys.indexOf(app.renderedItems.last().key), blocks?.drag?.landing)
        assertTrue(close(scene.colorAt(edge.x.toInt(), edge.y.toInt()), blue), "the accent line went")

        // Back on the right half, and dropped: a gallery of two, in one step
        dragFilesTo(picture.inScene(size.width * 0.75f, size.height / 2f))
        val landing = dropFiles()
        assertNull(picture.joinAt)
        assertNull(blocks?.drag)
        app.ui { app.editorViewModel.dropFiles(listOf(file("r.png")), app.compositionViewModel.fileDropPlaceOn(assertNotNull(landing.pictures), landing.at)) }
        app.waitUntil("r is stored") { app.joinedFiles().size == 1 }
        app.waitForEditorText("Avant\n\n![a](q.png){w=30%} ![r](${stored("r.png")})\n\nAprès")
        undo(note)
    }

    // A drag that leaves the pane leaves no accent line behind
    @Test
    fun aDragThatLeavesThePaneLeavesNoLine() = runBlocking {
        openNote("Avant\n\n![a](q.png){w=30%}\n\nAprès")
        val picture = target()
        val size = requireNotNull(picture.coordinates()).size
        dragFilesTo(picture.inScene(size.width * 0.75f, size.height / 2f))
        assertEquals(1, picture.joinAt)
        app.ui { requireNotNull(blocks).endFilesDrag() }
        assertNull(picture.joinAt)
        assertNull(blocks?.drag)
    }

    // ---- BETWEEN BLOCKS ----

    // Three pictures dropped between two paragraphs: one gallery, drawn as a mosaic of three in
    // which each of them shows
    // Inside an open section the files land between its own blocks, its landing line at the
    // section's indent, and under its last block they stay inside it
    @Test
    fun filesDroppedInsideASectionLandBetweenItsBlocks() = runBlocking {
        val note = "Avant\n\n:::details[Section]{open}\nUn\n\nDeux\n:::\n\nAprès"
        openNote(note)
        app.waitUntil("the section shows its blocks") { scene.renderFrame(); scene.texts.any { it.first == "Deux" } }
        settled()
        val un = boundsOfText("Un")
        val deux = boundsOfText("Deux")
        // In the gap between « Un » and « Deux »
        dragFilesTo(Offset(un.center.x, (un.bottom + deux.top) / 2))
        val drag = requireNotNull(blocks?.drag)
        assertTrue(drag.groupId.isNotEmpty(), "the files are over the section's own list")
        assertEquals(1, drag.landing, "between its two blocks")
        // The landing line starts at the section's indent, not at the pane's left
        val line = ImageIO.read(ByteArrayInputStream(scene.png()))
        val y = ((un.bottom + deux.top) / 2).toInt()
        val accent = (un.left.toInt() - 40..un.right.toInt()).firstOrNull { x ->
            // The theme's accent, an orange
            (y - 3..y + 3).any { yy -> val c = java.awt.Color(line.getRGB(x, yy)); c.red > 200 && c.green < 180 && c.blue < 160 }
        }
        assertTrue(accent != null && accent >= un.left - 4f, "the line starts at the section's text at ${un.left}, at $accent")
        val landing = dropFiles()
        app.ui { app.editorViewModel.dropFiles(listOf(file("r.png")), app.compositionViewModel.fileDropPlace(landing.beforeKey, landing.afterKey)) }
        app.waitUntil("r is stored") { app.joinedFiles().size == 1 }
        val r = stored("r.png")
        app.waitForEditorText("Avant\n\n:::details[Section]{open}\nUn\n\n![r]($r)\n\nDeux\n:::\n\nAprès")
        undo(note)
        settled()

        // Over the lower half of its last block: under it, still in the section
        val last = boundsOfText("Deux")
        dragFilesTo(Offset(last.center.x, last.bottom - 2f))
        val under = dropFiles()
        assertEquals(null, under.beforeKey)
        app.ui { app.editorViewModel.dropFiles(listOf(file("s.png")), app.compositionViewModel.fileDropPlace(under.beforeKey, under.afterKey)) }
        app.waitUntil("s is stored") { app.joinedFiles().size == 2 }
        val s = stored("s.png")
        app.waitUntil("s is in the section, the note is ${app.editorText}") {
            app.editorText.startsWith("Avant\n\n:::details[Section]{open}\nUn\n\nDeux\n\n![s]($s)\n") && app.editorText.endsWith(":::\n\nAprès")
        }
    }

    @Test
    fun threePicturesDroppedBetweenTwoParagraphsDrawAsAMosaicOfThree() = runBlocking {
        openNote("Avant\n\nAprès")
        app.waitUntil("the pane shows two paragraphs") { scene.renderFrame(); scene.texts.any { it.first == "Après" } }
        dragFilesTo(Offset(400f, boundsOfText("Après").top - 4f))
        val landing = dropFiles()
        assertEquals(keys.last(), landing.beforeKey)
        app.ui { app.editorViewModel.dropFiles(listOf(file("r.png"), file("s.png"), file("t.png")), app.compositionViewModel.fileDropPlace(landing.beforeKey)) }
        app.waitUntil("the three are stored") { app.joinedFiles().size == 3 }
        app.waitForEditorText("Avant\n\n![r](${stored("r.png")}) ![s](${stored("s.png")}) ![t](${stored("t.png")})\n\nAprès")
        app.waitUntil("one gallery of three") { app.renderedItems.filterIsInstance<CompositionItem.Attachment>().singleOrNull()?.uiState?.files?.size == 3 }
        settled()

        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        val counts = colours.filterKeys { it != "q.png" }.mapValues { (_, colour) ->
            var count = 0
            for (y in 0 until image.height step 2) for (x in 0 until image.width step 2) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                if (abs(r - colour.red) < 12 && abs(g - colour.green) < 12 && abs(b - colour.blue) < 12) count++
            }
            count
        }
        // A tile of the smallest of three wide pictures in 768 points is over 180 by 90
        assertTrue(counts.values.all { it > 180 * 90 / 4 }, "each picture of the three shows: $counts")
        val tiles = requireNotNull(blocks).galleries.values.single().slots()
        assertEquals(3, tiles.size)
    }

    // ---- A REAL SEQUENCE ----

    private val handle = runBlocking { getString(Res.string.composition_move_block) }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    // Two paragraphs typed with three empty lines between them, two pictures dropped between them,
    // a third added beside the second, the third dragged to the first place, the mosaic moved above
    // the first paragraph by its handle; then Annuler, step by step: each step is the note's text
    @Test
    fun typeDropAddBesideReorderMoveThenUndoEachStep() = runBlocking {
        val start = "# Voyage"
        openNote(start)
        app.waitUntil("the title is drawn") { scene.renderFrame(); scene.texts.any { it.first == "Voyage" } }
        scene.clickAt(400f, 600f)
        app.waitUntil("an empty paragraph has the focus") { scene.renderFrame(); scene.focusedFieldText == "" }
        scene.typeText("Un")
        repeat(4) { scene.pressKey(Key.Enter) }
        scene.typeText("Deux")
        val typed = "# Voyage\n\nUn\n\n\n\nDeux"
        app.waitForEditorText(typed)
        settled()
        // Elsewhere, so that the pane reads two paragraphs and their two empty lines
        scene.clickAt(400f, 900f)
        app.waitUntil("the pane shows two paragraphs and two empty lines") {
            scene.renderFrame()
            app.renderedItems.count { it.isAnEmptyLine } == 2 && scene.texts.any { it.first == "Deux" }
        }
        settled()

        // Two pictures dropped over « Deux »: under the empty lines, one empty line over « Deux »
        dragFilesTo(Offset(400f, boundsOfText("Deux").top - 4f))
        val landing = dropFiles()
        app.ui { app.editorViewModel.dropFiles(listOf(file("r.png"), file("s.png")), app.compositionViewModel.fileDropPlace(landing.beforeKey)) }
        app.waitUntil("r and s are stored") { app.joinedFiles().size == 2 }
        val r = stored("r.png")
        val s = stored("s.png")
        val withTwo = "# Voyage\n\nUn\n\n\n\n![r]($r) ![s]($s)\n\nDeux"
        app.waitForEditorText(withTwo)
        settled()

        // « Ajouter une image à côté » of s, as its menu does once the file dialog gave t
        val gallery = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().single().uiState
        val write = assertNotNull(gallery.onAddBeside).invoke(gallery.files[1])
        app.ui { app.editorViewModel.joinFilesBeside(write) }
        app.ui { app.joinFiles(File(dropped, "t.png")) }
        app.waitUntil("t is stored") { app.joinedFiles().size == 3 }
        val t = stored("t.png")
        val added = "# Voyage\n\nUn\n\n\n\n![r]($r) ![s]($s) ![t]($t)\n\nDeux"
        app.waitForEditorText(added)
        settled()

        // t dragged from its tile to the first one
        val mosaic = target()
        app.waitUntil("the mosaic has three tiles") { scene.renderFrame(); mosaic.slots().size == 3 }
        val tiles = mosaic.slots()
        val third = mosaic.inScene(tiles[2].center.x, tiles[2].center.y)
        val first = mosaic.inScene(tiles[0].center.x, tiles[0].center.y)
        scene.drag(listOf(third, third - Offset(0f, 30f), first), steps = 15)
        val reordered = "# Voyage\n\nUn\n\n\n\n![t]($t) ![r]($r) ![s]($s)\n\nDeux"
        app.waitForEditorText(reordered)
        settled()

        // The mosaic by its handle, above « Un »: it leaves the larger gap, the three empty lines,
        // between « Un » and « Deux », and lands with one empty line
        scene.hoverAt(first.x, first.y)
        app.waitUntil("the mosaic's handle shows") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.allBoundsOf(isDescribed(handle)).size == 1
        }
        val grip = scene.allBoundsOf(isDescribed(handle)).single()
        scene.drag(grip.center.x, grip.center.y, grip.center.x, boundsOfText("Un").top - 4f, steps = 20)
        val moved = "# Voyage\n\n![t]($t) ![r]($r) ![s]($s)\n\nUn\n\n\n\nDeux"
        app.waitForEditorText(moved)

        undo(reordered)
        undo(added)
        undo(withTwo)
        undo(typed)
        undo(start)
    }
}
