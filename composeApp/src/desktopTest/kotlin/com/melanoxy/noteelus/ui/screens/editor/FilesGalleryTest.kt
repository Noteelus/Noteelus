package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.notee.format.StoredAttachment
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.insertAttachments
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_gallery_back
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_new_files
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_old_files
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_hint_legend
import noteelus.composeapp.generated.resources.gallery_empty_title
import noteelus.composeapp.generated.resources.gallery_filter_sounds
import noteelus.composeapp.generated.resources.gallery_search
import noteelus.composeapp.generated.resources.snackbar_toolbar_newer_version
import noteelus.composeapp.generated.resources.toolbar_media
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.io.File
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// « Utiliser d'anciens fichiers » (docs/design/files-gallery.md), through the real App: the button of
// « Joindre des fichiers » opens the gallery of the files the notes of this device name already, in
// the dialog's place; what it lists follows the border of the encrypted containers; what it writes
// is the line the picker writes, naming the file that is there, with no copy
class FilesGalleryTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dropped = createTempDirectory().toFile()
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        scope.cancel()
        app.close()
        dropped.deleteRecursively()
    }

    private fun scene() = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun described(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text == label } == true }

    // A file stored as the picker stores it, with its row: its stored name. In an encrypted
    // container's place, sealed at once
    private suspend fun stored(name: String, content: String = name, place: NotePlace? = null): String =
        app.noteFiles.batch(null, place, null).store(name, name.substringAfterLast('.'), content.encodeToByteArray()).storedName

    private fun filesOnDisk() = app.fileStorageManager.files.keys.filter { !it.endsWith(".txt") }.toSet()

    // ---- THE DIALOG ----

    private suspend fun TestScene.showTheAnimationsToTheEnd() {
        app.settle()
        clockMillis += 5_000
        app.settle()
        renderFrame()
    }

    private suspend fun TestScene.showTheFirstStep() {
        app.waitUntil("App listens to the events", 10_000) { app.noteeManager.isListenedTo }
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
        app.waitUntil("the first step is shown") { isFirstStepShown() }
        showTheAnimationsToTheEnd()
    }

    private suspend fun TestScene.isFirstStepShown() = boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null

    private suspend fun TestScene.isGalleryShown() = boundsOf(described(getString(Res.string.a11y_gallery_back))) != null

    // The first step's button (the gallery's title has the same words, but is not shown yet)
    private suspend fun TestScene.clickUseOldFiles() = clickOn(hasText(getString(Res.string.dialog_box_confirm_add_old_files)))

    private suspend fun TestScene.openTheGallery() {
        showTheFirstStep()
        clickUseOldFiles()
        app.waitUntil("the gallery is shown") { isGalleryShown() }
        showTheAnimationsToTheEnd()
    }

    // What the fields hold
    private fun TestScene.editableTexts(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.EditableText)?.let { found += it.text }
            false
        }
        return found
    }

    // The tiles of the gallery, each by what a screen reader says of it: « nom, genre, utilisé dans… »
    private fun TestScene.tiles(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            if (node.config.getOrNull(SemanticsProperties.ToggleableState) != null) {
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { found += it.joinToString() }
            }
            false
        }
        return found
    }

    private fun TestScene.tileNamed(name: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$name,") } == true
    }

    private suspend fun TestScene.clickTile(name: String) {
        clickOn(tileNamed(name))
        app.settle()
    }

    private suspend fun TestScene.typeInto(label: String, text: String) {
        clickOn { it.config.getOrNull(SemanticsProperties.EditableText) != null && it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }
        typeText(text)
        app.settle()
    }

    private suspend fun TestScene.clickConfirm() {
        clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Ajouter ") && it.text.endsWith("fichier") || it.text.startsWith("Ajouter ") && it.text.endsWith("fichiers") } == true }
    }

    private fun TestScene.nodesHolding(text: String): Int =
        allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size

    private fun undo() = app.ui {
        app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_undo }.action!!()
    }

    // What the picker writes for these files at the start of « Texte »
    private fun pickerText(before: String, vararg files: StoredAttachment): String =
        TextAndSelection(before, TextRange(0)).insertAttachments(files.toList()).text

    // ---- WHAT IT LISTS ----

    // A plain note is offered the plain files live notes name, those on this device: not a file only
    // the Corbeille names, not a file no note names, not a file a note names that is not here. A file
    // with no row here is named by its kind, as the editor's fold names it
    @Test
    fun theButtonOpensTheGalleryOfTheFilesLiveNotesNameAndNothingElse() = runBlocking {
        val plage = stored("plage.png", "plage")
        delay(5)
        val devis = stored("devis.pdf", "devis")
        val oubli = stored("oubli.png", "oubli")
        val seul = stored("seul.png", "seul") // no note names it
        val drive = "0f0e0d0c-0b0a-4090-8070-605040302010.jpg" // came from Drive: no row here
        app.fileStorageManager.files["${app.fileStorageManager.folder}/$drive"] = "drive".encodeToByteArray()
        val absent = "1f0e0d0c-0b0a-4090-8070-605040302010.png" // named, not on this device
        val (folder, notes) = app.folder(
            "Projets",
            "Vacances" to "![plage]($plage)",
            "Bureau" to "![devis]($devis)\n\n![plage]($plage)",
            "Corbeille" to "![oubli]($oubli)",
            "Drive" to "![photo]($drive)\n![loin]($absent)",
            "Ici" to "Texte",
        )
        app.noteRepository.deleteNote(notes.single { it.title == "Corbeille" }.id)
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            val tiles = screen.tiles()
            assertTrue(tiles.any { it.startsWith("plage.png, image, utilisé dans 2 notes") }, tiles.toString())
            assertTrue(tiles.any { it.startsWith("devis.pdf, fichier, utilisé dans 1 note") }, tiles.toString())
            assertTrue(tiles.any { it.startsWith("photo, image.jpg, image, utilisé dans 1 note") }, tiles.toString())
            assertFalse(tiles.any { it.startsWith("oubli") || it.startsWith("seul") }, tiles.toString())
            assertFalse(screen.isFirstStepShown(), "the gallery took the first step's place")
            // The most recently added first: the one from Drive has no row, its time is the disk's
            assertEquals(listOf("devis.pdf", "plage.png"), tiles.filter { !it.startsWith("photo, image.jpg") }.map { it.substringBefore(',') })
            assertTrue(seul.isNotEmpty() && folder.id > 0)
        }
    }

    // A note of an encrypted container is offered that container's own files, while it is open, and
    // nothing of the plain side nor of another container; a plain note nothing of any container. The
    // legends of the lines are searched: a marker of each side is found on its side only
    @Test
    fun eachSideOfTheBorderSeesItsOwnFilesAndALockedContainerNothing() = runBlocking {
        val vault = checkNotNull(app.vault)
        val coffre = app.noteRepository.createContainer("Coffre")
        vault.encrypt(coffre, "pain-et-lait".toCharArray())
        val autre = app.noteRepository.createContainer("Autre")
        vault.encrypt(autre, "sel-et-poivre".toCharArray())
        val secret = stored("secret.png", "secret", NotePlace.Container(coffre))
        val ailleurs = stored("ailleurs.png", "ailleurs", NotePlace.Container(autre))
        val clair = stored("clair.png", "clair")
        val codes = app.noteRepository.createNote(NotePlace.Container(coffre), "Codes", "Texte\n\n![marqueur-coffre]($secret)", Uuid.random().toString())
        app.noteRepository.createNote(NotePlace.Container(autre), "Autre", "![marqueur-autre]($ailleurs)", Uuid.random().toString())
        val (_, notes) = app.folder("Projets", "Clair" to "Texte\n\n![marqueur-clair]($clair)")
        assertTrue(app.fileStorageManager.files.keys.none { it.endsWith(secret) || it.endsWith(ailleurs) }, "the sealed files are never plain")
        val search = getString(Res.string.gallery_search)
        scene().use { screen ->
            // The container's note: its one file
            app.noteRepository.noteEditorSession.openNote(codes)
            app.waitUntil("the note opens") { app.editorText.startsWith("Texte") }
            screen.openTheGallery()
            app.waitUntil("its file is listed") { screen.tiles().size == 1 }
            assertTrue(screen.tiles().single().startsWith("marqueur-coffre, image.png, image, utilisé dans 1 note"))
            assertTrue(screen.texts.any { it.first.contains("« Coffre »") }, "the gallery says whose files these are")
            screen.typeInto(search, "marqueur")
            app.waitUntil("the search keeps its file") { screen.tiles().size == 1 }
            screen.pressKey(Key.Escape)
            app.waitUntil("back to the first step") { screen.isFirstStepShown() }
            screen.clickOn(hasText(getString(Res.string.dialog_box_dismiss_button)))
            app.waitUntil("closed") { !screen.isFirstStepShown() }

            // The plain note: its plain file, nothing of either container, not even by its legend
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte\n\n![marqueur-clair]($clair)")
            screen.openTheGallery()
            app.waitUntil("the plain file is listed") { screen.tiles().size == 1 }
            assertTrue(screen.tiles().single().startsWith("marqueur-clair, clair.png,"))
            screen.typeInto(search, "marqueur-coffre")
            app.waitUntil("nothing of the container is found") { screen.tiles().isEmpty() }
            assertEquals(0, screen.nodesHolding(secret.substringBefore('.')))
            assertEquals(0, screen.nodesHolding(ailleurs.substringBefore('.')))
        }
        // Locked, a note of it gets nothing at all: not a count, not a placeholder
        assertTrue(vault.lock(coffre))
        assertNull(app.noteFiles.gallery.filesFor(codes, null, ""))
        assertEquals(1, (app.noteFiles.gallery.filesFor(null, null, "") ?: error("plain")).files.size)
    }

    // A sealed file chosen for another note of its container: its line, no second sealed file, and
    // nothing of it in clear anywhere (the vault tests' markers: the data folder, open/ included,
    // the plain files, the database's rows)
    @Test
    fun choosingASealedFileWritesItsLineWithNoCopyAndNothingInClear() = runBlocking {
        val vault = checkNotNull(app.vault)
        val coffre = app.noteRepository.createContainer("Coffre")
        vault.encrypt(coffre, "pain-et-lait".toCharArray())
        val uuid = checkNotNull(app.database.sealedDao().container(coffre)).uuid
        val marker = "contenu-scelle-marqueur-91c4e7d2a8"
        val secret = stored("secret.png", marker, NotePlace.Container(coffre))
        app.noteRepository.createNote(NotePlace.Container(coffre), "Codes", "![marqueur-coffre]($secret)", Uuid.random().toString())
        val vide = app.noteRepository.createNote(NotePlace.Container(coffre), "Vide", "Texte", Uuid.random().toString())
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(vide)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("its file is listed") { screen.tiles().size == 1 }
            val sealed = vault.sealedFilesHere(uuid).keys
            screen.clickTile("marqueur-coffre")
            screen.clickConfirm()
            app.waitForEditorText("![marqueur-coffre]($secret)\nTexte")
            assertEquals(sealed, vault.sealedFilesHere(uuid).keys, "no second sealed file")
            app.noteRepository.noteEditorSession.flush()
        }
        val dataFolder = checkNotNull(vault.sealedFiles).sealedFolder(uuid).parent!!.parent!!.toFile()
        val needle = marker.encodeToByteArray()
        val inClear = dataFolder.walkTopDown().filter { it.isFile && com.melanoxy.noteelus.data.vault.indexOf(it.readBytes(), needle) >= 0 }.toList()
        assertEquals(emptyList(), inClear, "the file's bytes in clear on the disk")
        assertTrue(app.fileStorageManager.files.values.none { com.melanoxy.noteelus.data.vault.indexOf(it, needle) >= 0 }, "never a plain file")
        assertEquals(emptyList(), com.melanoxy.noteelus.data.vault.rowsBreakingTheRuleIn(app.database), "the note sealed, no row in clear")
    }

    // The container's lock, the gallery open: it closes, and nothing it showed stays composed
    @Test
    fun theContainersLockClosesItsGalleryAndLeavesNothingComposed() = runBlocking {
        val vault = checkNotNull(app.vault)
        val coffre = app.noteRepository.createContainer("Coffre")
        vault.encrypt(coffre, "pain-et-lait".toCharArray())
        val secret = stored("secret.png", "secret", NotePlace.Container(coffre))
        val codes = app.noteRepository.createNote(NotePlace.Container(coffre), "Codes", "Texte\n\n![marqueur-coffre]($secret)", Uuid.random().toString())
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(codes)
            app.waitUntil("the note opens") { app.editorText.startsWith("Texte") }
            screen.openTheGallery()
            app.waitUntil("its file is listed") { screen.tiles().size == 1 }
            assertTrue(vault.lock(coffre))
            app.waitUntil("the gallery goes with the key") { !screen.isGalleryShown() }
            screen.showTheAnimationsToTheEnd()
            assertEquals(emptyList(), screen.tiles())
            assertEquals(0, screen.nodesHolding("Coffre »"))
            assertEquals(0, screen.nodesHolding(secret.substringBefore('.')))
        }
    }

    // The app's lock, the gallery open: closed, nothing of it composed behind the lock
    @Test
    fun theAppsLockClosesTheGalleryAndLeavesNothingComposed() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val plage = stored("plage.png", "plage")
        val (_, notes) = app.folder("Projets", "Vacances" to "Texte\n\n![plage]($plage)")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitUntil("the note opens") { app.editorText.startsWith("Texte") }
            screen.openTheGallery()
            app.waitUntil("its file is listed") { screen.tiles().size == 1 }
            assertTrue(lock.setPassword("bon", lockNow = true))
            app.waitUntil("the gallery goes") { !screen.isGalleryShown() }
            screen.showTheAnimationsToTheEnd()
            assertEquals(emptyList(), screen.tiles())
            assertEquals(0, screen.nodesHolding("plage.png"))
            assertEquals(0, screen.nodesHolding(getString(Res.string.dialog_box_confirm_add_old_files)))
        }
    }

    // ---- WHAT IT WRITES ----

    // One file chosen: the line the picker writes for it, at the place the dialog was opened for, no
    // new file and no new row, one Annuler step. A file the note now names stays when its other
    // lines go: the launch's clean-up keeps it, and takes the one no note names any more
    @Test
    fun choosingOneWritesThePickersLineWithNoCopyAndTheFileStaysOnceItsOtherLinesGo() = runBlocking {
        val plage = stored("plage.png", "plage")
        val devis = stored("devis.pdf", "devis")
        val (_, notes) = app.folder("Projets", "Vacances" to "![plage]($plage)\n\n![devis]($devis)", "Ici" to "Texte")
        scene().use { screen ->
            val ici = notes.single { it.title == "Ici" }.id
            app.noteRepository.noteEditorSession.openNote(ici)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 2 }
            val disk = filesOnDisk()
            val rows = app.joinedFiles().size
            screen.clickTile("plage.png")
            screen.clickConfirm()
            app.waitForEditorText(pickerText("Texte", StoredAttachment(plage, "plage.png")))
            assertEquals("![plage]($plage)\nTexte", app.editorText)
            assertEquals(disk, filesOnDisk(), "no file written")
            assertEquals(rows, app.joinedFiles().size, "no row written")
            screen.showTheAnimationsToTheEnd()
            assertFalse(screen.isGalleryShown(), "the gallery closes")

            // One step takes it back, and again it is written
            undo()
            app.waitForEditorText("Texte")
            app.ui { app.editorViewModel.onKeyShortcutPressed(com.melanoxy.noteelus.data.local.domain.model.KeyShortcut.REDO) }
            app.waitForEditorText("![plage]($plage)\nTexte")
            app.noteRepository.noteEditorSession.flush()

            // The other note's lines go, and the app launches again: the file it shares stays, the
            // other goes, as any file no note names (a new run keeps nothing of this one's)
            val vacances = notes.single { it.title == "Vacances" }
            app.noteDao.upsert(app.noteDao.getNoteById(vacances.id).first()!!.copy(content = "Plus rien"))
            val nextLaunch = com.melanoxy.noteelus.data.services.NoteFiles(app.fileStorageManager, app.database, null, app.vault, session = { app.noteRepository.noteEditorSession })
            nextLaunch.cleanUpAtLaunch()
            assertTrue(filesOnDisk().any { it.endsWith(plage) }, "the file chosen stays: this note names it now")
            assertFalse(filesOnDisk().any { it.endsWith(devis) }, "the one no note names goes, as before")
        }
    }

    // Several chosen: what the picker writes for the same files in the order chosen (the pictures in
    // one row, the others a line each), one step; the description typed is the legend of each
    @Test
    fun choosingSeveralWritesThemAsThePickerDoesInOneStepWithTheDescriptionTyped() = runBlocking {
        val plage = stored("plage.png", "plage")
        val tour = stored("tour.jpg", "tour")
        val devis = stored("devis.pdf", "devis")
        val (_, notes) = app.folder("Projets", "Vacances" to "![plage]($plage) ![tour]($tour)\n\n![devis]($devis)", "Ici" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            val disk = filesOnDisk()
            screen.clickTile("tour.jpg")
            screen.clickTile("devis.pdf")
            screen.clickTile("plage.png")
            assertTrue(screen.texts.any { it.first == "Ajouter 3 fichiers" }, "the count is on the button")
            screen.typeInto(getString(Res.string.dialog_box_hint_legend), "Été")
            screen.clickConfirm()
            val expected = pickerText(
                "Texte",
                StoredAttachment(tour, "tour.jpg", label = "Été"),
                StoredAttachment(devis, "devis.pdf", label = "Été"),
                StoredAttachment(plage, "plage.png", label = "Été"),
            )
            app.waitForEditorText(expected)
            assertEquals("![Été]($tour)\n![Été]($devis)\n![Été]($plage)\nTexte", app.editorText)
            assertEquals(disk, filesOnDisk())
            undo()
            app.waitForEditorText("Texte")
        }
    }

    // ---- SEARCH, FILTER, KEYS ----

    @Test
    fun theSearchAndTheFilterNarrowItAndSayWhenNothingIsFound() = runBlocking {
        val plage = stored("plage.png", "plage")
        val chant = stored("chant.mp3", "chant")
        val devis = stored("devis.pdf", "devis")
        val (_, notes) = app.folder("Projets", "Tout" to "![Facture mars]($devis)\n\n![plage]($plage)\n\n![chant]($chant)", "Ici" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            // By a legend of its line
            screen.typeInto(getString(Res.string.gallery_search), "facture")
            app.waitUntil("the legend is found") { screen.tiles().size == 1 }
            assertTrue(screen.tiles().single().startsWith("Facture mars, devis.pdf,"))
            // Nothing: said, and the search cleared by its button
            screen.typeText("zzz")
            app.waitUntil("nothing is found") { screen.tiles().isEmpty() }
            assertTrue(screen.texts.any { it.first == "Aucun fichier ne correspond à « facturezzz »" })
            screen.clickOn(hasText("Effacer la recherche"))
            app.waitUntil("all again") { screen.tiles().size == 3 }
            // The filter: the sounds alone
            screen.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Sons" } == true }
            app.waitUntil("the sounds alone") { screen.tiles().size == 1 }
            assertTrue(screen.tiles().single().startsWith("chant.mp3, son,"))
            assertEquals(getString(Res.string.gallery_filter_sounds), "Sons")
        }
    }

    // The keys: the arrows move in the grid, Space chooses, Enter adds; a double click adds at once
    @Test
    fun theKeysMoveChooseAndAddAndADoubleClickAddsAtOnce() = runBlocking {
        val a = stored("a.png", "a")
        delay(5)
        val b = stored("b.png", "b")
        delay(5)
        val c = stored("c.png", "c")
        val (_, notes) = app.folder("Projets", "Trois" to "![a]($a) ![b]($b) ![c]($c)", "Ici" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single { it.title == "Ici" }.id)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            // The newest first: c, b, a. The keys are on c at once
            screen.pressKey(Key.Spacebar)
            screen.pressKey(Key.DirectionRight)
            screen.pressKey(Key.DirectionRight)
            screen.pressKey(Key.Spacebar)
            screen.pressKey(Key.DirectionLeft)
            app.settle()
            assertTrue(screen.texts.any { it.first == "Ajouter 2 fichiers" })
            screen.pressKey(Key.Enter)
            app.waitForEditorText("![c]($c) ![a]($a)\nTexte")
            undo()
            app.waitForEditorText("Texte")

            // A double click on b: b alone, at once
            screen.openTheGallery()
            app.waitUntil("the files are listed") { screen.tiles().size == 3 }
            val at = checkNotNull(screen.boundsOf(screen.tileNamed("b.png"))).center
            screen.doubleClickAt(at.x, at.y)
            app.waitForEditorText("![b]($b)\nTexte")
        }
    }

    // ---- THE WAY BACK, AND OUT ----

    // Esc and Back go back to the first step, with its description as it was typed; Annuler closes
    // both, and nothing is written
    @Test
    fun escAndBackGoBackToTheFirstStepAndAnnulerClosesBoth() = runBlocking {
        val plage = stored("plage.png", "plage")
        val (_, notes) = app.folder("Projets", "Vacances" to "Texte\n\n![plage]($plage)")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitUntil("the note opens") { app.editorText.startsWith("Texte") }
            screen.openTheGallery()
            screen.typeInto(getString(Res.string.dialog_box_hint_legend), "Ma légende")
            screen.pressKey(Key.Escape)
            app.waitUntil("the first step again") { screen.isFirstStepShown() && !screen.isGalleryShown() }
            assertTrue("Ma légende" in screen.editableTexts(), "the description typed is there: ${screen.editableTexts()}")

            screen.clickUseOldFiles()
            app.waitUntil("the gallery again") { screen.isGalleryShown() }
            screen.showTheAnimationsToTheEnd()
            screen.back()
            app.waitUntil("Back: the first step again") { screen.isFirstStepShown() && !screen.isGalleryShown() }

            screen.clickUseOldFiles()
            app.waitUntil("the gallery again") { screen.isGalleryShown() }
            screen.showTheAnimationsToTheEnd()
            screen.clickOn(hasText(getString(Res.string.dialog_box_dismiss_button)))
            app.waitUntil("both closed") { !screen.isGalleryShown() && !screen.isFirstStepShown() }
            app.settle()
            assertEquals("Texte\n\n![plage]($plage)", app.editorText)
        }
    }

    // Files dragged from the Finder onto the gallery are added as on the first step, and it closes
    @Test
    fun filesDroppedOnTheGalleryAreAddedAsOnTheFirstStep() = runBlocking {
        val plage = stored("plage.png", "plage")
        val (_, notes) = app.folder("Projets", "Vacances" to "Texte\n\n![plage]($plage)")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitUntil("the note opens") { app.editorText.startsWith("Texte") }
            screen.openTheGallery()
            val file = createTempDirectory(dropped.toPath()).toFile().resolve("nouveau.pdf").apply { writeText("nouveau") }
            assertTrue(screen.dropFilesAt(listOf(file), 400f, 300f), "the gallery takes the drop")
            app.waitUntil("the file is written") { app.editorText.startsWith("![nouveau](") }
            assertTrue(app.joinedFiles().any { it.fileName == "nouveau.pdf" })
            screen.showTheAnimationsToTheEnd()
            assertFalse(screen.isGalleryShown())
        }
    }

    // ---- WHEN IT SHOWS NOTHING, OR NEVER OPENS ----

    // No note names a file: the gallery says what it is for, and offers the picker
    @Test
    fun theEmptyGalleryInvitesToAddTheFirstFile() = runBlocking {
        val (_, notes) = app.folder("Projets", "Vacances" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openTheGallery()
            val title = getString(Res.string.gallery_empty_title)
            app.waitUntil("the invitation") { screen.texts.any { it.first == title } }
            // Its button is the first step's « Ajouter de nouveaux fichiers », whose picker is the
            // system's: not clicked here
            assertTrue(screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))) != null)
            assertEquals(emptyList(), screen.tiles())
        }
    }

    // A note of a newer Notee, which this app does not write: the gallery never opens, the first
    // step says why
    @Test
    fun aNoteOfANewerNoteeNeverOpensIt() = runBlocking {
        val plage = stored("plage.png", "plage")
        val (_, notes) = app.folder("Projets", "Récente" to "::notee{v=2}\n![plage]($plage)")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitUntil("the note opens") { app.editorText.startsWith("::notee") }
            screen.showTheFirstStep()
            screen.clickUseOldFiles()
            app.waitUntil("it says why") { app.noteeManager.snackbars.isNotEmpty() }
            assertEquals(listOf<NativeText>(NativeText.ResourceText(Res.string.snackbar_toolbar_newer_version)), app.noteeManager.snackbars.toList())
            screen.showTheAnimationsToTheEnd()
            assertFalse(screen.isGalleryShown())
            assertTrue(screen.isFirstStepShown())
        }
    }
}
