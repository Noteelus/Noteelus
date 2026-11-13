package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.Text
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.CloseDrawerOnBack
import com.melanoxy.noteelus.ui.components.utils.BackAtTheRootLeaves
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoteNavigationBackTest {

    private lateinit var drawerState: DrawerState
    private val backsLeftToTheSystem = AtomicInteger()
    private val wentHome = AtomicInteger()
    private val historyBacks = AtomicInteger()
    private var canNavigateBack by mutableStateOf(false)

    private val screen = TestScene {
        // Level 0: System fallback
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { backsLeftToTheSystem.incrementAndGet() }
        )
        // Level 1: App root fallback (goes to launcher)
        BackAtTheRootLeaves { wentHome.incrementAndGet() }

        // Level 2: Note session navigation history (in NoteeMainScreen)
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = canNavigateBack,
            onBackCompleted = { historyBacks.incrementAndGet() }
        )

        drawerState = rememberDrawerState(DrawerValue.Closed)
        ModalDrawer(drawerState = drawerState, drawerContent = { Text("Explorer") }) {
            Text("Notes")
        }
        // Level 3: Open drawer (inside TwoPaneLayout)
        CloseDrawerOnBack(drawerState)
    }

    @AfterTest
    fun closeScreen() = screen.close()

    private suspend fun waitUntil(what: String, condition: () -> Boolean) {
        val met = withTimeoutOrNull(3_000) {
            while (!condition()) delay(10)
            true
        }
        assertTrue(met == true, "Timed out waiting until $what")
    }

    @Test
    fun backNavigatesHistoryBeforeLeavingTheApp() = runBlocking {
        delay(200)
        // Given canNavigateBack is true (e.g. after following note link)
        canNavigateBack = true
        screen.renderFrame()

        // When pressing back
        screen.back()
        delay(100)

        // Then history back is consumed, app did not go home
        assertEquals(1, historyBacks.get())
        assertEquals(0, wentHome.get())

        // Given history is exhausted
        canNavigateBack = false
        screen.renderFrame()

        // When pressing back again
        screen.back()
        delay(100)

        // Then app goes home, system did not close app
        assertEquals(1, historyBacks.get())
        assertEquals(1, wentHome.get())
        assertEquals(0, backsLeftToTheSystem.get())
    }

    @Test
    fun openDrawerTakesBackBeforeHistoryNavigation() = runBlocking {
        delay(200)
        canNavigateBack = true
        drawerState.snapTo(DrawerValue.Open)
        screen.renderFrame()
        assertTrue(drawerState.isOpen)

        // Back with open drawer closes drawer first
        screen.back()
        delay(200)
        screen.clockMillis = 1_000
        waitUntil("drawer closed") { drawerState.isClosed }
        assertEquals(0, historyBacks.get())
        assertEquals(0, wentHome.get())

        // Next back navigates note history
        screen.back()
        delay(100)
        assertEquals(1, historyBacks.get())
        assertEquals(0, wentHome.get())
    }
}
