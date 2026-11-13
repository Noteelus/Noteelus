package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeNoteLink.NoteeNoteLinkState
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_note_link
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

// A note reads the values of the notes it links to (4.18): one note deep, by uuid, again when one of
// them changes while it is open, and never by parsing them again on a key in it
class NoteLinkTest {

    // How many times the pane parsed a note holding this word
    private val linkedParses = AtomicInteger()

    private val app = EditorTestApp(notePaneParser = { text ->
        if ("lignes-liées" in text) linkedParses.incrementAndGet()
        parseNoteeBlocks(text)
    })

    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun closeApp() {
        Locale.setDefault(locale)
        app.close()
    }

    private var folderId = 0L

    // A note of the folder of this test, by its uuid
    private suspend fun note(uuid: String, title: String, content: String): NoteEntity {
        if (folderId == 0L) folderId = app.folderDao.upsert(FolderEntity(name = "Notes"))
        val id = app.noteDao.upsert(NoteEntity(folderId = folderId, title = title, content = content, uuid = uuid))
        return app.liveNotes().single { it.id == id }
    }

    // Opens A, holding this text
    private suspend fun openA(text: String): NoteEntity {
        val a = note(A, "A", text)
        val folder = app.liveFolders().single { it.id == folderId }
        app.ui { app.clickNote(folder, a) }
        app.waitForEditorText(text)
        return a
    }

    // The pane as a list of short words: a chip, its state, and the text of a paragraph
    private fun shown(): List<String> = app.renderedItems.map { item ->
        when (item) {
            is CompositionItem.NoteLink -> "↗ ${item.uiState.title}" + if (item.uiState.state == NoteeNoteLinkState.Found) "" else " ${item.uiState.state}"
            is CompositionItem.Text -> item.text.text
            is CompositionItem.Error -> "card ${item.reasonArgs}"
            else -> item::class.simpleName.orEmpty()
        }
    }

    private suspend fun waitForPane(vararg expected: String) {
        app.waitUntil("the pane shows ${expected.toList()}, it shows ${shown()}") { shown() == expected.toList() }
    }

    @Test
    fun aRenameShowsTheNewTitleAndWritesNothingIntoTheNote() = runBlocking {
        val b = note(B, "Budget", "::var{epargne=1200}")
        val text = "::note[Budget]{b=$B}\n\n\$b.epargne €"
        openA(text)
        waitForPane("↗ Budget", "1200 €")

        app.noteRepository.renameNote(b.id, "Budget 2027")
        waitForPane("↗ Budget 2027", "1200 €")
        app.settle()
        assertEquals(text, app.editorText, "the label of the line is not rewritten")
    }

    @Test
    fun aNoteInTheCorbeilleIsStillReadThenIsAbsentOnceDeletedForGood() = runBlocking {
        val b = note(B, "B", "::var{epargne=1200}")
        openA("::note[B]{b=$B}\n\n\$b.epargne €")
        waitForPane("↗ B", "1200 €")

        app.noteRepository.deleteNote(b.id)
        waitForPane("↗ B Trashed", "1200 €")
        val chip = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
        assertEquals(null, chip.uiState.onOpen, "a note of the Corbeille opens from the Corbeille")

        app.noteRepository.deleteNoteForever(b.id)
        waitForPane("↗ B Absent", "#NOM? b absente €")
    }

    @Test
    fun aCycleOfTwoOrThreeNotesIsAChipAndNeverALoop() = runBlocking {
        // A links B, B links C and A, C links A
        note(B, "B", "::note[A]{a=$A}\n::note[C]{c=$C}\n::var{x=\${a.y}}\n::var{z=\${c.w}}\n::var{v=2}")
        note(C, "C", "::note[A]{a=$A}\n::var{w=\${a.y}}")
        openA("::note[B]{b=$B}\n::var{y=1}\n\n\$b.x · \$b.z · \$b.v")
        waitForPane("↗ B", "Variable", "#NOM? b lit une autre note : non suivi · #NOM? b lit une autre note : non suivi · 2")
        assertTrue(shown().none { "#CYCLE" in it })
    }

    @Test
    fun seventeenLinksFollowSixteen() = runBlocking {
        note(B, "B", "::var{epargne=1200}")
        val lines = (1..17).joinToString("\n") { "::note[B]{n$it=$B}" }
        openA("$lines\n\n\$n16.epargne · \$n17.epargne")
        waitForPane(*(List(16) { "↗ B" } + "card [16]" + "1200 · #NOM? n17 ?").toTypedArray())
    }

    // A 2,000-line linked note is parsed once per change of it: a key in A does not parse it again,
    // and the pane follows the key without freezing
    @Test
    fun aLongLinkedNoteIsParsedOncePerChange() = runBlocking {
        val long = (listOf("# lignes-liées", "::var{total=2000}") + (1..1_998).map { "- ligne $it avec un peu de texte, et \$total" }).joinToString("\n")
        val b = note(B, "Long", long)
        val text = "::note[Long]{b=$B}\n\n\$b.total"
        val cold = measureTime {
            openA(text)
            waitForPane("↗ Long", "2000")
        }
        val parsesWhenOpen = linkedParses.get()

        var typed = text
        val keys = measureTime {
            repeat(20) { key ->
                typed += " $key"
                app.type(typed)
                app.waitUntil("the pane shows key $key") { shown().lastOrNull()?.endsWith(" $key") == true }
            }
        }
        println("NoteLinkTest: A opens with its 2,000-line linked note in $cold, then 20 keys show in ${keys / 20} each")
        assertEquals(parsesWhenOpen, linkedParses.get(), "a key in A parses no linked note again")
        assertTrue(keys / 20 < 1.seconds, "a key shows in ${keys / 20}")

        app.noteDao.updateContentNote(b.id, long.replace("total=2000", "total=2001"), Clock.System.now().toEpochMilliseconds())
        app.waitUntil("A shows 2001") { shown().lastOrNull()?.startsWith("2001") == true }
        assertEquals(parsesWhenOpen + 1, linkedParses.get(), "a change of the linked note parses it once")
    }

    // The toolbar's « Lier une note »: its picker leaves out the open note and the Corbeille, links
    // the first note shown when none is clicked, and Annuler takes the line back in one step
    @Test
    fun theToolbarLinksANoteOfThisDeviceInOneStep() = runBlocking {
        note(B, "B", "")
        note(C, "C", "")
        app.noteRepository.deleteNote(app.liveNotes().single { it.uuid == C }.id)
        val text = "début"
        openA(text)

        val button = app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_note_link }
        val dialogs = app.noteeManager.dialogs.size
        app.ui { button.action!!() }
        app.waitUntil("the picker opens") { app.noteeManager.dialogs.size > dialogs }
        app.confirmDialog()
        app.waitForEditorText("$text\n\n::note[B]{b=$B}\n\n")

        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
        app.waitForEditorText(text)
    }

    // Each link reads its own note, and a change in the second one shows too
    @Test
    fun twoLinkedNotesAreBothReadAndEachChangeShows() = runBlocking {
        note(B, "B", "::var{x=1}")
        val c = note(C, "C", "::var{y=2}")
        openA("::note[B]{b=$B}\n::note[C]{c=$C}\n\n\$b.x · \$c.y")
        waitForPane("↗ B", "↗ C", "1 · 2")

        app.noteDao.updateContentNote(c.id, "::var{y=3}", Clock.System.now().toEpochMilliseconds())
        waitForPane("↗ B", "↗ C", "1 · 3")
    }

    // The picker offers neither the open note nor a note of the Corbeille, even when they come first
    @Test
    fun thePickerLeavesOutTheOpenNoteAndTheCorbeille() = runBlocking {
        val a = note(A, "A", "début")
        note(C, "C", "")
        app.noteRepository.deleteNote(app.liveNotes().single { it.uuid == C }.id)
        note(B, "B", "")
        val folder = app.liveFolders().single { it.id == folderId }
        app.ui { app.clickNote(folder, a) }
        app.waitForEditorText("début")

        val button = app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_note_link }
        val dialogs = app.noteeManager.dialogs.size
        app.ui { button.action!!() }
        app.waitUntil("the picker opens") { app.noteeManager.dialogs.size > dialogs }
        app.confirmDialog()
        app.waitForEditorText("début\n\n::note[B]{b=$B}\n\n")
    }

    // The name the picker writes is one a formula reads: an accented title keeps its letters, and a
    // title that is a word formulas keep for themselves gets a rank
    @Test
    fun aPickedTitleGivesANameThatAFormulaReads() = runBlocking {
        note(B, "Dépenses été", "::var{x=5}")
        note(C, "Or", "::var{x=7}")
        openA("début")
        app.ui { app.editorViewModel.linkNote(app.bufferId, NoteLinkChoice(0, B, "Dépenses été", "Notes")) }
        app.waitUntil("B is linked") { "{dépenses_été=$B}" in app.editorText }
        app.ui { app.editorViewModel.linkNote(app.bufferId, NoteLinkChoice(0, C, "Or", "Notes")) }
        app.waitUntil("C is linked") { "::note[Or]{" in app.editorText }
        assertTrue("::note[Or]{or_2=$C}" in app.editorText, app.editorText)
        app.type(app.editorText + "\$dépenses_été.x · \$or_2.x")
        waitForPane("début", "↗ Dépenses été", "↗ Or", "5 · 7")
    }

    // Following a link between notes: a quiet back arrow appears in the rendered pane, and clicking
    // it returns to the note that held the link
    @Test
    fun followingANoteLinkShowsQuietBackArrowAndClickingItNavigatesBack() = runBlocking {
        val b = note(B, "Exemple", "Contenu de la note Exemple")
        val a = openA("::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        waitForPane("↗ Exemple", "Voir l'exemple")

        val uiState = app.compositionViewModel.compositionUiState
        assertEquals(false, uiState.canNavigateBackStateFlow.value, "initially cannot navigate back")

        // Follow the link by clicking the chip's open action
        val chip = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
        app.ui { chip.uiState.onOpen?.invoke() }

        // The target note opens
        app.waitUntil("Exemple is open") { app.openNoteId == b.id }
        assertEquals(b.id, app.openNoteId)
        app.waitForEditorText("Contenu de la note Exemple")

        // Quiet back arrow appears in the rendered pane
        app.waitUntil("can navigate back") { uiState.canNavigateBackStateFlow.value }
        assertTrue(uiState.canNavigateBackStateFlow.value, "quiet back arrow is shown after following a link")

        // Clicking the back arrow returns to origin note A
        app.ui { uiState.onNavigateBack() }

        // Origin note A is open again
        app.waitUntil("A is open again") { app.openNoteId == a.id }
        assertEquals(a.id, app.openNoteId)
        assertEquals("::note[Exemple]{ex=$B}\n\nVoir l'exemple", app.editorText)

        // Quiet back arrow goes once back at the start of navigation history
        app.waitUntil("cannot navigate back anymore") { !uiState.canNavigateBackStateFlow.value }
        assertEquals(false, uiState.canNavigateBackStateFlow.value, "quiet back arrow hidden at root")
    }

    // Following a chain of note links (A -> B -> C) navigates back step by step (C -> B -> A)
    @Test
    fun followingAChainOfNoteLinksNavigatesBackStepByStep() = runBlocking {
        note(C, "Dernière", "Fin de la chaîne")
        val b = note(B, "Étape", "::note[Dernière]{c=$C}\n\nMilieu")
        val a = openA("::note[Étape]{b=$B}\n\nDébut")
        waitForPane("↗ Étape", "Début")

        val uiState = app.compositionViewModel.compositionUiState

        // Step 1: Follow link to B
        val chipB = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
        app.ui { chipB.uiState.onOpen?.invoke() }
        app.waitUntil("B is open") { app.openNoteId == b.id }
        waitForPane("↗ Dernière", "Milieu")
        assertTrue(uiState.canNavigateBackStateFlow.value)

        // Step 2: Follow link to C
        val chipC = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
        app.ui { chipC.uiState.onOpen?.invoke() }
        app.waitUntil("C is open") { app.liveNotes().singleOrNull { it.id == app.openNoteId }?.title == "Dernière" }
        waitForPane("Fin de la chaîne")
        assertTrue(uiState.canNavigateBackStateFlow.value)

        // Step 3: Click back arrow once -> returns to B
        app.ui { uiState.onNavigateBack() }
        app.waitUntil("back to B") { app.openNoteId == b.id }
        waitForPane("↗ Dernière", "Milieu")
        assertTrue(uiState.canNavigateBackStateFlow.value, "still can navigate back to A")

        // Step 4: Click back arrow again -> returns to origin A
        app.ui { uiState.onNavigateBack() }
        app.waitUntil("back to A") { app.openNoteId == a.id }
        waitForPane("↗ Étape", "Début")
        app.waitUntil("cannot navigate back anymore") { !uiState.canNavigateBackStateFlow.value }
        assertEquals(false, uiState.canNavigateBackStateFlow.value)
    }

    private companion object {
        const val A = "a0a0a0a0-0000-4000-8000-000000000001"
        const val B = "b0b0b0b0-0000-4000-8000-000000000001"
        const val C = "c0c0c0c0-0000-4000-8000-000000000001"
    }
}
