package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.LinkAnnotation
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_missing
import com.melanoxy.noteelus.core.resources.composition_warning_attributes_ignored
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// What the rendered pane makes of ![légende](nom.ext): a gallery, a sound, a file chip, or a file
// that is not on this device (4.14)
class AttachmentPaneTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    // Puts these files on the device, under the storage names a note holds
    private fun onTheDevice(vararg names: String) {
        names.forEach { app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/$it"] = byteArrayOf(1) }
    }

    // What the pane shows, in a few words per item
    private fun List<CompositionItem>.shown(): List<String> = mapNotNull { item ->
        when (item) {
            is CompositionItem.Text -> item.text.text.takeIf { it.isNotBlank() }?.let { "text '$it'" }
            is CompositionItem.Attachment -> with(item.uiState) {
                // A ⚠ after a file stands for the {…} it keeps and ignores
                "attachment $kind " + files.joinToString(", ") {
                    (if (kind == NoteeAttachmentKind.Gallery) it.name else "'${it.alt}' ${it.name}") + (if (it.hasIgnoredAttributes) "⚠" else "")
                }
            }
            else -> "other"
        }
    }

    // Waits for the pane to show these, and says what it shows instead if it never does
    private suspend fun assertPaneShows(vararg expected: String) {
        withTimeoutOrNull(3_000) {
            while (app.renderedItems.shown() != expected.toList()) delay(10)
        }
        assertEquals(expected.toList(), app.renderedItems.shown(), "In the rendered pane of '${app.editorText}'")
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private suspend fun textIn(locale: Locale, resource: StringResource): String {
        val default = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            return getString(resource)
        } finally {
            Locale.setDefault(default)
        }
    }

    // 67
    @Test
    fun pictureLinesThatFollowEachOtherAndPicturesOnOneLineFormOneGallery() = runBlocking {
        onTheDevice("a.jpg", "b.jpg")
        openNote("![a](a.jpg)\n![b](b.jpg)")
        assertPaneShows("attachment Gallery a.jpg, b.jpg")

        app.type("![a](a.jpg) ![b](b.jpg)")
        assertPaneShows("attachment Gallery a.jpg, b.jpg")
    }

    @Test
    fun aBlankLineEndsAGallery() = runBlocking {
        onTheDevice("a.jpg", "b.jpg")
        openNote("![a](a.jpg)\n\n![b](b.jpg)")
        assertPaneShows("attachment Gallery a.jpg", "attachment Gallery b.jpg")
    }

    // 68
    @Test
    fun aSoundIsAnAudioPlayerAPdfIsAPdfCardAndAnotherFileIsAChip() = runBlocking {
        onTheDevice("x.M4A", "x.pdf", "x.zip")
        openNote("![son](x.M4A)\n![t](x.pdf)\n![z](x.zip)")
        assertPaneShows("attachment Audio 'son' x.M4A", "attachment Pdf 't' x.pdf", "attachment File 'z' x.zip")
    }

    @Test
    fun aPictureNextToASoundOnOneLineKeepsItsGalleryAndTheSoundHasItsRow() = runBlocking {
        onTheDevice("a.jpg", "b.PNG", "s.mp3")
        openNote("![a](a.jpg) ![b](b.PNG) ![s](s.mp3)")
        assertPaneShows("attachment Gallery a.jpg, b.PNG", "attachment Audio 's' s.mp3")
    }

    // 69
    @Test
    fun attributesAfterAPictureAreKeptAndIgnoredWithAWarning() = runBlocking {
        onTheDevice("a.jpg")
        openNote("![a](a.jpg){width=50%}")
        assertPaneShows("attachment Gallery a.jpg⚠")

        // Nothing wrote into the note
        assertEquals("![a](a.jpg){width=50%}", app.editorText)
        assertEquals("{…} ignored in this version", textIn(Locale.ENGLISH, Res.string.composition_warning_attributes_ignored))
        assertEquals("{…} ignoré dans cette version", textIn(Locale.FRANCE, Res.string.composition_warning_attributes_ignored))
    }

    // 70
    @Test
    fun aFileThatIsNotOnThisDeviceShowsItsAltAndSaysSo() = runBlocking {
        openNote("![a](absent.jpg)")
        assertPaneShows("attachment Missing 'a' absent.jpg")

        assertEquals("file not on this device", textIn(Locale.ENGLISH, Res.string.composition_attachment_missing))
        assertEquals("fichier absent de cet appareil", textIn(Locale.FRANCE, Res.string.composition_attachment_missing))
    }

    @Test
    fun aMissingPictureDoesNotTakeThePicturesAroundItOutOfTheirGallery() = runBlocking {
        onTheDevice("a.jpg", "c.jpg")
        openNote("![a](a.jpg)\n![b](absent.jpg)\n![c](c.jpg)")
        assertPaneShows("attachment Gallery a.jpg", "attachment Missing 'b' absent.jpg", "attachment Gallery c.jpg")
    }

    // A name that leads out of the storage folder is never looked up
    @Test
    fun aDestinationThatLeadsOutOfTheStorageFolderIsMissing() = runBlocking {
        app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/../secret.jpg"] = byteArrayOf(1)
        app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/sub/p.jpg"] = byteArrayOf(1)
        openNote("![a](../secret.jpg)\n![b](sub/p.jpg)\n![c](..\\x.jpg)")
        assertPaneShows(
            "attachment Missing 'a' ../secret.jpg",
            "attachment Missing 'b' sub/p.jpg",
            "attachment Missing 'c' ..\\x.jpg",
        )
    }

    @Test
    fun linesAroundAnEmbedStayText() = runBlocking {
        onTheDevice("a.jpg")
        openNote("before\n![a](a.jpg)\nafter")
        assertPaneShows("text 'before'", "attachment Gallery a.jpg", "text 'after'")

        // A line of text between two pictures keeps them in two galleries
        onTheDevice("b.jpg")
        app.type("![a](a.jpg)\nbetween\n![b](b.jpg)")
        assertPaneShows("attachment Gallery a.jpg", "text 'between'", "attachment Gallery b.jpg")
    }

    @Test
    fun anEmbedInsideAnotherTextIsShownAsTyped() = runBlocking {
        onTheDevice("a.jpg")
        openNote("see ![a](a.jpg) here\n![a](a.jpg) and more")
        assertPaneShows("text 'see ![a](a.jpg) here\n![a](a.jpg) and more'")
    }

    @Test
    fun aWebPictureIsALink() = runBlocking {
        openNote("![la plage](https://example.com/p.jpg)")
        assertPaneShows("text 'la plage'")
        val links = (app.renderedItems.single() as CompositionItem.Text).text.getLinkAnnotations(0, 8)
        assertEquals("https://example.com/p.jpg", (links.single().item as LinkAnnotation.Url).url)
    }

}
