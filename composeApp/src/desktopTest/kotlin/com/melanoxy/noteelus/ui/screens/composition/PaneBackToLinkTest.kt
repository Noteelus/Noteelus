package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_back_to_previous_note
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The quiet way back the rendered pane shows after a link between notes was followed (the backlog's
// row N): only on the note the link led to, named by the note it leads back to, and gone as soon as
// a note is opened any other way
class PaneBackToLinkTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private var place by mutableStateOf(PaneBackPlace.UnderTheBand)
    private var isTouch by mutableStateOf(false)

    private val scene = TestScene {
        CompositionLocalProvider(LocalPaneBackPlace provides place, LocalPaneIsTouch provides isTouch) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }
    }

    private val back = runBlocking { getString(Res.string.composition_back_to_previous_note) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private var folderId = 0L

    private suspend fun note(uuid: String, title: String, content: String): NoteEntity {
        if (folderId == 0L) folderId = app.folderDao.upsert(FolderEntity(name = "Notes"))
        val id = app.noteDao.upsert(NoteEntity(folderId = folderId, title = title, content = content, uuid = uuid))
        return app.liveNotes().single { it.id == id }
    }

    private fun isDescribed(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }

    // The way back as the screen shows it: where it is, null when the pane shows none
    private fun backBounds(): Rect? = scene.boundsOf(isDescribed(back))

    private fun shows(text: String) = scene.texts.any { it.first == text }

    private suspend fun open(note: NoteEntity) {
        session.openNote(note.id)
        app.waitUntil("the pane shows ${note.title}") { scene.renderFrame(); app.openNoteId == note.id && shows(note.content.lines().last()) }
    }

    // A click on the chip of the note with this title, on the screen
    private suspend fun follow(title: String, to: NoteEntity) {
        val chip = scene.texts.first { title in it.first }.second
        scene.clickAt(chip.center.x, chip.center.y)
        app.waitUntil("the link opened ${to.title}") { scene.renderFrame(); app.openNoteId == to.id && shows(to.content.lines().last()) }
    }

    private suspend fun clickBack() {
        app.waitUntil("the pane shows the way back") { scene.renderFrame(); backBounds() != null }
        val bounds = backBounds()!!
        scene.clickAt(bounds.center.x, bounds.center.y)
    }

    private suspend fun noWayBackShows(why: String) {
        app.settle()
        scene.renderFrame()
        assertNull(backBounds(), why)
    }

    @Test
    fun theWayBackShowsOnlyOnTheNoteALinkLedToAndLeadsBackToTheNoteItIsIn() = runBlocking {
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val other = note(C, "Autre", "Une autre note")
        val welcome = note(A, "Bienvenue", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(other)
        open(welcome)
        noWayBackShows("a note opened from the explorer has a note before it, but no link led to it")

        follow("Exemple", example)
        app.waitUntil("the way back names the note it leads to") { scene.renderFrame(); backBounds() != null && shows("Bienvenue") }

        clickBack()
        app.waitUntil("Bienvenue is back") { scene.renderFrame(); app.openNoteId == welcome.id && shows("Voir l'exemple") }
        noWayBackShows("back on the note the link is in")
        assertEquals(other.id, session.historyStateFlow.value.back.last().noteId, "Précédent goes on to the note before it")

        // Suivant comes to the note the link led to again, with its way back
        session.navigateForward()
        app.waitUntil("the way back shows again") { scene.renderFrame(); app.openNoteId == example.id && backBounds() != null }
    }

    @Test
    fun aNoteOpenedAnotherWayHasNoWayBack() = runBlocking {
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val other = note(C, "Autre", "Une autre note")
        val welcome = note(A, "Bienvenue", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(welcome)
        follow("Exemple", example)
        app.waitUntil("the way back shows") { scene.renderFrame(); backBounds() != null }

        open(other)
        noWayBackShows("a tab or the explorer opened this one")
    }

    @Test
    fun aChainOfLinksIsWalkedBackOneNoteAtATime() = runBlocking {
        val last = note(C, "Dernière", "Fin de la chaîne")
        val middle = note(B, "Étape", "::note[Dernière]{c=$C}\n\nMilieu")
        val first = note(A, "Départ", "::note[Étape]{b=$B}\n\nDébut")
        open(first)
        follow("Étape", middle)
        follow("Dernière", last)
        app.waitUntil("the way back names the middle note") { scene.renderFrame(); shows("Étape") }

        clickBack()
        app.waitUntil("the middle note is back, its way back naming the first") {
            scene.renderFrame(); app.openNoteId == middle.id && shows("Milieu") && shows("Départ")
        }
        clickBack()
        app.waitUntil("the first note is back") { scene.renderFrame(); app.openNoteId == first.id && shows("Début") }
        noWayBackShows("the first note was opened by no link")
    }

    @Test
    fun theWayBackFollowsTheNoteItLeadsTo() = runBlocking {
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val welcome = note(A, "Bienvenue", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(welcome)
        follow("Exemple", example)
        app.waitUntil("the way back names Bienvenue") { scene.renderFrame(); shows("Bienvenue") }

        // Renamed, as from the explorer of another window
        app.noteRepository.renameNote(welcome.id, "Accueil")
        app.waitUntil("the way back names the note as it is called now") { scene.renderFrame(); shows("Accueil") && !shows("Bienvenue") }

        // Deleted: nothing to lead back to
        app.noteRepository.deleteNote(welcome.id)
        app.waitUntil("the way back is gone with its note") { scene.renderFrame(); backBounds() == null }
        assertEquals(example.id, app.openNoteId)
    }

    // A title of the origin with no letter: the word « Retour » in its place, never an arrow alone
    @Test
    fun aNoteWithNoTitleIsLedBackToByTheWordItself() = runBlocking {
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val untitled = note(A, "", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(untitled)
        follow("Exemple", example)
        app.waitUntil("the way back says $back") { scene.renderFrame(); shows(back) }
    }

    @Test
    fun aFingerGetsALineTallEnoughAndThePointerASmallOne() = runBlocking {
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val welcome = note(A, "Bienvenue", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(welcome)
        follow("Exemple", example)
        app.waitUntil("the way back shows") { scene.renderFrame(); backBounds() != null }
        assertEquals(24f, backBounds()!!.height)
        // Its arrow starts where the note's text does, the 6 dp of its lit shape before it
        val text = scene.texts.first { it.first == "Le texte de l'exemple" }.second
        assertEquals(text.left - 6f, backBounds()!!.left)

        isTouch = true
        app.waitUntil("a finger's line is 40 dp, it is ${backBounds()?.height}") { scene.renderFrame(); backBounds()?.height == 40f }
    }

    // The other place the owner can choose: the arrow alone, in the pane's band
    @Test
    fun inTheBandTheArrowAloneLeadsBack() = runBlocking {
        place = PaneBackPlace.InTheBand
        val example = note(B, "Exemple", "Le texte de l'exemple")
        val welcome = note(A, "Bienvenue", "::note[Exemple]{ex=$B}\n\nVoir l'exemple")
        open(welcome)
        noWayBackShows("no link was followed")
        follow("Exemple", example)
        app.waitUntil("the arrow shows in the band") { scene.renderFrame(); backBounds() != null }
        assertTrue(backBounds()!!.top < 22f, "the arrow is in the band, at ${backBounds()}")
        assertTrue(!shows("Bienvenue"), "the band names no note")

        clickBack()
        app.waitUntil("Bienvenue is back") { scene.renderFrame(); app.openNoteId == welcome.id }
    }

    private companion object {
        const val A = "a0a0a0a0-0000-4000-8000-000000000001"
        const val B = "b0b0b0b0-0000-4000-8000-000000000001"
        const val C = "c0c0c0c0-0000-4000-8000-000000000001"
    }
}
