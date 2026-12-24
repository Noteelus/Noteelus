package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.feature.settings.SettingsScreen
import com.melanoxy.noteelus.feature.settings.SettingsSection
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// On the Mac, turning the auto backup on asks for a folder first; once on, the app backs up
class SettingsBackupTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private val autoBackup: (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Sauvegarde automatique" } == true
    }

    private fun settings() = TestScene {
        NoteeTheme {
            SettingsScreen(
                onClose = {},
                userPreferencesRepository = app.userPreferencesRepository,
                noteRepository = app.noteRepository,
                sharedComponentViewModel = app.sharedComponentViewModel,
                fileStorageManager = app.fileStorageManager,
                filePicker = app.filePicker,
                initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
            )
        }
    }

    @Test
    fun withoutAFolderChosenTheSwitchStaysOff() = runBlocking {
        app.filePicker.folderAnswer = null
        settings().use { screen ->
            app.settle()
            screen.scrollIntoView(autoBackup)
            screen.clickOn(autoBackup)
            app.settle()
            assertEquals(false, app.userPreferencesRepository.userPreferencesFlow.first().autoBackupEnabled)
        }
    }

    @Test
    fun aFolderChosenTurnsItOnAndABackupIsWritten() = runBlocking {
        app.folder("Dossier", "Note" to "texte")
        app.filePicker.folderAnswer = "/Users/me/Sauvegardes"
        settings().use { screen ->
            app.settle()
            screen.scrollIntoView(autoBackup)
            screen.clickOn(autoBackup)
            app.waitUntil("the backup is on, in the folder chosen") {
                val settings = app.userPreferencesRepository.userPreferencesFlow.first()
                settings.autoBackupEnabled && settings.autoBackupFolder == "/Users/me/Sauvegardes"
            }
            app.waitUntil("a backup is written at once") { app.backupFolder.writes.isNotEmpty() }
            assertTrue(app.backupFolder.writes.single().startsWith("Noteelus-auto-"))
        }
    }
}
