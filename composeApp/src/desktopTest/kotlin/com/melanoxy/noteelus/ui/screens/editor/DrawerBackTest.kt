package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.Text
import androidx.compose.material.rememberDrawerState
import androidx.compose.ui.input.key.Key
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.CloseDrawerOnBack
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The explorer drawer of a phone. Esc stands for Back, as the desktop sends it
class DrawerBackTest {

    private lateinit var drawerState: DrawerState

    // A Back that nothing on the screen took, as the system would get it
    private val backsLeftToTheSystem = AtomicInteger()

    private val screen = TestScene {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { backsLeftToTheSystem.incrementAndGet() }
        )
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

    // Back closes the drawer, it does not take the app away with the drawer still open
    @Test
    fun backClosesTheOpenDrawer() = runBlocking {
        delay(200)
        assertTrue(drawerState.isOpen)

        screen.pressKey(Key.Escape)
        // The animation it closes with starts on a frame at the time 0, then goes to its end
        delay(200)
        screen.clockMillis = 1_000
        waitUntil("the drawer is closed") { drawerState.isClosed }
        assertEquals(0, backsLeftToTheSystem.get())

        // Closed, it leaves Back to the system
        delay(200)
        screen.pressKey(Key.Escape)
        delay(200)
        assertTrue(drawerState.isClosed)
        assertEquals(1, backsLeftToTheSystem.get())
    }
}
