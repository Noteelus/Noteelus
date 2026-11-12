package com.melanoxy.noteelus

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.FakeSystemUnlock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.LockSection
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_forgot
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.lock_system_reason_mac
import noteelus.composeapp.generated.resources.lock_system_switch_phone
import noteelus.composeapp.generated.resources.lock_system_switch_touch_id
import noteelus.composeapp.generated.resources.lock_system_use_touch_id
import noteelus.composeapp.generated.resources.lock_title
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WAIT = 10_000L

// The system's prompt at the lock screen and in Réglages, with a fake in place of Touch ID: asked
// once by itself, then from its button; only a verified answer opens the app, as the password does
class SystemUnlockScreenTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val secret = "lait-secret-4242"

    // The window's focus, which the first prompt waits for
    private var isWindowFocused by mutableStateOf(true)
    private val windowInfo = object : WindowInfo {
        override val isWindowFocused get() = this@SystemUnlockScreenTest.isWindowFocused
    }

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private suspend fun appWithLock(system: FakeSystemUnlock): AppLock {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000, system = system)
        loadKoinModules(module { single { lock } })
        val (_, notes) = app.folder("Projets", "Courses" to "$secret et du pain")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.settle()
        return lock
    }

    // A password and the switch on, proven once: the count of prompts starts again from there
    private suspend fun withTheSwitch(lock: AppLock, system: FakeSystemUnlock) {
        assertTrue(lock.setPassword("bon", lockNow = false))
        assertEquals(SystemAnswer.Verified, lock.setSystemUnlock(true, getString(Res.string.lock_system_reason_mac)))
    }

    private fun scene() = TestScene {
        CompositionLocalProvider(LocalWindowInfo provides windowInfo) { App(AppConfiguration(800.dp, 600.dp)) }
    }

    private fun TestScene.nodesHolding(text: String): Int =
        allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    private fun TestScene.clickText(text: String) {
        val bounds = allBoundsOf { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
        check(bounds.isNotEmpty()) { "No « $text » on the screen" }
        clickAt(bounds.first().center.x, bounds.first().center.y)
    }

    @Test
    fun aCancelledPromptLeavesTheAppLockedAndItsButtonAsksAgain() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = appWithLock(system)
        withTheSwitch(lock, system)
        system.answer = SystemAnswer.Cancelled
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.lock()
            val button = getString(Res.string.lock_system_use_touch_id)
            app.waitUntil("the lock screen with its button", WAIT) { screen.shows(button) }
            app.waitUntil("the prompt asked by itself", WAIT) { system.asked == 2 }
            // Once, not in a loop
            delay(500)
            assertEquals(2, system.asked)
            assertTrue(lock.state.value.isLocked)
            assertEquals(1, screen.textFields.size, "the password field stays under the button")
            assertTrue(screen.shows(getString(Res.string.lock_forgot)))
            assertEquals(0, screen.nodesHolding(secret))

            // The button asks again, and a verified answer opens the app on the note
            system.answer = SystemAnswer.Verified
            screen.clickText(button)
            app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
            assertEquals(3, system.asked)
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
        }
    }

    @Test
    fun aRefusedPromptLeavesThePasswordToOpenTheApp() = thePasswordOpensAfter(SystemAnswer.Refused)

    // Touch ID taken out of the Mac while the switch was on
    @Test
    fun anUnavailableSystemLeavesThePasswordToOpenTheApp() = thePasswordOpensAfter(SystemAnswer.Unavailable)

    private fun thePasswordOpensAfter(answer: SystemAnswer) = runBlocking {
        val system = FakeSystemUnlock()
        val lock = appWithLock(system)
        withTheSwitch(lock, system)
        system.answer = answer
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.lock()
            app.waitUntil("the prompt asked", WAIT) { system.asked == 2 }
            app.settle()
            assertTrue(lock.state.value.isLocked)

            val field = screen.textFields.single().second
            screen.clickAt(field.x, field.y)
            screen.typeText("bon")
            app.waitUntil("the field holds it", WAIT) { screen.textFields.single().first.length == 3 }
            screen.pressKey(Key.Enter)
            app.waitUntil("unlocked by the password", WAIT) { !lock.state.value.isLocked }
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
        }
    }

    @Test
    fun thePromptWaitsForTheWindowAndTheSwitchOffShowsNone() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = appWithLock(system)
        withTheSwitch(lock, system)
        system.held = CompletableDeferred()
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            // Locked after a time away, while the owner is in another app: nothing pops up over it
            isWindowFocused = false
            lock.lock()
            val title = getString(Res.string.lock_title)
            app.waitUntil("the lock screen", WAIT) { screen.shows(title) }
            delay(500)
            assertEquals(1, system.asked)
            isWindowFocused = true
            app.waitUntil("asked once back in the window", WAIT) { system.asked == 2 }
            // A prompt left open is not asked twice
            screen.clickText(getString(Res.string.lock_system_use_touch_id))
            delay(300)
            assertEquals(2, system.asked)
            system.held?.complete(SystemAnswer.Cancelled)
            system.held = null

            // Without the switch: no button and no prompt
            lock.unlock("bon")
            lock.setSystemUnlock(false, "unused")
            app.waitUntil("unlocked", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(title) }
            delay(500)
            assertEquals(2, system.asked)
            assertFalse(screen.shows(getString(Res.string.lock_system_use_touch_id)))
        }
    }

    // Réglages' Verrouillage, drawn alone
    private fun reglages(lock: AppLock) = TestScene {
        NoteeTheme { Column(Modifier.padding(16.dp)) { LockSection(lock) } }
    }

    @Test
    fun theSwitchShowsOnlyWithAPasswordWhereTheSystemCanVerify() = runBlocking {
        val system = FakeSystemUnlock(kind = SystemUnlockKind.Phone)
        val lock = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000, system = system)
        val label = getString(Res.string.lock_system_switch_phone)
        reglages(lock).use { screen ->
            app.settle()
            assertFalse(screen.shows(label), "shown with no password")
            lock.setPassword("bon", lockNow = false)
            app.waitUntil("the switch", WAIT) { screen.shows(label) }
        }
        val none = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000, system = FakeSystemUnlock(kind = null))
        none.setPassword("bon", lockNow = false)
        reglages(none).use { screen ->
            app.settle()
            assertFalse(screen.shows(label))
            assertFalse(screen.shows(getString(Res.string.lock_system_switch_touch_id)))
        }
    }

    @Test
    fun turningTheSwitchOnAsksTheSystemOnceToProveIt() = runBlocking {
        val system = FakeSystemUnlock(answer = SystemAnswer.Refused)
        val lock = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000, system = system)
        lock.setPassword("bon", lockNow = false)
        val label = getString(Res.string.lock_system_switch_touch_id)
        reglages(lock).use { screen ->
            app.waitUntil("the switch", WAIT) { screen.shows(label) }
            screen.clickText(label)
            app.waitUntil("the refusal is said", WAIT) { screen.shows(getString(Res.string.lock_system_not_verified)) }
            assertEquals(1, system.asked)
            assertFalse(lock.state.value.systemUnlock)

            system.answer = SystemAnswer.Verified
            screen.clickText(label)
            app.waitUntil("on", WAIT) { lock.state.value.systemUnlock }
            assertEquals(2, system.asked)
            assertEquals(listOf(getString(Res.string.lock_system_reason_mac)), system.reasons.distinct())

            // Off again with no prompt, once the proof has ended
            app.settle()
            screen.clickText(label)
            app.waitUntil("off", WAIT) { !lock.state.value.systemUnlock }
            assertEquals(2, system.asked)
        }
    }
}
