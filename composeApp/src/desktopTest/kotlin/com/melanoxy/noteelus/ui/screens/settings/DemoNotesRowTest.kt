package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.demo.DEMO_NOTES
import com.melanoxy.noteelus.data.demo.DEMO_WELCOME
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.settings_demo_notes
import noteelus.composeapp.generated.resources.settings_demo_notes_action
import noteelus.composeapp.generated.resources.settings_demo_notes_detail
import noteelus.composeapp.generated.resources.snackbar_demo_notes_already_there
import noteelus.composeapp.generated.resources.snackbar_demo_notes_created
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Réglages > Notes et données > Notes de démonstration: Créer makes the demo, opens « Bienvenue »
// and says how many notes it made; a second click adds nothing and says so
class DemoNotesRowTest {

    private val app = EditorTestApp()

    @AfterTest
    fun tearDown() = app.close()

    private fun hasText(text: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    private suspend fun noteCount() = app.noteRepository.getNotesTreeFlow().first().allNotes.size

    @Test
    fun createMakesTheDemoOnceAndSaysHowManyNotes() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                )
            }
        }.use { scene ->
            val label = getString(Res.string.settings_demo_notes)
            val create = getString(Res.string.settings_demo_notes_action)
            scene.scrollIntoView(hasText(label))
            app.settle()
            assertTrue(scene.texts.any { it.first == getString(Res.string.settings_demo_notes_detail) }, "the row says what the notes are")

            scene.clickOn(hasText(create))
            app.waitUntil("the demo is made", 10_000) { noteCount() == DEMO_NOTES.size }
            app.waitUntil("the snackbar says how many notes") { app.noteeManager.snackbars.isNotEmpty() }
            assertEquals(
                getString(Res.string.snackbar_demo_notes_created, DEMO_NOTES.size),
                (app.noteeManager.snackbars.single() as NativeText.StringText).text,
            )
            val welcome = app.noteRepository.getNotesByUuidsFlow(listOf(DEMO_WELCOME.uuid)).first().single()
            app.waitUntil("« Bienvenue » is open") { app.openNoteId == welcome.id }

            scene.clickOn(hasText(create))
            app.waitUntil("the second click says something") { app.noteeManager.snackbars.size == 2 }
            assertEquals(getString(Res.string.snackbar_demo_notes_already_there), (app.noteeManager.snackbars.last() as NativeText.StringText).text)
            assertEquals(DEMO_NOTES.size, noteCount())
        }
    }
}
