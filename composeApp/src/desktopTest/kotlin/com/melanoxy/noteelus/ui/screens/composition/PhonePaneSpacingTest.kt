package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_picture_medium
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// The pane of a phone, drawn with a finger's measures at a phone's width: two yes/no fields in a row
// have the air of any two fields, and a picture's size chips hide nothing under it
class PhonePaneSpacingTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("phone-pane").toFile()
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }

    init {
        app.fileStorageManager.folder = folder.path
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { color = java.awt.Color(200, 40, 40); fillRect(0, 0, 400, 200); dispose() }
        val file = File(folder, "q.png")
        ImageIO.write(image, "png", file)
        app.fileStorageManager.files["${folder.path}/q.png"] = file.readBytes()
    }

    @AfterTest
    fun close() {
        app.close()
        folder.deleteRecursively()
    }

    private fun phone(width: Int) = TestScene(width, 700) {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = true) }
        }
    }

    private suspend fun open(scene: TestScene, note: String, shown: String) {
        val (explorerFolder, notes) = app.folder("Folder $shown", "Note" to note)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane shows $shown") { scene.texts.any { it.first == shown } }
        app.settle()
        scene.renderFrame()
    }

    private fun yesNoGap(width: Int) = runBlocking {
        val note = "::var[Billets réservés ?]{billets=true}\n::var[Pâte faite maison ?]{pate=true}\n::var[Prénom]{prenom=Léa}"
        phone(width).use { scene ->
            open(scene, note, "PRENOM :")
            val top = { label: String -> scene.texts.first { it.first == label }.second.top }
            top("PATE :") - top("BILLETS :")
        }
    }

    // The control is about 37 dp high: without a text field's air round it, two in a row nearly touch
    @Test
    fun twoYesNoFieldsInARowAreSpacedAsFieldsAt400() {
        val gap = yesNoGap(400)
        assertTrue(gap >= 60f, "two yes/no fields are $gap apart")
    }

    @Test
    fun twoYesNoFieldsInARowAreSpacedAsFieldsAt360() {
        val gap = yesNoGap(360)
        assertTrue(gap >= 90f, "two yes/no fields under their names are $gap apart")
    }

    @Test
    fun aPicturesSizeChipsHideNothingUnderIt() = runBlocking {
        val medium = getString(Res.string.composition_picture_medium)
        phone(400).use { scene ->
            open(scene, "![a](q.png)\n\nAprès", "Après")
            app.waitUntil("the picture is drawn") { app.renderedItems.any { it is CompositionItem.Attachment } }
            app.settle()
            val after = scene.texts.first { it.first == "Après" }.second
            val at = Offset(200f, after.top - 60f)
            scene.touch(listOf(at, at))
            scene.clockMillis += 1_000
            scene.renderFrame()
            app.waitUntil("the chips show") {
                scene.clockMillis += 100
                scene.renderFrame()
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == medium } == true }.isNotEmpty()
            }
            val chip = assertNotNull(scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == medium } == true }.firstOrNull())
            val stillAfter = scene.texts.first { it.first == "Après" }.second
            assertTrue(chip.bottom <= stillAfter.top, "the chips cover the next block: $chip over $stillAfter")
        }
    }
}
