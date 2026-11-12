package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.Text
import androidx.compose.material.rememberDrawerState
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

// Back at the root of a phone (the Pixel pass, finding 11): the app goes home as with Home, so that
// it comes back in the view the user was in, and never before a Back handler of the app's own
class BackAtTheRootTest {

    private lateinit var drawerState: DrawerState

    // What the system would do with a Back nobody took: close the app's window
    private val backsLeftToTheSystem = AtomicInteger()
    private val wentHome = AtomicInteger()

    private val screen = TestScene {
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = { backsLeftToTheSystem.incrementAndGet() })
        // As App composes it, first
        BackAtTheRootLeaves { wentHome.incrementAndGet() }
        drawerState = rememberDrawerState(DrawerValue.Open)
        ModalDrawer(drawerState = drawerState, drawerContent = { Text("Explorer") }) {
            Text("Notes")
        }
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
    fun backAtTheRootGoesHomeAndNeverBeforeTheAppsOwn() = runBlocking {
        delay(200)
        // The open drawer takes Back first
        screen.back()
        delay(200)
        screen.clockMillis = 1_000
        waitUntil("the drawer is closed") { drawerState.isClosed }
        assertEquals(0, wentHome.get())

        // Then Back goes home, and the system never closes the app
        delay(200)
        screen.back()
        delay(200)
        assertEquals(1, wentHome.get())
        assertEquals(0, backsLeftToTheSystem.get())
    }
}
