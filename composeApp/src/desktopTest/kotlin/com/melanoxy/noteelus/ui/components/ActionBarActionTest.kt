package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.domain.entities.HookEntity
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.HookElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// What a button, a menu or a click in the explorer sends. No action may stop the app or show the
// name of its class: one that is not built yet says it is coming soon
class ActionBarActionTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    // What a coroutine of the ViewModel threw, where no caller sees it
    private val uncaught = CopyOnWriteArrayList<Throwable>()

    @BeforeTest
    fun recordWhatIsThrownInEnglish() {
        Locale.setDefault(Locale.US)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @AfterTest
    fun restore() {
        app.close()
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    // Every action, with this element in the ones that carry one. Each action is nested in
    // ActionBarAction and each object has its INSTANCE: sealedSubclasses needs kotlin-reflect,
    // which the tests do not have
    private fun everyAction(element: ExplorerElement?): List<ActionBarAction> =
        ActionBarAction::class.java.declaredClasses
            .filter { ActionBarAction::class.java.isAssignableFrom(it) }
            .mapNotNull { actionClass ->
                when (actionClass) {
                    ActionBarAction.SelectExplorerItem::class.java -> element?.let { ActionBarAction.SelectExplorerItem(it) }
                    ActionBarAction.ExplorerHighlightChanged::class.java -> ActionBarAction.ExplorerHighlightChanged(element)
                    else -> actionClass.fields.firstOrNull { it.name == "INSTANCE" }?.get(null) as? ActionBarAction
                        ?: fail("Give a sample of ${actionClass.simpleName}")
                }
            }

    @Test
    fun noActionStopsTheAppOrShowsAClassName() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        val note = notes.single()
        // Nothing writes a hook yet, but the explorer shows one if the database has it
        val hook = HookElement(1, "Hook", folder, HookEntity(id = 1, noteId = note.id, name = "Hook", position = "0"))
        val failures = mutableListOf<String>()

        // ActionBarAction has 22 actions: a list that misses some would let them through
        assertEquals(22, everyAction(hook).size, "the actions found")

        // Each action once with nothing highlighted, then once with each kind of element. The note
        // and the folder come last: their round deletes them
        listOf(null, hook, NoteElement(note.id, note.title, emptyList(), folder, note),
            FolderElement(folder.id, folder.name, emptyList(), folder)).forEach { element ->

            everyAction(element).forEach { action ->
                runCatching {
                    app.ui {
                        app.sharedComponentViewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element))
                        app.sharedComponentViewModel.onActionClick(action)
                    }
                }.onFailure { failures += "${action.javaClass.simpleName} on ${element?.name} throws ${it.cause ?: it}" }
            }

            // A click on the confirm button of each dialog the round opened, as App does
            app.noteeManager.dialogs.forEach { dialog ->
                runCatching { withContext(Dispatchers.Main) { dialog.onConfirmation() } }
                    .onFailure { failures += "a dialog on ${element?.name} throws $it" }
            }
            app.noteeManager.dialogs.clear()
            app.settle()
        }

        uncaught.forEach { failures += "a coroutine throws $it" }
        app.noteeManager.snackbars.map { it.toTextString() }
            .filter { "ActionBarAction" in it || "@" in it }
            .forEach { failures += "a snackbar shows '$it'" }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun eachActionNotBuiltYetSaysItIsComingSoon() = runBlocking {
        listOf(
            ActionBarAction.OpenNoteeSettings,
            ActionBarAction.BookmarkCurrentNote,
            ActionBarAction.ImportNote,
            ActionBarAction.DownloadCurrentNote,
            ActionBarAction.DownloadCurrentFolder,
            ActionBarAction.ExportCurrentNoteAsImage,
            ActionBarAction.ExportCurrentNoteAsPdf,
            ActionBarAction.ShareCurrentNote,
            ActionBarAction.CopyExplorerSelectedItem,
            ActionBarAction.CutExplorerSelectedItem,
            ActionBarAction.PasteExplorerSelectedItem,
            ActionBarAction.FocusSelectedExplorerElementOnExplorer,
        ).forEach { action ->
            app.noteeManager.snackbars.clear()

            app.ui { app.sharedComponentViewModel.onActionClick(action) }

            assertEquals(
                listOf("Coming soon"),
                app.noteeManager.snackbars.map { it.toTextString() },
                action.javaClass.simpleName
            )
        }
    }
}
