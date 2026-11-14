package com.melanoxy.noteelus.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.NoteNavigationHistory
import com.melanoxy.noteelus.ui.components.items.lock.KeptScroll
import com.melanoxy.noteelus.ui.components.items.lock.LocalKeptScroll
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

private const val WAIT = 10_000L

// What the pane's scroll range may differ by for the same place: far less than one paragraph
private const val TOLERANCE = 600

// Back's history, the pass of 14 November: a note comes back where it was scrolled, and a note of a
// locked container is nowhere in it
class PixelPassHistoryTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val session = app.noteRepository.noteEditorSession
    private val password = "pain-et-lait"
    private val kept = KeptScroll()
    private val long = (1..120).joinToString("\n\n") { "paragraphe $it" }

    @AfterTest
    fun close() = app.close()

    private fun offsetOf(scene: TestScene): Int {
        var found = 0
        scene.allBoundsOf { node ->
            val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            if (range != null && node.config.getOrNull(SemanticsActions.ScrollBy) != null) found = range.value().toInt()
            false
        }
        return found
    }

    private fun pane() = TestScene {
        // A fresh memory of the scroll: the default one is the process's, shared by every test
        CompositionLocalProvider(LocalKeptScroll provides kept) {
            NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
        }
    }

    // A note reached through a link, and Back: the note before it comes back where it was scrolled, not
    // at its top
    @Test
    fun backFromALinkedNoteReturnsToThePreviousNoteWhereItWasScrolled() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Long" to long, "Court" to "un mot de passage")
        val (first, second) = notes.map { it.id }
        pane().use { scene ->
            session.openNote(first)
            app.waitForEditorText(long)
            app.waitUntil("the pane is drawn", WAIT) { scene.texts.any { it.first.contains("paragraphe 1") } }
            scene.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null
            }, 3_000f)
            app.waitUntil("the pane is scrolled", WAIT) { scene.clockMillis += 100; offsetOf(scene) > 0 }
            app.settle()
            val before = offsetOf(scene)

            // The link's chip: the short note opens at its top, shorter than where the long one was
            session.openNote(second, byLink = true)
            app.waitUntil("the short note is drawn", WAIT) { scene.texts.any { it.first.contains("un mot de passage") } }
            app.waitUntil("the short note is at its top", WAIT) { scene.clockMillis += 100; offsetOf(scene) == 0 }

            assertTrue(session.navigateBack())
            app.waitUntil("the long note is back", WAIT) { scene.clockMillis += 100; scene.texts.any { it.first.startsWith("paragraphe") } }
            // The pane's scroll range is an estimate from the items measured: a few units apart is the same place
            val deadline = System.currentTimeMillis() + 6_000
            while (System.currentTimeMillis() < deadline && abs(offsetOf(scene) - before) > TOLERANCE) {
                scene.clockMillis += 100
                app.settle()
            }
            assertTrue(abs(offsetOf(scene) - before) <= TOLERANCE, "Back left the previous note at ${offsetOf(scene)}, not where it was scrolled, at $before")
        }
    }

    // ---- THE NOTES OF A LOCKED CONTAINER ----

    private fun entries(state: NoteNavigationHistory.State) = (state.back + listOfNotNull(state.current) + state.forward).map { it.noteId }

    private data class Places(val welcome: Long, val secret: Long, val other: Long, val containerId: Long)

    // « Bienvenue » and « Autre » in a plain container, « Codes secrets » in a folder of an encrypted one
    private suspend fun places(): Places {
        val containerId = app.noteRepository.createContainer("Coffre")
        val folder = app.noteRepository.createFolder(FolderEntity(name = "Santé", containerId = containerId))
        val secret = app.noteRepository.createNote(NotePlace.Folder(folder), "Codes secrets", "le texte du coffre", Uuid.random().toString())
        vault.encrypt(containerId, password.toCharArray())
        val plain = app.noteRepository.createContainer("Travail")
        val welcome = app.noteRepository.createNote(NotePlace.Container(plain), "Bienvenue", "bonjour", Uuid.random().toString())
        val other = app.noteRepository.createNote(NotePlace.Container(plain), "Autre", "autre texte", Uuid.random().toString())
        return Places(welcome, secret, other, containerId)
    }

    // Bienvenue, the note of the container, another note; the container is locked. The step of the locked
    // note is nowhere, in neither direction, and Back goes to the note before it, never to a note that
    // was not in the history: nothing of the container shows, and nothing takes its place
    @Test
    fun aLockedNoteIsNowhereInTheHistoryAndBackPassesItOver() = runBlocking<Unit> {
        val (welcome, secret, other, containerId) = places()
        session.openNote(welcome)
        session.openNote(secret)
        app.waitForEditorText("le texte du coffre")
        session.openNote(other)
        app.waitForEditorText("autre texte")
        assertEquals(listOf(welcome, secret, other), entries(session.historyStateFlow.value))

        assertTrue(vault.lock(containerId))
        assertEquals(listOf(welcome, other), entries(session.historyStateFlow.value), "a step of the locked container is still in the history")
        assertTrue(session.navigateBack())
        app.waitForEditorText("bonjour")
        assertEquals(welcome, app.openNoteId, "Back did not land on the note before the locked one")
        assertFalse(session.navigateBack(), "there was no note before it")
        assertTrue(session.navigateForward())
        app.waitForEditorText("autre texte")
        assertFalse(session.navigateForward())
        assertEquals(other, app.openNoteId)
    }

    // The note of the locked container was open when it was locked: the editor is left empty, and Back
    // goes to the note it was reached from. Nothing of the locked note stays in the history
    @Test
    fun theNoteOpenAtTheLockLeavesNoStepAndBackGoesToTheNoteItWasReachedFrom() = runBlocking<Unit> {
        val (welcome, secret, _, containerId) = places()
        session.openNote(welcome)
        session.openNote(secret, byLink = true)
        app.waitForEditorText("le texte du coffre")
        assertEquals(welcome, session.historyStateFlow.value.linkOrigin)

        assertTrue(vault.lock(containerId))
        val after = session.historyStateFlow.value
        assertEquals(listOf(welcome), entries(after))
        assertNull(after.linkOrigin, "the way back to a link's origin shows with no note open")
        assertTrue(session.navigateBack())
        app.waitForEditorText("bonjour")
        assertEquals(welcome, app.openNoteId)
        assertFalse(secret in entries(session.historyStateFlow.value))
    }

    // A note that came from the locked one by its link no longer has the way back to it: the arrow would
    // have shown the locked note's title
    @Test
    fun theArrowBackToALockedNoteIsGone() = runBlocking<Unit> {
        val (welcome, secret, other, containerId) = places()
        session.openNote(welcome)
        session.openNote(secret)
        app.waitForEditorText("le texte du coffre")
        session.openNote(other, byLink = true)
        app.waitForEditorText("autre texte")
        assertEquals(secret, session.historyStateFlow.value.linkOrigin)

        assertTrue(vault.lock(containerId))
        assertNull(session.historyStateFlow.value.linkOrigin, "the arrow still leads back to the locked note")
        assertEquals(listOf(welcome, other), entries(session.historyStateFlow.value))
    }

    // A step whose note is gone (deleted by Drive from another device, which the history was not told of)
    // is passed over the same way, and never replaced by another note
    @Test
    fun aStepWhoseNoteIsGoneIsPassedOver() = runBlocking<Unit> {
        val (welcome, secret, other, _) = places()
        val third = app.noteRepository.createNote(NotePlace.Container(app.noteRepository.createContainer("Autre conteneur")), "Troisième", "troisième", Uuid.random().toString())
        session.openNote(welcome)
        session.openNote(third)
        app.waitForEditorText("troisième")
        session.openNote(other)
        app.waitForEditorText("autre texte")
        app.noteDao.softDelete(third, System.currentTimeMillis())

        assertTrue(session.navigateBack())
        app.waitForEditorText("bonjour")
        assertEquals(welcome, app.openNoteId, "Back landed on another note than the one before the gone one")
        assertFalse(secret in entries(session.historyStateFlow.value))
    }
}
