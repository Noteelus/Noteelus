package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GallerySide
import com.melanoxy.noteelus.data.services.galleryKindOf
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryLook
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryDialog
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.mosaicRows
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The two looks of the gallery (docs/design/files-gallery/redesign): what each shows of a file, and
// that both answer the pointer and the keys the same. The mosaic's rows and a file's words are
// rules of their own, tried alone
class FilesGalleryLooksTest {

    private val folder = Files.createTempDirectory("files-gallery-looks").toFile()
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        folder.deleteRecursively()
    }

    // ---- THE MOSAIC'S ROWS ----

    @Test
    fun aRowOfTheMosaicFillsTheWidthAndTheLastOneKeepsItsHeight() {
        val ratios = listOf(1.5f, 0.7f, 1.78f, 2.4f, 1.5f, 1f, 1.33f, 0.62f, 1.5f)
        val rows = mosaicRows(ratios, width = 800f, target = 128f, gap = 4f)
        assertEquals(ratios.size, rows.sumOf { it.ratios.size }, "every file is in a row")
        assertEquals((0 until ratios.size).toList(), rows.flatMap { (it.first..it.last).toList() }, "in their order")
        rows.dropLast(1).forEach { row ->
            assertTrue(row.isFull)
            val width = row.ratios.sumOf { (it * row.height).toDouble() } + 4f * (row.ratios.size - 1)
            assertTrue(abs(width - 800) < 0.01, "a full row is as wide as the gallery: $width")
            assertTrue(row.height in 128f * 0.6f..128f * 1.6f, "near the height asked: ${row.height}")
        }
        // Two files alone: not stretched to the width
        val short = mosaicRows(listOf(1.5f, 1f), width = 800f, target = 128f, gap = 4f).single()
        assertTrue(!short.isFull && short.height == 128f)
    }

    @Test
    fun aRowShortOfFilesWaitsWhileTheProportionsAreStillRead() {
        val ratios = listOf(1.5f, 1.5f, 1.5f, 1.5f, 1.5f)
        val complete = mosaicRows(ratios, width = 800f, target = 128f, gap = 4f)
        val waiting = mosaicRows(ratios, width = 800f, target = 128f, gap = 4f, isComplete = false)
        assertEquals(2, complete.size)
        assertEquals(1, waiting.size, "the row that more files may still join is not shown yet")
        assertEquals(complete.first().ratios, waiting.single().ratios, "and the rows before it are the same")
        assertTrue(mosaicRows(emptyList(), 800f, 128f, 4f).isEmpty())
    }

    @Test
    fun theKeysGoToTheNearestFileOfTheRowAboveOrUnder() {
        val rows = mosaicRows(listOf(1f, 1f, 1f, 1f, 1f, 1f, 2f, 2f, 2f), width = 780f, target = 128f, gap = 4f)
        val (first, second) = rows
        assertEquals(listOf(6, 3), rows.map { it.ratios.size })
        // Under the first, the third and the last of six squares: the first, the second and the last of three wide ones
        assertEquals(6, second.nearestTo(first.centreOf(0, 4f), 4f))
        assertEquals(7, second.nearestTo(first.centreOf(2, 4f), 4f))
        assertEquals(8, second.nearestTo(first.centreOf(5, 4f), 4f))
        // And back up from the wide one in the middle: one of the two squares over it
        assertTrue(first.nearestTo(second.centreOf(7, 4f), 4f) in 2..3)
    }

    // ---- A FILE'S WORDS ----

    private fun file(name: String?, stored: String, legends: List<String> = emptyList(), description: String? = null) = GalleryFile(
        storedName = stored, path = File(folder, stored).path, kind = galleryKindOf(stored), name = name, description = description,
        legends = legends, size = 1_200_000, noteCount = 2, addedAtMillis = 0, isSealed = false,
    )

    @Test
    fun aFileIsCalledByTheWordsWrittenForItRatherThanItsName() {
        // A legend that says more than the name
        assertEquals("Lisbonne au coucher du soleil", file("IMG_4821.jpg", "a.jpg", listOf("IMG_4821", "Lisbonne au coucher du soleil")).caption)
        // The picker's own legend (the name) says nothing more: the description typed, else that legend
        assertEquals("Vacances 2026", file("plage.jpg", "a.jpg", listOf("plage"), description = "Vacances 2026").caption)
        assertEquals("plage", file("plage.jpg", "a.jpg", listOf("plage")).caption)
        // A file with no row and a legend: no « image.jpg »
        assertEquals("Passeport, page 2", file(null, "a.jpg", listOf("", "Passeport, page 2")).caption)
        // Nothing written: its name, or its kind, is all the gallery has
        assertNull(file("plage.jpg", "a.jpg").caption)
        assertNull(file(null, "a.jpg", listOf(" ")).caption)
    }

    // ---- BOTH LOOKS, DRAWN ----

    private fun picture(name: String, legend: String, width: Int, height: Int): GalleryFile {
        val stored = "${java.util.UUID.randomUUID()}.jpg"
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { color = Color(0x6FA8DC); fillRect(0, 0, width, height); dispose() }
        ImageIO.write(image, "jpg", File(folder, stored))
        return file(name, stored, listOf(legend))
    }

    private fun files() = listOf(
        picture("mer.jpg", "La mer à Étretat", 1200, 400),
        picture("tour.jpg", "La tour Saint-Jacques", 500, 800),
        picture("plage.jpg", "La plage du Sud", 900, 600),
        picture("jardin.jpg", "Le jardin en mai", 900, 600),
        picture("foret.jpg", "La forêt en automne", 900, 600),
        picture("port.jpg", "Le port de Marseille", 900, 600),
        picture("marche.jpg", "Le marché de Noël", 900, 600),
        picture("carte.jpg", "Itinéraire du GR 20", 900, 600),
        file("devis.pdf", "${java.util.UUID.randomUUID()}.pdf", listOf("Devis de la cuisine")),
    )

    private fun tile(name: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$name,") } == true
    }

    private fun says(text: String): (SemanticsNode) -> Boolean = { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    private fun TestScene.settled() = repeat(12) { clockMillis += 150; renderFrame(); Thread.sleep(60) }

    private fun inTheGallery(look: GalleryLook, check: TestScene.(NoteFilesGalleryState, MutableList<List<GalleryFile>>) -> Unit) {
        val state = NoteFilesGalleryState(load = { GallerySide.Plain(files()) }, legend = MutableStateFlow(""))
        val added = mutableListOf<List<GalleryFile>>()
        TestScene(1000, 700, 1f) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(1000.dp, 700.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                        NoteFilesGalleryDialog(state = remember { state }, onBack = {}, onClose = {}, onAdd = { added += it }, onNewFiles = {}, look = look, takesKeysAtOnce = true)
                    }
                }
            }
        }.use { scene ->
            scene.settled()
            scene.check(state, added)
        }
    }

    private fun TestScene.boundsOfTile(name: String): Rect = checkNotNull(boundsOf(tile(name))) { "no tile for $name" }

    // The mosaic: each picture at its own proportions, in rows as wide as each other; its words only
    // under the pointer, under the keys or once chosen; a file with no picture says its words always
    @Test
    fun theMosaicShowsThePicturesAtTheirProportionsAndTheirWordsUnderThePointer() = inTheGallery(GalleryLook.Mosaic) { state, _ ->
        val sea = boundsOfTile("mer.jpg")
        val tower = boundsOfTile("tour.jpg")
        val beach = boundsOfTile("plage.jpg")
        assertTrue(abs(sea.width / sea.height - 2.4f) < 0.1f, "a panorama is held to 2.4: ${sea.width / sea.height}")
        assertTrue(abs(tower.width / tower.height - 0.625f) < 0.05f, "a tall picture keeps its proportions: ${tower.width / tower.height}")
        assertTrue(abs(beach.width / beach.height - 1.5f) < 0.05f, "${beach.width / beach.height}")
        assertEquals(sea.height, tower.height, "one height a row")
        // Two rows end on the same line at the right
        val rights = listOf("mer.jpg", "tour.jpg", "plage.jpg", "jardin.jpg", "foret.jpg", "port.jpg", "marche.jpg", "carte.jpg", "devis.pdf").map { boundsOfTile(it) }.groupBy { it.top }.values.map { row -> row.maxOf { it.right } }
        assertTrue(rights.size >= 2 && rights.take(2).distinct().size == 1, "the full rows are as wide as each other: $rights")
        // The words
        assertNull(boundsOf(says("La mer à Étretat")), "nothing is written over a picture at rest")
        assertTrue(boundsOf(says("Devis de la cuisine")) != null, "a card says its words")
        hoverAt(beach.center.x, beach.center.y)
        settled()
        assertTrue(boundsOf(says("La plage du Sud")) != null, "under the pointer, its legend")
        assertTrue(boundsOf(says("JPG · 1,2 Mo · 2 notes")) != null, "and its facts")
        state.toggle(state.files.first())
        settled()
        assertTrue(boundsOf(says("La mer à Étretat")) != null, "chosen, its legend stays")
    }

    // The grid: every thumbnail the same, its words and its facts under it at rest
    @Test
    fun theGridShowsEveryFileTheSameWithItsWordsUnderIt() = inTheGallery(GalleryLook.Grid) { _, _ ->
        val sizes = listOf("mer.jpg", "tour.jpg", "plage.jpg", "devis.pdf").map { boundsOfTile(it).width }
        assertTrue(sizes.max() - sizes.min() <= 1f, "one width for all, to the pixel: $sizes")
        assertTrue(boundsOf(says("La mer à Étretat")) != null && boundsOf(says("Devis de la cuisine")) != null, "the legends, not the names")
        assertNull(boundsOf(says("mer.jpg")))
        assertTrue(allBoundsOf(says("JPG · 1,2 Mo · 2 notes")).size >= 4)
    }

    // The keys in both looks: the arrows move, also from a row to the next, Space chooses, Enter adds
    @Test
    fun theKeysMoveChooseAndAddInBothLooks() {
        for (look in GalleryLook.entries) inTheGallery(look) { state, added ->
            pressKey(Key.Spacebar)
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionRight)
            pressKey(Key.Spacebar)
            pressKey(Key.DirectionLeft)
            settled()
            assertEquals(1, state.current, "$look")
            assertEquals(listOf("mer.jpg", "plage.jpg"), state.chosenFiles().map { it.name }, "$look")
            val from = boundsOfTile(checkNotNull(state.files[state.current].name))
            pressKey(Key.DirectionDown)
            settled()
            val to = boundsOfTile(checkNotNull(state.files[state.current].name))
            assertTrue(to.top > from.top && to.left < from.right && to.right > from.left, "$look: ↓ goes to the file under, $from to $to")
            pressKey(Key.DirectionUp)
            settled()
            assertEquals(from.top, boundsOfTile(checkNotNull(state.files[state.current].name)).top, "$look: ↑ comes back to the row above")
            pressKey(Key.Enter)
            settled()
            assertEquals(listOf(listOf("mer.jpg", "plage.jpg")), added.map { files -> files.map { it.name } }, "$look")
        }
    }

    // A double click adds the file at once in both looks, and a click alone chooses it or lets it go
    @Test
    fun aClickChoosesAndADoubleClickAddsInBothLooks() {
        for (look in GalleryLook.entries) inTheGallery(look) { state, added ->
            val at = boundsOfTile("plage.jpg").center
            clickAt(at.x, at.y)
            settled()
            assertEquals(listOf("plage.jpg"), state.chosenFiles().map { it.name }, "$look")
            Thread.sleep(500)
            clickAt(at.x, at.y)
            settled()
            assertTrue(state.chosen.isEmpty(), "$look: a second click later lets it go")
            Thread.sleep(500)
            val other = boundsOfTile("jardin.jpg").center
            doubleClickAt(other.x, other.y)
            settled()
            assertEquals(listOf(listOf("jardin.jpg")), added.map { files -> files.map { it.name } }, "$look")
        }
    }
}
