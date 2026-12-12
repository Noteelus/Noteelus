@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.top_bar_search_scope_active_named
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopPureTopBarTest {

    private val app = EditorTestApp(defaultSpaceName = "Personnel")
    private val repository = app.noteRepository
    private val viewModel = app.sharedComponentViewModel
    private val realLocale = Locale.getDefault()
    private var isPaletteOpen by mutableStateOf(true)
    private var openedNoteIds = mutableListOf<Long>()

    private val screen = TestScene(width = 1000, height = 720, density = 1f) {
        NoteeTheme(themeMode = ThemeMode.Light) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopEnd) {
                DesktopPureTopBar(
                    actionBarUiState = viewModel.actionBarUiState,
                    onToggleFindInNote = {},
                    isPaletteOpen = isPaletteOpen,
                    onPaletteOpenChange = { isPaletteOpen = it },
                    inTitleBar = true,
                    onOpenDeepSearchResult = { occ, _ -> openedNoteIds += occ.noteId },
                )
            }
        }
    }

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
        screen.close()
        app.close()
    }

    @Test
    fun deepSearchPopupRendersAcrossSpacesWithoutSubcomposeCrashOrRightClipping() = runBlocking {
        val f1 = repository.createFolder(FolderEntity(name = "Voyages"))
        val persoNoteId = repository.createNote(
            NotePlace.Folder(f1),
            "Vacances Japon",
            "Billets et budget transport pour Tokyo.",
            "u-perso-1",
        )
        val workId = repository.createSpace("Travail", AccentColor.Blue, null)
        repository.selectSpace(workId)
        val f2 = repository.createFolder(FolderEntity(name = "Produit"))
        val workNoteId = repository.createNote(
            NotePlace.Folder(f2),
            "Planification Q3",
            "Ligne 1\nValidation du budget Q3 vendredi matin.\nLigne 3",
            "u-work-1",
        )
        // Active Space is now Travail (workId)
        assertEquals(workId, repository.activeSpaceIdFlow.value)

        app.waitUntil("popup is open") { screen.popupCount == 1 }
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        screen.typeText("budget")

        // Wait for deep search results across BOTH Spaces + live preview line
        app.waitUntil("deep search results and preview appear across both Spaces") {
            val labels = screen.popupTexts.map { it.first }
            labels.any { it.contains("Planification Q3") } &&
                labels.any { it.contains("Vacances Japon") } &&
                labels.any { it.contains("Validation du budget Q3") }
        }

        // Verify every rendered text node in the popup stays within the 680dp panel & 1000px window (no clipping)
        val popupTexts = screen.popupTexts
        assertTrue(popupTexts.isNotEmpty())
        popupTexts.forEach { (label, rect) ->
            assertTrue(rect.left >= 0f, "Popup text clipped on left ($label): $rect")
            assertTrue(rect.right <= 1000f, "Popup text clipped on right ($label): $rect")
            assertTrue(rect.width <= 682f, "Popup text wider than 680dp ($label): $rect")
        }
        assertTrue(
            popupTexts.any { it.first.contains("2 matches") && it.first.contains("2 notes") },
            "Right-aligned summary missing or truncated: ${popupTexts.map { it.first }}",
        )

        // ArrowDown navigation works without crash
        screen.pressKey(Key.DirectionDown)
        app.settle()

        // Scope filter to Active Space ("Travail") hides "Personnel" results
        val activeScopeLabel = getString(Res.string.top_bar_search_scope_active_named, "Travail")
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == activeScopeLabel } == true }
        app.waitUntil("active space filter hides other Space note") {
            val labels = screen.popupTexts.map { it.first }
            labels.any { it.contains("Planification Q3") } &&
                labels.none { it.contains("Vacances Japon") }
        }

        // Pressing Enter opens the selected occurrence
        screen.pressKey(Key.Enter)
        app.waitUntil("pressing Enter opens matched note") {
            openedNoteIds.contains(workNoteId)
        }
        assertTrue(!openedNoteIds.contains(persoNoteId))
    }
}
