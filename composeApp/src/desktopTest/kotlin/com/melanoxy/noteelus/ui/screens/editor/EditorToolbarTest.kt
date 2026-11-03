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

    // Only Media is built: it opens a dialog. The others say they are coming soon, they do not
    // show the name of their action
    @Test
    fun aButtonNotBuiltYetSaysItIsComingSoon() = runBlocking {
        val toolbarItems = app.editorViewModel.editorUiState.toolbarItemList.value
        val actions = toolbarItems.mapNotNull { it.action } +
                toolbarItems.flatMap { it.dropdownItems.orEmpty() }.map { it.action }

        actions.forEach { app.ui(it) }

        assertEquals(1, app.noteeManager.dialogs.size)
        assertEquals(
            List(actions.size - 1) { "Coming soon" },
            app.noteeManager.snackbars.map { it.toTextString() }
        )
    }
}
