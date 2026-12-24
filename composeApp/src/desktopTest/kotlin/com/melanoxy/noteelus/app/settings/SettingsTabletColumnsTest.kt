package com.melanoxy.noteelus.app.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.common.window.WindowClass
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.window.LocalWindowClass
import com.melanoxy.noteelus.feature.settings.SettingsScreen
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// On a wide tablet the groups stand in two columns: a search still leads to a row of the right one
class SettingsTabletColumnsTest {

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
    fun aSearchResultOfTheRightColumnOpensAndComesIntoSight() = runBlocking {
        TestScene(width = 1200, height = 260) {
            NoteeTheme {
                CompositionLocalProvider(LocalWindowClass provides WindowClass.Tablet) {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        filePicker = app.filePicker,
                        initialSearchQuery = "Thème",
                    )
                }
            }
        }.use { screen ->
            app.settle()
            screen.renderFrame()
            // The result in the card above the columns, then the row of the section it leads to
            val before = screen.fullBoundsOf(says("Fond sombre"))
            assertTrue(before == null || before.bottom > 260, "out of sight before the jump: $before")
            screen.clickOn(says("Thème"))
            repeat(40) {
                delay(25)
                screen.clockMillis += 50
                screen.renderFrame()
            }
            val row = screen.fullBoundsOf(says("Fond sombre"))
            assertNotNull(row)
            assertTrue(row.left > 600, "in the right column: $row")
            assertTrue(row.top >= 0 && row.bottom <= 260, "in sight: $row")
        }
    }
}
