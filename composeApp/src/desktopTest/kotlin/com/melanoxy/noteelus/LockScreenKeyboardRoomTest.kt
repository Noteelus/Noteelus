package com.melanoxy.noteelus

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.ui.components.items.lock.LockScreen
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_forgot
import noteelus.composeapp.generated.resources.lock_unlock
import noteelus.composeapp.generated.resources.lock_wrong_password
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

// A phone's keyboard leaves the lock screen a short window: with the wrong-password line shown, the
// unlock button is not left at the window's edge, which is the keyboard's, and the way to a
// forgotten password shows under it
class LockScreenKeyboardRoomTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun text(value: String): (SemanticsNode) -> Boolean =
        { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true }

    @Test
    fun theUnlockButtonStaysClearOfTheWindowsEdgeAfterAWrongPassword() = afterAWrongPassword(height = 290, clearance = 40f)

    // Shorter still, the screen does not fit without the padlock either: it goes down to its end, the
    // way to a forgotten password under the unlock button
    @Test
    fun aWindowTooShortForTheScreenGoesDownToItsEnd() = afterAWrongPassword(height = 180, clearance = 24f)

    private fun afterAWrongPassword(height: Int, clearance: Float) = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        lock.setPassword("bon", lockNow = true)
        TestScene(width = 400, height = height) {
            NoteeTheme { LockScreen(lock) }
        }.use { scene ->
            delay(500)
            // Typed in the field once it is clicked, and seen there before the button reads it
            val field = scene.textFields.single().second
            scene.clickAt(field.x, field.y)
            scene.typeText("mauvais")
            withTimeoutOrNull(10_000) { while (scene.textFields.single().first.length < 7) delay(20) }
            scene.clickOn(text(getString(Res.string.lock_unlock)))
            val wrongSaid = getString(Res.string.lock_wrong_password).removeSuffix(".")
            withTimeoutOrNull(10_000) { while (scene.texts.none { it.first.startsWith(wrongSaid) }) delay(20) }
            assertTrue(scene.texts.any { it.first.startsWith(wrongSaid) }, "the wrong password is said")
            // The scroll to the end takes a moment
            repeat(30) { scene.clockMillis += 100; scene.renderFrame(); delay(30) }
            val unlock = checkNotNull(scene.boundsOf(text(getString(Res.string.lock_unlock)))) { "the button shows" }
            val forgot = checkNotNull(scene.boundsOf(text(getString(Res.string.lock_forgot)))) { "the forgotten password's button shows" }
            assertTrue(forgot.bottom <= height, "the forgotten password's button is inside the window: $forgot")
            assertTrue(unlock.bottom <= height - clearance, "the unlock button keeps clear of the window's edge: $unlock in $height")
        }
        scope.cancel()
    }
}
