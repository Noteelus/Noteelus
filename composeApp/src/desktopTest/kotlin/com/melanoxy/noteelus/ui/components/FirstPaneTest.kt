package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

// The view a phone opens on is the rendered pane, never the raw markup; desktop keeps the editor
class FirstPaneTest {

    private var app: EditorTestApp? = EditorTestApp()

    @AfterTest
    fun tearDown() {
        app?.close()
        app = null
    }

    @Test
    fun aPhoneStartsOnTheRenderedPaneAndDesktopOnTheEditor() {
        assertEquals(1, firstPaneIndex(isDesktop = false))
        assertEquals(0, firstPaneIndex(isDesktop = true))
    }

    @Test
    fun aPhonesViewModelOpensOnThePaneAndItsSwitchGoesToTheEditor() {
        val phone = SharedComponentViewModel(isDesktop = false)
        val index = phone.twoPaneLayoutUiState.paneIndexStateFlow
        assertEquals(1, index.value)
        phone.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked)
        assertEquals(0, index.value)
    }

    @Test
    fun theViewTheUserChoseIsKeptAndTheSwitchStillGoesToTheEditor() {
        val viewModel = checkNotNull(app).sharedComponentViewModel
        val index = viewModel.twoPaneLayoutUiState.paneIndexStateFlow
        // Desktop tests run as desktop: the first view is the editor
        assertEquals(firstPaneIndex(isDesktop = true), index.value)
        viewModel.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked)
        assertEquals(1, index.value)
        viewModel.showEditor()
        assertEquals(0, index.value)
    }

    @Test
    fun initializingWithVaultOnMainImmediateDoesNotThrowNullPointer() {
        app?.close()
        app = null
        val sealedApp = EditorTestApp(withVault = true)
        try {
            var created: SharedComponentViewModel? = null
            SwingUtilities.invokeAndWait {
                created = SharedComponentViewModel()
            }
            assertNotNull(created)
        } finally {
            sealedApp.close()
        }
    }
}
