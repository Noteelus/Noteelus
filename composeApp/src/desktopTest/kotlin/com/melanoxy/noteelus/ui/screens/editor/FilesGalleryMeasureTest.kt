package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_gallery_back
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_new_files
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_old_files
import noteelus.composeapp.generated.resources.toolbar_media
import org.jetbrains.compose.resources.getString
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTime

// The gallery with 2,000 files (docs/design/files-gallery.md): 2,000 pictures of 640 × 480 on the
// disk, 500 notes of about 4 KB naming four each, their rows. What it costs to list them, to show
// the gallery's first frame once the button is clicked, to scroll it from top to bottom, and the
// memory Coil keeps of the thumbnails decoded at their shown size. Numbers printed as MEASURE
class FilesGalleryMeasureTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val folder = Files.createTempDirectory("files-gallery-measure").toFile()
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() {
        Locale.setDefault(Locale.FRANCE)
        app.fileStorageManager.folder = folder.path
    }

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        app.close()
        folder.deleteRecursively()
    }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun TestScene.tileCount(): Int =
        allBoundsOf { it.config.getOrNull(SemanticsProperties.ToggleableState) != null && it.config.getOrNull(SemanticsProperties.ContentDescription) != null }.size

    @Test
    fun twoThousandFilesOpenAtOnceAndScroll() = runBlocking {
        // The files: a picture each, its colour its own, as the picker stores them, with their rows
        val names = List(2_000) { "${UUID.randomUUID()}.jpg" }
        val image = BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB)
        names.forEachIndexed { index, name ->
            image.createGraphics().apply {
                color = Color(Color.HSBtoRGB(index / 2_000f, 0.5f, 0.85f))
                fillRect(0, 0, 640, 480)
                color = Color.WHITE
                fillOval(100 + index % 300, 80, 200, 200)
                dispose()
            }
            val file = File(folder, name)
            ImageIO.write(image, "jpg", file)
            app.fileStorageManager.files["${folder.path}/$name"] = byteArrayOf(0) // listed with the others; Coil reads the disk
        }
        val dao = app.database.documentFileDao()
        names.forEachIndexed { index, name ->
            dao.upsert(DocumentFileEntity(filePath = "${folder.path}/$name", fileName = "photo-$index.jpg", fileExtension = "jpg", fileSize = 30_000))
        }
        val text = "Un paragraphe de texte pour remplir la note comme une vraie. ".repeat(60)
        val notes = names.chunked(4).mapIndexed { index, four ->
            "Note $index" to (text + "\n\n" + four.joinToString(" ") { "![photo]($it)" } + "\n")
        }
        val (_, made) = app.folder("Photos", *notes.toTypedArray())
        app.folder("Ici", "Ici" to "Texte")

        // The listing alone, off the main thread
        val listing = measureTime { check(app.noteFiles.gallery.filesFor(null, null, "Texte")?.files?.size == 2_000) }
        println("MEASURE gallery listing of 2,000 files named by ${made.size} notes: ${listing.inWholeMilliseconds} ms")

        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            val ici = app.liveNotes().single { it.title == "Ici" }
            app.noteRepository.noteEditorSession.openNote(ici.id)
            app.waitForEditorText("Texte")
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
            val add = getString(Res.string.dialog_box_confirm_add_new_files)
            app.waitUntil("the first step") { screen.boundsOf(hasText(add)) != null }
            app.settle()

            // From the click to the first frame with its files
            val back = getString(Res.string.a11y_gallery_back)
            val firstFrame = measureTime {
                screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_old_files)))
                app.waitUntil("the gallery's files show", 10_000) { screen.tileCount() > 0 }
            }
            check(screen.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(back) == true } != null)
            println("MEASURE gallery first frame with its files, 2,000 files: ${firstFrame.inWholeMilliseconds} ms (${screen.tileCount()} tiles composed)")

            // The wheel from top to bottom, each frame drawn by the test
            screen.isDrawnByTheTestOnly = true
            val frames = mutableListOf<Long>()
            repeat(240) {
                screen.wheelAt(400f, 330f, deltaY = 6f)
                frames += measureTime { screen.renderFrame() }.inWholeMicroseconds
            }
            screen.isDrawnByTheTestOnly = false
            app.settle()
            val sorted = frames.sorted()
            println("MEASURE gallery wheel, 240 steps: median ${sorted[sorted.size / 2] / 1000.0} ms, 95th ${sorted[sorted.size * 95 / 100] / 1000.0} ms, longest ${sorted.last() / 1000.0} ms a frame")

            // What Coil keeps of the thumbnails, decoded at their shown size
            val cache = SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache
            println("MEASURE gallery thumbnails in Coil's memory cache after the scroll: ${(cache?.size ?: 0) / 1024} KB of ${(cache?.maxSize ?: 0) / 1024 / 1024} MB")

            assertTrue(firstFrame.inWholeMilliseconds < 5_000, "the gallery opens at once")
        }
    }
}
