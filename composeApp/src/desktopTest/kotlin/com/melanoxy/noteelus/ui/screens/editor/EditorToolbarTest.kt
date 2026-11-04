package com.melanoxy.noteelus.ui.screens.editor

import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The buttons of the editor's toolbar and the entries of its menus
class EditorToolbarTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun inEnglish() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun restore() {
        app.close()
        Locale.setDefault(realLocale)
    }

    // Fichier joint alone is not built yet. Media opens a dialog, Undo and Redo with nothing to
    // undo or redo do nothing, and the others write in the note
    @Test
    fun onlyTheJoinedFileSaysItIsComingSoon() = runBlocking {
        val toolbarItems = app.editorViewModel.editorUiState.toolbarItemList.value
        val actions = toolbarItems.mapNotNull { it.action } +
                toolbarItems.flatMap { it.dropdownItems.orEmpty() }.map { it.action }

        actions.forEach { app.ui(it) }
        app.settle()

        assertEquals(1, app.noteeManager.dialogs.size)
        assertEquals(listOf("Coming soon"), app.noteeManager.snackbars.map { it.toTextString() })
    }
}
