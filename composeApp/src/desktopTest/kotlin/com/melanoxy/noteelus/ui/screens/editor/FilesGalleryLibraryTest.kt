package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GalleryKind
import com.melanoxy.noteelus.data.services.GallerySide
import com.melanoxy.noteelus.notee.format.StoredAttachment
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.insertAttachments
import com.melanoxy.noteelus.ui.components.actionStateItems
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryLibrary
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryTag
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesLibraryDialog
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.toggled
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_gallery_back
import noteelus.composeapp.generated.resources.a11y_gallery_close
import noteelus.composeapp.generated.resources.a11y_gallery_file_actions
import noteelus.composeapp.generated.resources.a11y_gallery_file_menu
import noteelus.composeapp.generated.resources.action_item_files
import noteelus.composeapp.generated.resources.composition_large_close
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_new_files
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_old_files
import noteelus.composeapp.generated.resources.gallery_filter_all
import noteelus.composeapp.generated.resources.gallery_library_import_files
import noteelus.composeapp.generated.resources.gallery_library_status_standalone
import noteelus.composeapp.generated.resources.gallery_library_title
import noteelus.composeapp.generated.resources.lan_send_disk_file_menu
import noteelus.composeapp.generated.resources.lan_send_disk_file_no_peers
import noteelus.composeapp.generated.resources.lan_send_menu
import noteelus.composeapp.generated.resources.lan_send_no_peers
import noteelus.composeapp.generated.resources.toolbar_media
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// « Fichiers » (docs/design/files-gallery.md, « The library »), through the real App: the action
// bar's entry opens the gallery as a library over every file of the notes; a click chooses, a held
// press or Enter opens a picture large and the arrows walk the pictures shown; the notes that use a
// file chosen lead to them; « Ajouter à la note ouverte » is there only with a note open, and
// writes what the picker writes; the tags the app gives narrow the files by their rule; and the
// way in through « Joindre des fichiers » is as it was
class FilesGalleryLibraryTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        app.close()
    }

    private fun scene() = TestScene { App(AppConfiguration(900.dp, 640.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun described(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text == label } == true }

    private suspend fun stored(name: String, content: String = name, place: NotePlace? = null): String =
        app.noteFiles.batch(null, place, null).store(name, name.substringAfterLast('.'), content.encodeToByteArray()).storedName

    private suspend fun TestScene.showTheAnimationsToTheEnd() {
        app.settle()
        clockMillis += 5_000
        app.settle()
        renderFrame()
    }

    private suspend fun TestScene.isLibraryShown() = boundsOf(described(getString(Res.string.a11y_gallery_close))) != null

    private suspend fun TestScene.isLargeShown() = boundsOf(described(getString(Res.string.composition_large_close))) != null

    // The entry, as the action bar's button sends it
    private suspend fun TestScene.openTheLibrary() {
        app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenFilesLibrary) }
        app.waitUntil("the library is shown") { isLibraryShown() }
        showTheAnimationsToTheEnd()
    }

    // The files of the mosaic, each by what a screen reader says of it (the tags are checkboxes too)
    private fun isATile(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
            "utilisé dans" in it || "non utilisé" in it || "dans Fichiers" in it
        } == true

    private fun TestScene.tiles(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            if (isATile(node)) found += node.config[SemanticsProperties.ContentDescription].joinToString()
            false
        }
        return found
    }

    private fun tileNamed(name: String): (SemanticsNode) -> Boolean = { node ->
        isATile(node) && node.config[SemanticsProperties.ContentDescription].any { it.startsWith("$name,") }
    }

    private fun tag(name: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$name, étiquette donnée par l'application") } == true
    }

    private suspend fun TestScene.clickTile(name: String) {
        clickOn(tileNamed(name))
        app.settle()
    }

    private fun pickerText(before: String, vararg files: StoredAttachment): String =
        TextAndSelection(before, TextRange(0)).insertAttachments(files.toList()).text

    private val addWords = "Ajouter à la note ouverte"

    // ---- THE ENTRY, WITH NO NOTE OPEN ----

    // The bars' item sends the action; the action shows the library: every file the live notes name,
    // each with its notes. With no note open there is no « Ajouter à la note ouverte », chosen or
    // not; a note of a file chosen is a way to it, and the library closes on it
    @Test
    fun theEntryOpensTheLibraryAndWithNoNoteOpenItOnlyLeadsToTheNotes() = runBlocking {
        val plage = stored("plage.png", "plage")
        delay(5)
        val devis = stored("devis.pdf", "devis")
        val seul = stored("seul.png", "seul") // no note names it: not in the library
        val (_, notes) = app.folder(
            "Projets",
            "Vacances" to "Texte des vacances\n\n![Plage de Biarritz]($plage)",
            "Bureau" to "![devis]($devis)\n\n![plage]($plage)",
        )
        // What the bars' item sends
        val sent = mutableListOf<ActionBarAction>()
        actionStateItems { sent += it }.single { it.isAPlace && it.labelResourceId == Res.string.action_item_files }.onClick!!()
        assertEquals(listOf<ActionBarAction>(ActionBarAction.OpenFilesLibrary), sent)

        scene().use { screen ->
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            screen.showTheAnimationsToTheEnd()
            // Closed: nothing of it is composed
            assertFalse(screen.isLibraryShown())
            assertTrue(screen.tiles().isEmpty())

            // The left bar's own button: last, at the bar's foot, under every action on the note
            val entry = checkNotNull(screen.boundsOf(described("Fichiers"))) { "the bar's « Fichiers »" }
            val share = checkNotNull(screen.boundsOf(described("Partager")))
            assertTrue(entry.top > share.bottom + 100, "at the foot of the bar, apart from the actions: $entry under $share")
            assertTrue(entry.bottom > 640 - 120, "at the foot of the window")
            screen.clickAt(entry.center.x, entry.center.y)
            app.waitUntil("the library is shown") { screen.isLibraryShown() }
            screen.showTheAnimationsToTheEnd()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            val tiles = screen.tiles()
            assertTrue(tiles.any { it.startsWith("Plage de Biarritz, plage.png, image, utilisé dans 2 notes") }, tiles.toString())
            assertTrue(tiles.any { it.startsWith("devis.pdf, fichier, utilisé dans 1 note") }, tiles.toString())
            assertTrue(tiles.any { it.startsWith("seul.png, image, non utilisé") }, tiles.toString())
            assertTrue(screen.texts.any { it.first == getString(Res.string.gallery_library_title) })
            assertTrue(screen.texts.any { it.first == "3 fichiers · 1 non utilisé" }, screen.texts.map { it.first }.toString())
            assertNotNull(screen.boundsOf(tag("Non utilisés")))
            assertNull(screen.boundsOf(described(getString(Res.string.a11y_gallery_back))), "no way back to a first step: it is not the picker")
            assertTrue(seul.isNotEmpty())

            // Deleting the 0-note remnant via the confirmation dialog removes it and refreshes the library
            screen.clickTile("seul.png")
            app.waitUntil("delete remnant button appears") { screen.boundsOf(hasText("Supprimer le reliquat")) != null }
            screen.clickOn(hasText("Supprimer le reliquat"))
            app.waitUntil("confirmation dialog shown") { screen.texts.any { it.first == "Supprimer ce fichier reliquat ?" } }
            screen.clickOn(hasText("Supprimer"))
            app.waitUntil("remnant deleted and library reloaded") { screen.tiles().size == 2 }
            assertFalse(app.fileStorageManager.fileExists("${app.fileStorageManager.getStoragePath()}/$seul"))

            // Chosen: its notes, and no button, a draft being no note
            screen.clickTile("Plage de Biarritz")
            app.waitUntil("its notes are listed") { screen.texts.any { it.first == "Vacances" } && screen.texts.any { it.first == "Bureau" } }
            assertTrue(screen.texts.any { it.first == "Utilisé dans 2 notes :" }, screen.texts.map { it.first }.toString())
            assertTrue(screen.texts.none { it.first.startsWith("Ajouter") }, "never a button that has no note to write into")

            // To the note « Vacances »
            screen.clickOn(hasText("Vacances"))
            app.waitForEditorText("Texte des vacances\n\n![Plage de Biarritz]($plage)")
            app.waitUntil("the library closed") { !screen.isLibraryShown() }
            assertEquals(notes.single { it.title == "Vacances" }.id, app.editorViewModel.editorUiState.editorStateFlow.value.noteId)
        }
    }

    // The phone drawer's icon, beside the gear: it says « Fichiers » to a screen reader and sends the
    // action; and the drawer's panel keeps its action cells without duplicating Fichiers
    @Test
    fun theDrawersIconSaysItsNameAndSendsTheAction() {
        val sent = mutableListOf<ActionBarAction>()
        TestScene(320, 300) {
            com.melanoxy.noteelus.ui.theme.NoteeTheme {
                androidx.compose.foundation.layout.Column {
                    val items = androidx.compose.runtime.remember { actionStateItems { sent += it } }
                    com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon(items)
                    com.melanoxy.noteelus.ui.components.items.actionBar.ActionPanel(actionStateItems = items)
                }
            }
        }.use { screen ->
            screen.renderFrame()
            val icon = checkNotNull(screen.boundsOf(described("Fichiers"))) { "the icon says « Fichiers »" }
            assertEquals(1, screen.allBoundsOf(described("Fichiers")).size, "no cell of the grid for it")
            assertNotNull(screen.boundsOf(described("Partager")))
            screen.clickAt(icon.center.x, icon.center.y)
            assertEquals(listOf<ActionBarAction>(ActionBarAction.OpenFilesLibrary), sent.toList())
        }
    }

    // ---- WITH A NOTE OPEN ----

    // With a note open the files chosen go into it as the picker's do: the same line, no copy, one
    // step; several in the order chosen, the button saying how many
    @Test
    fun withANoteOpenTheFilesChosenGoIntoItAsThePickersDo() = runBlocking {
        val plage = stored("plage.png", "plage")
        delay(5)
        val devis = stored("devis.pdf", "devis")
        val (_, notes) = app.folder("Projets", "Vacances" to "![plage]($plage)\n\n![devis]($devis)", "Ici" to "Texte")
        val before = app.fileStorageManager.files.keys.toSet()
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            screen.openTheLibrary()
            app.waitUntil("the files are listed") { screen.tiles().size == 2 }
            assertTrue(screen.texts.none { it.first.startsWith("Ajouter") }, "nothing chosen: nothing to add")
            screen.clickTile("plage.png")
            app.waitUntil("the button is there") { screen.texts.any { it.first == addWords } }
            screen.clickOn(hasText(addWords))
            app.waitForEditorText(pickerText("Texte", StoredAttachment(plage, "plage.png", label = "plage")))
            app.waitUntil("the library closed") { !screen.isLibraryShown() }
            assertEquals(before, app.fileStorageManager.files.keys.toSet(), "no copy")

            // Two, in the order chosen
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Vacances" }.id)
            app.waitForEditorText("![plage]($plage)\n\n![devis]($devis)")
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitUntil("back on the note") { app.editorText.endsWith("Texte") }
            val text = app.editorText
            screen.openTheLibrary()
            app.waitUntil("the files are listed") { screen.tiles().size == 2 }
            screen.clickTile("devis.pdf")
            screen.clickTile("plage.png")
            app.waitUntil("the button counts them") { screen.texts.any { it.first == "Ajouter 2 fichiers à la note ouverte" } }
            assertTrue(screen.texts.any { it.first == "2 fichiers choisis" })
            screen.clickOn(hasText("Ajouter 2 fichiers à la note ouverte"))
            app.waitForEditorText(pickerText(text, StoredAttachment(devis, "devis.pdf", label = "devis"), StoredAttachment(plage, "plage.png", label = "plage")))
        }
    }

    // ---- THE LARGE VIEW ----

    // A press held on a picture opens it large, in the pane's Stage, and chooses nothing; → and ←
    // walk the pictures shown, in the mosaic's order, leaving out what is no picture; Esc closes the
    // large view and the library stays. Enter on the picture the keys are on opens it too
    @Test
    fun aHeldPressOpensAPictureLargeAndTheArrowsWalkThePicturesShown() = runBlocking {
        val a = stored("a.png", "a")
        delay(5)
        val raw = stored("devis.zip", "devis")
        delay(5)
        val b = stored("b.png", "b")
        delay(5)
        val c = stored("c.png", "c")
        app.folder("Projets", "Trois" to "![Aube]($a)\n\n![devis]($raw)\n\n![Brume]($b)\n\n![Crique]($c)")
        scene().use { screen ->
            screen.openTheLibrary()
            app.waitUntil("the files are listed") { screen.tiles().size == 4 }
            // The newest first: Crique, Brume, devis.zip, Aube. Three pictures
            val at = checkNotNull(screen.boundsOf(tileNamed("Brume"))).center
            screen.longPressAt(at.x, at.y)
            app.waitUntil("the large view is shown") { screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.texts.any { "2 / 3" in it.first }, screen.texts.map { it.first }.toString())
            screen.pressKey(Key.DirectionRight)
            app.waitUntil("the next picture, past the archive") { screen.texts.any { "3 / 3" in it.first } }
            assertTrue(screen.texts.any { "Aube" in it.first })
            screen.pressKey(Key.DirectionLeft)
            screen.pressKey(Key.DirectionLeft)
            app.waitUntil("the first picture") { screen.texts.any { "1 / 3" in it.first } }
            screen.pressKey(Key.Escape)
            app.waitUntil("the large view closed") { !screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.isLibraryShown(), "the library stays under it")
            assertTrue(screen.texts.none { it.first == "Trois" }, "the held press chose nothing")

            // The keys: on the first file at once; Enter opens it large
            screen.clickTile("Crique")
            screen.clickTile("Crique")
            screen.pressKey(Key.DirectionRight)
            screen.pressKey(Key.Enter)
            app.waitUntil("the large view is shown by Enter") { screen.isLargeShown() }
            assertTrue(screen.texts.any { "2 / 3" in it.first })
            screen.pressKey(Key.Escape)
            app.waitUntil("the large view closed") { !screen.isLargeShown() }
            // Space on the archive, which has no large view, chooses it
            screen.pressKey(Key.DirectionRight)
            screen.pressKey(Key.Spacebar)
            app.waitUntil("the archive is chosen") { screen.texts.any { it.first == "Trois" } }
            assertFalse(screen.isLargeShown())
        }
    }

    // Videos, sounds and PDFs open in the large view (via long press, the hover button, or the bottom
    // bar's button) and can be navigated alongside pictures; other raw files open via FileOpener
    // without leaving the library, and closing the library stops playback
    @Test
    fun videosSoundsAndPdfsCanAllBeOpenedFromTheLibrary() = runBlocking {
        val photo = stored("plage.png", "plage")
        delay(5)
        val clip = stored("mer.mp4", "mer")
        delay(5)
        val audio = stored("minuteur.wav", "minuteur")
        delay(5)
        val pdf = stored("hotel.pdf", "hotel")
        delay(5)
        val zip = stored("archive.zip", "archive")
        app.folder(
            "Projets",
            "Voyage" to "![Plage du sud]($photo)\n\n![Vagues bleues]($clip)\n\n![Minuteur four]($audio)\n\n![Réservation hôtel]($pdf)\n\n![Sauvegarde]($zip)",
        )
        scene().use { screen ->
            screen.openTheLibrary()
            app.waitUntil("all 5 files are listed") { screen.tiles().size == 5 }

            // 1. Selecting a video (with no note open) offers « Agrandir » in the bottom bar
            screen.clickTile("Vagues bleues")
            app.waitUntil("the open-large button appears in the bottom bar") { screen.boundsOf(hasText("Agrandir")) != null }
            assertTrue(screen.texts.none { it.first.startsWith("Ajouter") })
            screen.clickOn(hasText("Agrandir"))
            app.waitUntil("video opens in large view") { screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            // Large view order (newest first, excluding zip): Sauvegarde? No: Réservation hôtel (1/4), Minuteur four (2/4), Vagues bleues (3/4), Plage du sud (4/4)
            assertTrue(screen.texts.any { "3 / 4" in it.first }, screen.texts.map { it.first }.toString())
            // PageUp moves from video to the audio entry (2/4)
            screen.pressKey(Key.PageUp)
            app.waitUntil("navigated to audio entry") { screen.texts.any { "2 / 4" in it.first } }
            assertTrue(screen.texts.any { "Minuteur four" in it.first }, screen.texts.map { it.first }.toString())
            screen.pressKey(Key.Escape)
            app.waitUntil("large view closed") { !screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            // Deselect Vagues bleues
            screen.clickTile("Vagues bleues")

            // 2. Long-press on an audio opens it in large view and starts playback; Esc pauses it
            val audioCenter = checkNotNull(screen.boundsOf(tileNamed("Minuteur four"))).center
            screen.longPressAt(audioCenter.x, audioCenter.y)
            app.waitUntil("audio opens in large view") { screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.texts.any { "2 / 4" in it.first })
            screen.pressKey(Key.Escape)
            app.waitUntil("large view closed after audio") { !screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()

            // 3. Selecting a PDF offers « Ouvrir » and opens it in the built-in viewer (NoteeLargeView)
            screen.clickTile("Réservation hôtel")
            app.waitUntil("the open button appears for PDF") { screen.boundsOf(hasText("Ouvrir")) != null }
            screen.clickOn(hasText("Ouvrir"))
            app.waitUntil("PDF opens in large view") { screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.texts.any { "1 / 4" in it.first }, screen.texts.map { it.first }.toString())
            assertTrue(screen.texts.any { "Réservation hôtel.pdf" in it.first }, screen.texts.map { it.first }.toString())
            screen.pressKey(Key.Escape)
            app.waitUntil("large view closed after PDF") { !screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            screen.clickTile("Réservation hôtel")

            // 4. Selecting a generic file (.zip) offers « Ouvrir » and opens it via FileOpener without leaving the library
            screen.clickTile("Sauvegarde")
            app.waitUntil("the open button appears for zip") { screen.boundsOf(hasText("Ouvrir")) != null }
            screen.clickOn(hasText("Ouvrir"))
            app.waitUntil("FileOpener opened the zip") { app.fileOpener.opened.any { it.endsWith(zip) } }
            assertFalse(screen.isLargeShown())
            assertTrue(screen.isLibraryShown(), "library stays open when launching an external viewer")
            screen.clickTile("Sauvegarde")

            // 5. Long-press on a zip also opens it via FileOpener without choosing it
            val beforeZipCount = app.fileOpener.opened.size
            val zipCenter = checkNotNull(screen.boundsOf(tileNamed("Sauvegarde"))).center
            screen.longPressAt(zipCenter.x, zipCenter.y)
            app.waitUntil("long-press opened the zip") { app.fileOpener.opened.size > beforeZipCount }
            assertTrue(screen.texts.none { it.first == "Voyage" }, "long-press on zip did not select it")

            // 6. Hovering a picture reveals its vertical three-dots menu below the selection circle (no extra expand button),
            // and its « Agrandir » action opens large without selecting
            val photoBounds = checkNotNull(screen.boundsOf(tileNamed("Plage du sud")))
            screen.hoverAt(photoBounds.center.x, photoBounds.center.y)
            val menuLabel = getString(Res.string.a11y_gallery_file_menu)
            app.waitUntil("hover menu button appears") { screen.boundsOf(described(menuLabel)) != null }
            screen.showTheAnimationsToTheEnd()
            assertNull(screen.boundsOf(described("Agrandir")), "redundant hover expand button should not appear")
            val menuBounds = checkNotNull(screen.boundsOf(described(menuLabel)))
            assertTrue(menuBounds.top >= photoBounds.top + 26f, "menu button should sit below selection circle: menu=$menuBounds tile=$photoBounds")
            screen.clickOn(described(menuLabel))
            app.waitUntil("open action appears in tile menu") { screen.boundsOf(hasText("Agrandir")) != null }
            screen.clickOn(hasText("Agrandir"))
            app.waitUntil("menu open action opened large view") { screen.isLargeShown() }
            screen.showTheAnimationsToTheEnd()
            assertTrue(screen.texts.any { "4 / 4" in it.first })
            screen.pressKey(Key.Escape)
            app.waitUntil("large view closed") { !screen.isLargeShown() }
            assertTrue(screen.texts.none { it.first == "Voyage" }, "opening via tile menu did not select the tile")
        }
    }

    // ---- THE TAGS THE APP GIVES ----

    // Two tags chosen: both must hold. The kinds, of which a file has one, replace one another; GIF
    // is a picture and PDF another file, and go with their kind
    @Test
    fun twoTagsMustBothHoldAndTheKindsReplaceOneAnother() {
        val none = emptySet<GalleryTag>()
        assertEquals(setOf(GalleryTag.Pictures), none.toggled(GalleryTag.Pictures))
        assertEquals(setOf(GalleryTag.Videos), none.toggled(GalleryTag.Pictures).toggled(GalleryTag.Videos))
        assertEquals(setOf(GalleryTag.Pictures, GalleryTag.NoLegend), none.toggled(GalleryTag.Pictures).toggled(GalleryTag.NoLegend))
        assertEquals(setOf(GalleryTag.NoLegend, GalleryTag.Sounds), none.toggled(GalleryTag.Pictures).toggled(GalleryTag.NoLegend).toggled(GalleryTag.Sounds))
        assertEquals(setOf(GalleryTag.Pictures, GalleryTag.Gif), none.toggled(GalleryTag.Pictures).toggled(GalleryTag.Gif))
        assertEquals(setOf(GalleryTag.Pdf), none.toggled(GalleryTag.Pictures).toggled(GalleryTag.Gif).toggled(GalleryTag.Pdf))
        assertEquals(setOf(GalleryTag.Sealed, GalleryTag.Others, GalleryTag.Pdf), none.toggled(GalleryTag.Sealed).toggled(GalleryTag.Others).toggled(GalleryTag.Pdf))
        assertEquals(none, none.toggled(GalleryTag.Sealed).toggled(GalleryTag.Sealed))

        fun file(stored: String, legend: String? = null, sealed: Boolean = false) = GalleryFile(
            storedName = stored, path = stored, kind = com.melanoxy.noteelus.data.services.galleryKindOf(stored), name = null, description = null,
            legends = listOfNotNull(legend), size = 1, noteCount = 1, addedAtMillis = 0, isSealed = sealed,
        )
        val files = listOf(file("a.png", "Aube"), file("b.png"), file("c.gif"), file("d.mp4"), file("e.pdf", "Devis"), file("f.zip"), file("g.m4a"), file("h.png", sealed = true))
        val state = NoteFilesGalleryState(load = { GallerySide.Library(files) }, legend = MutableStateFlow(""))
        runBlocking { state.open() }
        fun shown() = state.shown().map { it.storedName }
        assertEquals(files.size, shown().size)
        // Each tag there, with how many files have it; none for a tag no file has
        assertEquals(
            listOf(GalleryTag.Pictures to 4, GalleryTag.Videos to 1, GalleryTag.Sounds to 1, GalleryTag.Others to 2, GalleryTag.Gif to 1, GalleryTag.Pdf to 1, GalleryTag.NoLegend to 6, GalleryTag.Sealed to 1),
            state.tagsThere(),
        )
        state.tags = state.tags.toggled(GalleryTag.Pictures)
        assertEquals(listOf("a.png", "b.png", "c.gif", "h.png"), shown())
        state.tags = state.tags.toggled(GalleryTag.NoLegend)
        assertEquals(listOf("b.png", "c.gif", "h.png"), shown())
        state.tags = state.tags.toggled(GalleryTag.Sealed)
        assertEquals(listOf("h.png"), shown())
        state.tags = state.tags.toggled(GalleryTag.Others)
        assertEquals(setOf(GalleryTag.NoLegend, GalleryTag.Sealed, GalleryTag.Others), state.tags)
        assertTrue(shown().isEmpty())
        state.tags = setOf(GalleryTag.Others, GalleryTag.NoLegend)
        assertEquals(listOf("f.zip"), shown())
        // The search goes with the tags
        state.tags = setOf(GalleryTag.Pictures)
        state.query = "aube"
        assertEquals(listOf("a.png"), shown())
        assertTrue(files.count { it.kind == GalleryKind.Picture } == 3)
    }

    // The row of the tags in the real library: a click on one narrows the files, a second tag must
    // hold too, another kind replaces the first; and what no file has together says so, with the way back
    @Test
    fun theTagsRowNarrowsTheFiles() = runBlocking {
        val plage = stored("plage.png", "plage")
        val photo = stored("photo.png", "photo")
        val devis = stored("devis.pdf", "devis")
        val chant = stored("chant.m4a", "chant")
        app.folder("Projets", "Tout" to "![Plage de Biarritz]($plage)\n\n![photo]($photo)\n\n![Facture de mars]($devis)\n\n![chant]($chant)")
        scene().use { screen ->
            screen.openTheLibrary()
            app.waitUntil("the files are listed") { screen.tiles().size == 4 }
            assertNotNull(screen.boundsOf(tag("Images")))
            assertNull(screen.boundsOf(tag("Vidéos")), "no file has it: it is not drawn")
            assertNull(screen.boundsOf(tag("Chiffré")))
            assertNull(screen.boundsOf(hasText(getString(Res.string.gallery_filter_all))), "the tags took the kinds' place")

            screen.clickOn(tag("Images"))
            app.waitUntil("the pictures") { screen.tiles().size == 2 }
            screen.clickOn(tag("Sans légende"))
            app.waitUntil("the picture with no legend") { screen.tiles().size == 1 }
            assertTrue(screen.tiles().single().startsWith("photo.png,"))
            // Another kind replaces Images; « Sans légende » stays
            screen.clickOn(tag("Sons"))
            app.waitUntil("the sound with no legend") { screen.tiles().size == 1 && screen.tiles().single().startsWith("chant.m4a,") }
            screen.clickOn(tag("PDF"))
            app.waitUntil("no PDF without a legend") { screen.tiles().isEmpty() }
            assertTrue(screen.texts.any { it.first == "Aucun fichier ne porte ces étiquettes ensemble" })
            screen.clickOn(hasText("Retirer les étiquettes"))
            app.waitUntil("every file again") { screen.tiles().size == 4 }
        }
    }

    // ---- THE BORDER OF THE ENCRYPTED CONTAINERS ----

    // The library lists the files of an open encrypted container with the plain ones, tagged
    // « Chiffré »; a plain note takes none of them; nothing of a locked container is listed, and a
    // container that locks closes the library
    @Test
    fun anOpenContainersFilesAreListedAndStayOnTheirSideAndItsLockClosesTheLibrary() = runBlocking {
        val vault = checkNotNull(app.vault)
        val coffre = app.noteRepository.createContainer("Coffre")
        vault.encrypt(coffre, "pain-et-lait".toCharArray())
        val autre = app.noteRepository.createContainer("Autre")
        vault.encrypt(autre, "sel-et-poivre".toCharArray())
        val secret = stored("secret.png", "secret", NotePlace.Container(coffre))
        val ailleurs = stored("ailleurs.png", "ailleurs", NotePlace.Container(autre))
        val clair = stored("clair.png", "clair")
        app.noteRepository.createNote(NotePlace.Container(coffre), "Codes", "![marqueur-coffre]($secret)", Uuid.random().toString())
        app.noteRepository.createNote(NotePlace.Container(autre), "Autre", "![marqueur-autre]($ailleurs)", Uuid.random().toString())
        val (_, notes) = app.folder("Projets", "Clair" to "Texte\n\n![marqueur-clair]($clair)")
        assertTrue(vault.lock(autre))
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte\n\n![marqueur-clair]($clair)")
            screen.openTheLibrary()
            app.waitUntil("the plain file and the open container's") { screen.tiles().size == 2 }
            val tiles = screen.tiles()
            assertTrue(tiles.any { it.startsWith("marqueur-clair, clair.png,") }, tiles.toString())
            assertTrue(tiles.any { it.startsWith("marqueur-coffre, image.png,") }, tiles.toString())
            assertTrue(tiles.none { "marqueur-autre" in it }, "nothing of the locked container")
            assertNotNull(screen.boundsOf(tag("Chiffré")))

            // The sealed file alone: its note, and no button for a plain note
            screen.clickTile("marqueur-coffre")
            app.waitUntil("its note is listed") { screen.texts.any { it.first == "Codes" } }
            assertTrue(screen.texts.none { it.first.startsWith("Ajouter") }, "a sealed file never goes into a plain note")
            // With the plain one: the button takes that one only
            screen.clickTile("marqueur-clair")
            app.waitUntil("the button is there") { screen.texts.any { it.first == addWords } }

            assertTrue(vault.lock(coffre))
            app.waitUntil("the lock closed the library") { !screen.isLibraryShown() }
            assertTrue(screen.tiles().isEmpty())
            assertEquals("Texte\n\n![marqueur-clair]($clair)", app.editorText)
        }
        // Read again: the plain file alone
        val library = app.noteFiles.gallery.library(null, null, "")
        assertEquals(listOf(clair), library.files.map { it.storedName })
        assertEquals(listOf("Clair"), library.files.single().notes.map { it.title })
    }

    // ---- THE PICKER'S OLD WAY ----

    // « Joindre des fichiers », then « Utiliser d'anciens fichiers »: the picker as it was, its way
    // back, its kinds as one control, its description and its two buttons; none of the library's
    @Test
    fun thePickersWayIsAsItWas() = runBlocking {
        val plage = stored("plage.png", "plage")
        val chant = stored("chant.m4a", "chant")
        val (_, notes) = app.folder("Projets", "Tout" to "![plage]($plage)\n\n![chant]($chant)", "Ici" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
            app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
            app.waitUntil("the first step is shown") { screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null }
            screen.showTheAnimationsToTheEnd()
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_old_files)))
            app.waitUntil("the gallery is shown") { screen.boundsOf(described(getString(Res.string.a11y_gallery_back))) != null }
            screen.showTheAnimationsToTheEnd()
            app.waitUntil("the files are listed") { screen.tiles().size == 2 }
            assertFalse(screen.isLibraryShown())
            assertNotNull(screen.boundsOf(hasText(getString(Res.string.gallery_filter_all))), "the kinds, as one control")
            assertNull(screen.boundsOf(tag("Images")))
            assertTrue(screen.texts.any { it.first == "Choisissez des fichiers" })
            assertTrue(screen.texts.none { it.first == getString(Res.string.gallery_library_title) })
            // A click chooses, the button adds: the picker's line
            screen.clickTile("plage.png")
            screen.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Ajouter 1 fichier" } == true }
            app.waitForEditorText(pickerText("Texte", StoredAttachment(plage, "plage.png", label = "plage")))
        }
    }

    @Test
    fun standaloneImportPersistsAcrossCleanupCanBeAttachedAndDeleted() = runBlocking {
        val tempFile = File.createTempFile("noteelus-standalone-", ".pdf").apply {
            writeText("standalone pdf bytes")
            deleteOnExit()
        }
        try {
            // Seed one normal note so cleanUpAtLaunch() actually runs (it skips when DB has zero notes)
            val (_, notes) = app.folder("Projets", "Brouillon" to "Bonjour")
            app.filePicker.answer = { listOf(PlatformFile(tempFile)) }

            scene().use { screen ->
                app.noteRepository.noteEditorSession.openNote(notes.single().id)
                app.waitForEditorText("Bonjour")
                screen.openTheLibrary()
                assertTrue(screen.tiles().isEmpty())

                // Import standalone via header menu
                val actionsDesc = getString(Res.string.a11y_gallery_file_actions)
                val importLabel = getString(Res.string.gallery_library_import_files)
                assertNotNull(screen.boundsOf(described(actionsDesc)))
                screen.clickOn(described(actionsDesc))
                app.waitUntil("import action shown") { screen.boundsOf(hasText(importLabel)) != null }
                screen.clickOn(hasText(importLabel))
                app.waitUntil("standalone file appears") { screen.tiles().size == 1 }
                screen.showTheAnimationsToTheEnd()

                val tileDesc = screen.tiles().single()
                assertTrue("dans Fichiers" in tileDesc, tileDesc)
                assertNull(screen.boundsOf(tag("Non utilisés")), "standalone file must not be flagged as unused")
                assertTrue(screen.texts.none { "non utilisé" in it.first }, screen.texts.map { it.first }.toString())

                // Note still untouched
                assertEquals("Bonjour", app.editorText)

                // Survives launch cleanup
                val libraryBefore = app.noteFiles.gallery.library(null, null, "")
                val importedName = libraryBefore.files.single().storedName
                assertTrue(libraryBefore.files.single().isStandalone)
                val deletedAtLaunch = app.noteFiles.cleanUpAtLaunch()
                assertFalse(importedName in deletedAtLaunch, "standalone file must survive cleanUpAtLaunch")
                assertTrue(app.fileStorageManager.fileExists("${app.fileStorageManager.getStoragePath()}/$importedName"))

                // Also available in the "use existing files" picker for plain notes
                val pickerSide = app.noteFiles.gallery.filesFor(notes.single().id, null, "Bonjour")
                assertTrue(pickerSide?.files?.any { it.storedName == importedName } == true)

                // Selecting shows quiet standalone hint & delete button; confirming removes it
                screen.clickTile(tempFile.name)
                val statusHint = getString(Res.string.gallery_library_status_standalone)
                app.waitUntil("standalone status & delete button shown") {
                    screen.texts.any { it.first == statusHint } &&
                        screen.boundsOf(hasText("Supprimer le fichier")) != null
                }
                screen.clickOn(hasText("Supprimer le fichier"))
                app.waitUntil("delete confirmation shown") {
                    screen.texts.any { it.first == "Supprimer ce fichier ?" }
                }
                screen.clickOn(hasText("Supprimer"))
                app.waitUntil("standalone file removed") { screen.tiles().isEmpty() }
                assertFalse(app.fileStorageManager.fileExists("${app.fileStorageManager.getStoragePath()}/$importedName"))
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun headerAndTileMenusSupportLanSendOfflineAndOnlineWithoutStoringDiskFile() = runBlocking {
        val sampleFile = GalleryFile(
            storedName = "11111111-1111-1111-1111-111111111111.pdf",
            path = "/fake/11111111-1111-1111-1111-111111111111.pdf",
            kind = GalleryKind.Other,
            name = "spec.pdf",
            description = null,
            legends = listOf("Spec technique"),
            size = 2048L,
            noteCount = 1,
            addedAtMillis = 1_000L,
            isSealed = false,
            isLocal = true,
        )
        val lanPeers = MutableStateFlow<List<LanPeer>>(emptyList())
        val peer = LanPeer(deviceId = "peer-1", deviceName = "Pixel 9", host = "192.168.1.20", port = 45678)
        var diskSentTo: LanPeer? = null
        var tileSent: Pair<List<GalleryFile>, LanPeer>? = null
        var storageCountBefore = 0

        val state = NoteFilesGalleryState(
            load = { GallerySide.Library(listOf(sampleFile)) },
            legend = MutableStateFlow(""),
        )
        val library = GalleryLibrary(
            onGoToNote = {},
            lanPeers = lanPeers,
            onImportFiles = { 0 },
            onSendDiskFileToLanPeer = { diskSentTo = it },
            onSendFilesToLanPeer = { files, target -> tileSent = files to target },
            onEmailFiles = {},
        )
        val actionsDesc = getString(Res.string.a11y_gallery_file_actions)
        val importLabel = getString(Res.string.gallery_library_import_files)
        val diskNoPeersLabel = getString(Res.string.lan_send_disk_file_no_peers)
        val diskSendLabel = getString(Res.string.lan_send_disk_file_menu)
        val tileNoPeersLabel = getString(Res.string.lan_send_no_peers)
        val tileSendLabel = getString(Res.string.lan_send_menu)
        val menuLabel = getString(Res.string.a11y_gallery_file_menu)

        TestScene(width = 900, height = 640, density = 1f) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(900.dp, 640.dp)) {
                NoteeTheme {
                    NoteFilesLibraryDialog(
                        state = state,
                        library = library,
                        vaultState = null,
                        onShown = {},
                        onClose = {},
                        onAdd = {},
                        onNewFiles = {},
                    )
                }
            }
        }.use { screen ->
            storageCountBefore = app.fileStorageManager.files.size
            screen.showTheAnimationsToTheEnd()
            app.waitUntil("sample tile loaded") { screen.tiles().size == 1 }

            // Offline: header menu shows import + disabled LAN disk send hint
            screen.clickOn(described(actionsDesc))
            app.waitUntil("offline header menu shown") {
                screen.boundsOf(hasText(importLabel)) != null &&
                    screen.boundsOf(hasText(diskNoPeersLabel)) != null
            }
            screen.pressKey(Key.Escape)
            app.waitUntil("header menu dismissed") { screen.boundsOf(hasText(diskNoPeersLabel)) == null }

            // Offline: tile 3-dots menu shows disabled LAN send hint
            val tileBounds = checkNotNull(screen.boundsOf(tileNamed("Spec technique")))
            screen.hoverAt(tileBounds.center.x, tileBounds.center.y)
            app.waitUntil("tile menu button visible") { screen.boundsOf(described(menuLabel)) != null }
            screen.clickOn(described(menuLabel))
            app.waitUntil("offline tile menu shows LAN hint") {
                screen.boundsOf(hasText(tileNoPeersLabel)) != null
            }
            screen.pressKey(Key.Escape)
            app.waitUntil("tile menu dismissed") { screen.boundsOf(hasText(tileNoPeersLabel)) == null }

            // Online: header menu sends disk file directly to peer without storing in Noteelus
            lanPeers.value = listOf(peer)
            screen.renderFrame()
            screen.clickOn(described(actionsDesc))
            app.waitUntil("online header menu shows LAN disk submenu") {
                screen.boundsOf(hasText(diskSendLabel)) != null
            }
            screen.clickOn(hasText(diskSendLabel))
            app.waitUntil("peer shown in header submenu") { screen.boundsOf(hasText("Pixel 9")) != null }
            screen.clickOn(hasText("Pixel 9"))
            app.waitUntil("disk send callback fired") { diskSentTo == peer }
            assertEquals(storageCountBefore, app.fileStorageManager.files.size, "disk send must not store file in Noteelus")

            // Online: tile 3-dots menu sends the existing file to peer
            screen.hoverAt(tileBounds.center.x, tileBounds.center.y)
            app.waitUntil("tile menu button visible again") { screen.boundsOf(described(menuLabel)) != null }
            screen.clickOn(described(menuLabel))
            app.waitUntil("online tile menu shows LAN submenu") {
                screen.boundsOf(hasText(tileSendLabel)) != null
            }
            screen.clickOn(hasText(tileSendLabel))
            app.waitUntil("peer shown in tile submenu") { screen.boundsOf(hasText("Pixel 9")) != null }
            screen.clickOn(hasText("Pixel 9"))
            app.waitUntil("tile send callback fired") { tileSent == (listOf(sampleFile) to peer) }
        }
    }
}
