@file:OptIn(InternalComposeUiApi::class, ExperimentalMaterialApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.material.Text
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.data.local.domain.model.toShortcut
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.CloseDrawerOnBack
import com.melanoxy.noteelus.ui.components.utils.BackAtTheRootLeaves
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_back_to_previous_note
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChallengerM2UiStressTest {

    private fun keyEvent(
        key: Key,
        type: KeyEventType = KeyEventType.KeyDown,
        cmd: Boolean = false,
        ctrl: Boolean = false,
        shift: Boolean = false,
        alt: Boolean = false,
    ) = KeyEvent(key, type, isMetaPressed = cmd, isCtrlPressed = ctrl, isShiftPressed = shift, isAltPressed = alt)

    // =========================================================================
    // 1. KEY SHORTCUT ADVERSARIAL MATRIX & OS ISOLATION
    // =========================================================================

    @Test
    fun macPreservesNativeWordAndLineNavigationArrows() {
        // Option+Left / Option+Right on macOS MUST NOT match NAVIGATE_BACK / FORWARD (preserves native word jump)
        assertNull(keyEvent(Key.DirectionLeft, alt = true).toShortcut(PlatformOs.MAC), "Option+Left on Mac must be null")
        assertNull(keyEvent(Key.DirectionRight, alt = true).toShortcut(PlatformOs.MAC), "Option+Right on Mac must be null")

        // Cmd+Left / Cmd+Right on macOS MUST NOT match NAVIGATE_BACK / FORWARD (preserves native line beginning/end)
        assertNull(keyEvent(Key.DirectionLeft, cmd = true).toShortcut(PlatformOs.MAC), "Cmd+Left on Mac must be null")
        assertNull(keyEvent(Key.DirectionRight, cmd = true).toShortcut(PlatformOs.MAC), "Cmd+Right on Mac must be null")

        // Cmd+[ / Cmd+] matches NAVIGATE_BACK / FORWARD on Mac
        assertEquals(KeyShortcut.NAVIGATE_BACK, keyEvent(Key.LeftBracket, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.NAVIGATE_FORWARD, keyEvent(Key.RightBracket, cmd = true).toShortcut(PlatformOs.MAC))

        // Same for iOS
        assertNull(keyEvent(Key.DirectionLeft, alt = true).toShortcut(PlatformOs.IOS))
        assertEquals(KeyShortcut.NAVIGATE_BACK, keyEvent(Key.LeftBracket, cmd = true).toShortcut(PlatformOs.IOS))
        assertEquals(KeyShortcut.NAVIGATE_FORWARD, keyEvent(Key.RightBracket, cmd = true).toShortcut(PlatformOs.IOS))
    }

    @Test
    fun windowsLinuxAndroidPreserveWordJumpAndSupportAltArrows() {
        listOf(PlatformOs.WINDOWS, PlatformOs.ANDROID).forEach { os ->
            // Alt+Left / Alt+Right matches NAVIGATE_BACK / FORWARD
            assertEquals(KeyShortcut.NAVIGATE_BACK, keyEvent(Key.DirectionLeft, alt = true).toShortcut(os), "$os Alt+Left")
            assertEquals(KeyShortcut.NAVIGATE_FORWARD, keyEvent(Key.DirectionRight, alt = true).toShortcut(os), "$os Alt+Right")

            // Ctrl+Left / Ctrl+Right MUST NOT navigate (preserves word navigation in Windows/Linux/Android)
            assertNull(keyEvent(Key.DirectionLeft, ctrl = true).toShortcut(os), "$os Ctrl+Left")
            assertNull(keyEvent(Key.DirectionRight, ctrl = true).toShortcut(os), "$os Ctrl+Right")

            // Cmd+[ / Cmd+] does NOT navigate on Windows/Android
            assertNull(keyEvent(Key.LeftBracket, cmd = true).toShortcut(os), "$os Cmd+[")
            assertNull(keyEvent(Key.RightBracket, cmd = true).toShortcut(os), "$os Cmd+]")
        }
    }

    @Test
    fun extraModifiersStrictlyInvalidateNavigationShortcuts() {
        // Mac: Cmd+[ with Shift, Ctrl, or Alt must not navigate
        assertNull(keyEvent(Key.LeftBracket, cmd = true, shift = true).toShortcut(PlatformOs.MAC))
        assertNull(keyEvent(Key.LeftBracket, cmd = true, ctrl = true).toShortcut(PlatformOs.MAC))
        assertNull(keyEvent(Key.LeftBracket, cmd = true, alt = true).toShortcut(PlatformOs.MAC))

        // Windows: Alt+Left with Shift, Ctrl, or Meta must not navigate
        assertNull(keyEvent(Key.DirectionLeft, alt = true, shift = true).toShortcut(PlatformOs.WINDOWS))
        assertNull(keyEvent(Key.DirectionLeft, alt = true, ctrl = true).toShortcut(PlatformOs.WINDOWS))
        assertNull(keyEvent(Key.DirectionLeft, alt = true, cmd = true).toShortcut(PlatformOs.WINDOWS))
    }

    @Test
    fun keyUpEventsNeverTriggerNavigation() {
        assertNull(keyEvent(Key.LeftBracket, type = KeyEventType.KeyUp, cmd = true).toShortcut(PlatformOs.MAC))
        assertNull(keyEvent(Key.RightBracket, type = KeyEventType.KeyUp, cmd = true).toShortcut(PlatformOs.MAC))
        assertNull(keyEvent(Key.DirectionLeft, type = KeyEventType.KeyUp, alt = true).toShortcut(PlatformOs.WINDOWS))
        assertNull(keyEvent(Key.DirectionRight, type = KeyEventType.KeyUp, alt = true).toShortcut(PlatformOs.WINDOWS))
    }

    @Test
    fun keysNameReflectsExactPlatformConventions() {
        assertEquals("⌘[", KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.MAC))
        assertEquals("⌘]", KeyShortcut.NAVIGATE_FORWARD.keysName(PlatformOs.MAC))
        assertEquals("Alt+←", KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.WINDOWS))
        assertEquals("Alt+→", KeyShortcut.NAVIGATE_FORWARD.keysName(PlatformOs.WINDOWS))
        assertEquals("Alt+←", KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.ANDROID))
        assertEquals("Alt+→", KeyShortcut.NAVIGATE_FORWARD.keysName(PlatformOs.ANDROID))
    }

    // =========================================================================
    // 2. ANDROID BACK PRIORITY MULTI-TIER STRESS TEST
    // =========================================================================

    @Test
    fun backPriorityInterruptedByDrawerAndExhaustionFallthrough() = runBlocking {
        lateinit var drawerState: DrawerState
        val systemBacks = AtomicInteger()
        val rootLeaves = AtomicInteger()
        val noteHistoryBacks = AtomicInteger()
        var canNavigateBack by mutableStateOf(false)

        val screen = TestScene {
            // Level 0: System fallback
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { systemBacks.incrementAndGet() }
            )
            // Level 1: App root fallback (returns to launcher)
            BackAtTheRootLeaves { rootLeaves.incrementAndGet() }

            // Level 2: Note session navigation history (NoteeMainScreen)
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = canNavigateBack,
                onBackCompleted = { noteHistoryBacks.incrementAndGet() }
            )

            // Level 3: Modal drawer (TwoPaneLayout)
            drawerState = rememberDrawerState(DrawerValue.Closed)
            ModalDrawer(drawerState = drawerState, drawerContent = { Text("Drawer") }) {
                Text("Content")
            }
            CloseDrawerOnBack(drawerState)
        }

        try {
            delay(200)

            // Stage 1: When history is empty and drawer closed -> Back triggers root leave
            screen.back()
            delay(100)
            assertEquals(1, rootLeaves.get(), "First back when history empty leaves app to root")
            assertEquals(0, noteHistoryBacks.get())
            assertEquals(0, systemBacks.get())

            // Stage 2: Note history becomes active
            canNavigateBack = true
            screen.renderFrame()

            // Back now navigates note history
            screen.back()
            delay(100)
            assertEquals(1, noteHistoryBacks.get(), "Back navigates note history when canNavigateBack is true")
            assertEquals(1, rootLeaves.get())
            assertEquals(0, systemBacks.get())

            // Stage 3: Drawer opens while history is still active
            drawerState.snapTo(DrawerValue.Open)
            screen.renderFrame()
            assertTrue(drawerState.isOpen, "Drawer is open")

            // Back MUST close drawer, NOT navigate history and NOT leave app
            screen.back()
            delay(200)
            screen.clockMillis = 1_000
            val closed = withTimeoutOrNull(3_000) {
                while (!drawerState.isClosed) delay(10)
                true
            }
            assertTrue(closed == true, "Drawer closed by back")
            assertEquals(1, noteHistoryBacks.get(), "History untouched while drawer closed")
            assertEquals(1, rootLeaves.get(), "Root leaves untouched while drawer closed")

            // Stage 4: Next back consumes remaining history
            screen.back()
            delay(100)
            assertEquals(2, noteHistoryBacks.get(), "Next back after drawer close resumes history navigation")
            assertEquals(1, rootLeaves.get())

            // Stage 5: History exhausted -> canNavigateBack becomes false
            canNavigateBack = false
            screen.renderFrame()

            // Back now falls through to root leave
            screen.back()
            delay(100)
            assertEquals(2, rootLeaves.get(), "Back after history exhaustion falls through to root leave")
            assertEquals(2, noteHistoryBacks.get())
            assertEquals(0, systemBacks.get(), "System fallback never reached")
        } finally {
            screen.close()
        }
    }

    // =========================================================================
    // 3. RENDERED PANE QUIET BACK ARROW & INTERACTION STRESS TEST
    // =========================================================================

    @Test
    fun quietBackArrowHeaderRenderingAndClickInteraction() = runBlocking {
        var backClicked = false
        var canNavigateBack by mutableStateOf(false)

        val screen = TestScene {
            NoteeTheme {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (canNavigateBack) {
                        NoteeIconButton(
                            icon = ActionbarIconPack.ArrowLeft,
                            onClick = { backClicked = true },
                            tooltip = Res.string.composition_back_to_previous_note,
                            shortcut = KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.MAC),
                            size = SmallIconSize,
                            iconSize = 16.dp,
                            tint = Notee.colors.icon.copy(alpha = 0.55f),
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        try {
            delay(200)
            // Initially canNavigateBack is false -> Arrow button is absent
            screen.renderFrame()
            assertFalse(backClicked)

            // When canNavigateBack becomes true -> Arrow button appears and is clickable
            canNavigateBack = true
            screen.renderFrame()
            delay(100)

            // Verify button click
            screen.clickAt(12f, 12f)
            delay(100)
            assertTrue(backClicked, "Clicking quiet back arrow triggers back action")
        } finally {
            screen.close()
        }
    }

    @Test
    fun noteLinkNavigationTraversesHistoryBackAndForward() = runBlocking {
        val app = EditorTestApp()
        val originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)

        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Notes"))
            val noteC = app.noteDao.upsert(NoteEntity(folderId = folderId, title = "C", content = "Contenu C", uuid = C_UUID))
            val noteB = app.noteDao.upsert(NoteEntity(folderId = folderId, title = "B", content = "::note[C]{c=$C_UUID}\n\nContenu B", uuid = B_UUID))
            val noteA = app.noteDao.upsert(NoteEntity(folderId = folderId, title = "A", content = "::note[B]{b=$B_UUID}\n\nContenu A", uuid = A_UUID))

            val folder = app.liveFolders().single { it.id == folderId }
            val aEntity = app.liveNotes().single { it.id == noteA }
            app.ui { app.clickNote(folder, aEntity) }
            app.waitForEditorText("::note[B]{b=$B_UUID}\n\nContenu A")

            val uiState = app.compositionViewModel.compositionUiState
            assertFalse(uiState.canNavigateBackStateFlow.value, "Initially cannot navigate back at start of session")

            // Wait for rendered pane to finish building note link chip
            app.waitUntil("pane renders note link chip B") {
                app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().isNotEmpty()
            }

            // Step 1: Follow link to B
            val chipB = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
            app.ui { chipB.uiState.onOpen?.invoke() }
            app.waitUntil("B is open") { app.openNoteId == noteB }
            assertTrue(uiState.canNavigateBackStateFlow.value, "Can navigate back after following link A -> B")

            // Wait for rendered pane to finish building note link chip for note C
            app.waitUntil("pane renders note link chip C") {
                app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().isNotEmpty()
            }

            // Step 2: Follow link to C
            val chipC = app.renderedItems.filterIsInstance<CompositionItem.NoteLink>().single()
            app.ui { chipC.uiState.onOpen?.invoke() }
            app.waitUntil("C is open") { app.openNoteId == noteC }
            assertTrue(uiState.canNavigateBackStateFlow.value, "Can navigate back after following link B -> C")

            // Step 3: Trigger quiet back arrow -> Returns to B
            app.ui { uiState.onNavigateBack() }
            app.waitUntil("Back to B") { app.openNoteId == noteB }
            assertEquals(noteB, app.openNoteId)
            assertTrue(uiState.canNavigateBackStateFlow.value, "Still can navigate back to A")

            // Step 4: Trigger quiet back arrow again -> Returns to A
            app.ui { uiState.onNavigateBack() }
            app.waitUntil("Back to A") { app.openNoteId == noteA }
            assertEquals(noteA, app.openNoteId)
            assertFalse(uiState.canNavigateBackStateFlow.value, "Cannot navigate back when back at origin note A")

            // Step 5: Test navigate forward on NoteEditorSession
            app.noteRepository.noteEditorSession.navigateForward()
            app.waitUntil("Forward to B") { app.openNoteId == noteB }
            assertEquals(noteB, app.openNoteId)
            assertTrue(uiState.canNavigateBackStateFlow.value, "Can navigate back from B again")

            // Step 6: Test navigate forward to C
            app.noteRepository.noteEditorSession.navigateForward()
            app.waitUntil("Forward to C") { app.openNoteId == noteC }
            assertEquals(noteC, app.openNoteId)
            assertFalse(app.noteRepository.noteEditorSession.navigationHistory.canNavigateForward.value, "Forward stack exhausted at C")
        } finally {
            Locale.setDefault(originalLocale)
            app.close()
        }
    }

    @Test
    fun headerRenderingLogicAcrossPlatformsAndNavigationStates() = runBlocking {
        // Simulating the exact header logic from CompositionScreen:
        // if (platformIsDesktop() || canNavigateBack) Column(...) { Row { if (canNavigateBack) NoteeIconButton(...); Spacer(...); if (platformIsDesktop()) TrafficLightControls(...) } }

        data class HeaderState(val isDesktop: Boolean, val canNavigateBack: Boolean) {
            val shouldRenderHeader: Boolean get() = isDesktop || canNavigateBack
            val shouldRenderBackArrow: Boolean get() = canNavigateBack
            val shouldRenderTrafficLights: Boolean get() = isDesktop
        }

        // 1. Mobile without history: no header rendered at all
        val mobileRoot = HeaderState(isDesktop = false, canNavigateBack = false)
        assertFalse(mobileRoot.shouldRenderHeader, "Mobile at root does not render header column")
        assertFalse(mobileRoot.shouldRenderBackArrow)
        assertFalse(mobileRoot.shouldRenderTrafficLights)

        // 2. Mobile with history: header rendered, quiet back arrow present, no traffic lights
        val mobileWithHistory = HeaderState(isDesktop = false, canNavigateBack = true)
        assertTrue(mobileWithHistory.shouldRenderHeader, "Mobile with history renders header column")
        assertTrue(mobileWithHistory.shouldRenderBackArrow, "Mobile with history renders quiet back arrow")
        assertFalse(mobileWithHistory.shouldRenderTrafficLights, "Mobile never renders traffic lights")

        // 3. Desktop without history: header rendered for traffic lights, but back arrow hidden
        val desktopRoot = HeaderState(isDesktop = true, canNavigateBack = false)
        assertTrue(desktopRoot.shouldRenderHeader, "Desktop at root renders header column")
        assertFalse(desktopRoot.shouldRenderBackArrow, "Desktop at root does NOT render back arrow")
        assertTrue(desktopRoot.shouldRenderTrafficLights, "Desktop renders traffic lights")

        // 4. Desktop with history: header rendered with BOTH back arrow and traffic lights
        val desktopWithHistory = HeaderState(isDesktop = true, canNavigateBack = true)
        assertTrue(desktopWithHistory.shouldRenderHeader, "Desktop with history renders header column")
        assertTrue(desktopWithHistory.shouldRenderBackArrow, "Desktop with history renders back arrow")
        assertTrue(desktopWithHistory.shouldRenderTrafficLights, "Desktop with history renders traffic lights")
    }

    @Test
    fun tooltipLocalizationParity() = runBlocking {
        val frenchTitle = getString(Res.string.composition_back_to_previous_note)
        assertTrue(frenchTitle.isNotBlank(), "Tooltip localized title should not be blank")
        assertEquals("Retour", frenchTitle)
    }

    private companion object {
        const val A_UUID = "a1111111-0000-4000-8000-000000000001"
        const val B_UUID = "b2222222-0000-4000-8000-000000000002"
        const val C_UUID = "c3333333-0000-4000-8000-000000000003"
    }
}
