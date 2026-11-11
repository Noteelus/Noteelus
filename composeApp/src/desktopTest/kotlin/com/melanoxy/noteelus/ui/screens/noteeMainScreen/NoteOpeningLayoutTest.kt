package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// « Ouverture d'une note »: the compact layout or the full one at launch, the two arrows switching
// the open window, and Réglages leaving the compact layout since their panel is not in it
class NoteOpeningLayoutTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val minimal get() = app.noteeManager.isOnMinimalistVersionStateFlow.value

    @Test
    fun theAppOpensCompactWhenTheSettingSaysMinimal() = runBlocking {
        app.userPreferencesRepository.setEditorStartInMinimalistMode(true)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use {
            app.waitUntil("the compact layout") { minimal }
            assertTrue(app.tabs.isMinimalStateFlow.value, "the tab bar follows: new note shown, arrows pressed")
        }
    }

    @Test
    fun theAppOpensFullWhenTheSettingSaysAvance() = runBlocking {
        app.userPreferencesRepository.setEditorStartInMinimalistMode(false)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use {
            app.settle()
            assertEquals(false, minimal)
        }
    }

    @Test
    fun theTwoArrowsSwitchTheOpenWindowWithoutChangingTheSetting() = runBlocking {
        app.userPreferencesRepository.setEditorStartInMinimalistMode(true)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use {
            app.waitUntil("the compact layout") { minimal }
            app.noteeManager.toggleIsOnMinimalistVersion()
            assertEquals(false, minimal)
            assertTrue(app.userPreferencesRepository.userPreferencesFlow.first().isEditorStartInMinimalistMode)
        }
    }

    @Test
    fun reglagesLeaveTheCompactLayoutToShowTheirPanel() = runBlocking {
        app.noteeManager.setIsOnMinimalistVersion(true)
        app.sharedComponentViewModel.openSettings()
        assertEquals(false, minimal)
        assertTrue(app.sharedComponentViewModel.isSettingsOpenStateFlow.value)
    }
}
