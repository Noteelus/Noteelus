package com.melanoxy.noteelus.app.settings

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.feature.settings.SettingsScreen
import com.melanoxy.noteelus.feature.settings.SettingsSection
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// The desktop app does not follow its window: Réglages never offers « Mode tablette » there
class TabletModeRowTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun says(text: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    @Test
    fun theDesktopHasNoTabletModeRow() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    filePicker = app.filePicker,
                    tabletSettings = TabletSettings(InMemoryDeviceSettings()),
                    initialExpandedSections = setOf(SettingsSection.APPEARANCE),
                )
            }
        }.use { screen ->
            app.settle()
            // The section is there and open, so that the row's absence means something
            assertNotNull(screen.fullBoundsOf(says("Thème")))
            assertNull(screen.fullBoundsOf(says("Mode tablette")))
        }
    }
}
