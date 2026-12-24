package com.melanoxy.noteelus.app.pane

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogSteps
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.ImageTextReader
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.image_text_failed
import com.melanoxy.noteelus.core.resources.image_text_insert
import com.melanoxy.noteelus.core.resources.image_text_not_inserted
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Extraire le texte, on a picture of a note: what the reader is given, and what the note becomes
class ExtractTextTest {

    private var answer: () -> String = { "" }
    private val given = mutableListOf<Pair<Int, Int>>()
    private val reader = object : ImageTextReader {
        override suspend fun read(picture: ByteArray): String {
            val image = ImageIO.read(picture.inputStream())
            given += image.width to image.height
            return answer()
        }
    }
    private val app = EditorTestApp(imageTextReader = reader)

    init {
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
        val png = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        for (name in listOf("q.png", "r.png")) app.fileStorageManager.files["${app.fileStorageManager.folder}/$name"] = png
    }

    @AfterTest
    fun close() = app.close()

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the picture is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    // Opens the dialog of the note's first picture and draws it
    private suspend fun extracting(block: suspend TestScene.(isClosed: () -> Boolean) -> Unit) {
        val pictures = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().first().uiState
        app.ui { pictures.onExtractText!!(pictures.files.first()) }
        val dialog = app.noteeManager.dialogs.last()
        var isClosed by mutableStateOf(false)
        TestScene { NoteeTheme { if (!isClosed) dialog.wholeContent!!(NoteeDialogSteps { isClosed = it == null }) } }.use { it.block { isClosed } }
    }

    private fun shows(text: String): (SemanticsNode) -> Boolean =
        { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    @Test
    fun theTextReadGoesUnderThePictureAsItIsInOneStepOfAnnuler() = runBlocking {
        val note = "Avant\n\n![Ticket](q.png)\n![Verso](r.png)\nSuite\n\nFin"
        openNote(note)
        answer = { "# 12\n* pain\n" }
        val insert = getString(Res.string.image_text_insert)
        extracting { isClosed ->
            app.waitUntil("the text is shown to be read again") { textFields.any { it.first == "# 12\n* pain" } }
            assertEquals(note, app.editorText, "nothing is written before the owner says so")
            clickOn(shows(insert))
            app.waitUntil("the dialog is closed") { isClosed() }
        }
        // Under the two pictures, which stay side by side
        app.waitForEditorText("Avant\n\n![Ticket](q.png)\n![Verso](r.png)\n\n\\# 12\n\\* pain\n\nSuite\n\nFin")
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    @Test
    fun thePictureIsReadTurnedAndCutAsTheNoteShowsIt() = runBlocking {
        openNote("![Ticket](q.png){crop=0,0,50,100 rot=90}")
        extracting { app.waitUntil("the picture is read") { given.isNotEmpty() } }
        // 400 × 200, turned then cut to the left half
        assertEquals(listOf(100 to 400), given)
    }

    @Test
    fun aPictureThatCannotBeReadSaysSoAndANoteThatChangedKeepsTheText() = runBlocking {
        openNote("![Ticket](q.png)")
        answer = { error("no") }
        val failed = getString(Res.string.image_text_failed)
        extracting { app.waitUntil("the failure is said") { texts.any { it.first == failed } } }

        answer = { "Total 12 €" }
        val insert = getString(Res.string.image_text_insert)
        val notInserted = getString(Res.string.image_text_not_inserted)
        extracting { isClosed ->
            app.waitUntil("the text is shown") { textFields.any { it.first == "Total 12 €" } }
            // The picture goes while the dialog is open, as by another device
            app.type("Autre chose")
            app.waitForEditorText("Autre chose")
            clickOn(shows(insert))
            app.waitUntil("the refusal is said") { texts.any { it.first == notInserted } }
            assertTrue(!isClosed() && textFields.any { it.first == "Total 12 €" }, "the text can still be copied")
        }
        assertEquals("Autre chose", app.editorText)
    }
}
