package com.melanoxy.noteelus.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.testing.data.FakeSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.settings.LockSection
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lock_cant_unlock
import com.melanoxy.noteelus.core.resources.lock_forgot
import com.melanoxy.noteelus.core.resources.lock_remove_button
import com.melanoxy.noteelus.core.resources.lock_set_password
import com.melanoxy.noteelus.core.resources.lock_settings_add_password
import com.melanoxy.noteelus.core.resources.lock_settings_remove
import com.melanoxy.noteelus.core.resources.lock_system_name_windows_hello
import com.melanoxy.noteelus.core.resources.lock_system_not_verified
import com.melanoxy.noteelus.core.resources.lock_system_reason_mac
import com.melanoxy.noteelus.core.resources.lock_system_switch_phone
import com.melanoxy.noteelus.core.resources.lock_system_switch_touch_id
import com.melanoxy.noteelus.core.resources.lock_system_switch_windows_hello
import com.melanoxy.noteelus.core.resources.lock_system_use_touch_id
import com.melanoxy.noteelus.core.resources.lock_system_use_windows_hello
import com.melanoxy.noteelus.core.resources.lock_title
import com.melanoxy.noteelus.feature.settings.LockSettingsDialogHost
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
        val base = LocalWindowInfo.current
        val info = remember(base) {
            object : WindowInfo by base {
                override val isWindowFocused get() = this@SystemUnlockScreenTest.isWindowFocused
            }
        }
        CompositionLocalProvider(LocalWindowInfo provides info) { App(AppConfiguration(800.dp, 600.dp)) }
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

    @Test
    fun setupDialogDefaultsToSystemAuthAndSystemOnlyLockScreenHidesPasswordField() = runBlocking {
        val system = FakeSystemUnlock(kind = SystemUnlockKind.WindowsHello, answer = SystemAnswer.Cancelled)
        val lock = appWithLock(system)
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.onPadlock()
            val helloSwitch = getString(Res.string.lock_system_switch_windows_hello)
            val useHello = getString(Res.string.lock_system_use_windows_hello)
            app.waitUntil("setup dialog shows Windows Hello", WAIT) { screen.shows(helloSwitch) && screen.shows(useHello) }

            // Confirming verifies once and locks without a password
            system.answer = SystemAnswer.Verified
            screen.clickText(useHello)
            app.waitUntil("locked without password", WAIT) { lock.state.value.isLocked }
            assertFalse(lock.state.value.hasPassword)
            assertTrue(lock.state.value.systemUnlock)

            // System-only lock screen shows primary Windows Hello button and no password field
            system.answer = SystemAnswer.Cancelled
            val lockTitle = getString(Res.string.lock_title)
            app.waitUntil("system-only lock screen", WAIT) { screen.shows(lockTitle) && screen.shows(useHello) }
            app.settle()
            assertEquals(0, screen.textFields.size, "no password field on system-only lock screen")
            assertTrue(screen.shows(getString(Res.string.lock_cant_unlock)))

            // Re-authenticating opens the app again
            system.answer = SystemAnswer.Verified
            screen.clickText(useHello)
            app.waitUntil("unlocked by Windows Hello", WAIT) { !lock.state.value.isLocked }
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
        }
    }

    @Test
    fun settingsAllowsRemovingSystemOnlyLockWithoutPassword() = runBlocking {
        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val lock = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000, system = system)
        lock.enableSystemLock("unlock your notes", lockNow = false)
        val addPw = getString(Res.string.lock_settings_add_password)
        val remove = getString(Res.string.lock_settings_remove)
        val removeConfirm = getString(Res.string.lock_remove_button)
        TestScene {
            val state by lock.state.collectAsState()
            NoteeTheme {
                Column(Modifier.padding(16.dp)) {
                    LockSection(lock)
                    state.settingsDialog?.let { LockSettingsDialogHost(lock, it) }
                }
            }
        }.use { screen ->
            app.waitUntil("system-only settings row", WAIT) { screen.shows(addPw) && screen.shows(remove) }
            screen.clickText(remove)
            app.waitUntil("remove dialog without password field", WAIT) { screen.shows(removeConfirm) }
            assertEquals(0, screen.textFields.size)
            screen.clickText(removeConfirm)
            app.waitUntil("lock removed", WAIT) { !lock.state.value.isEnabled }
        }
    }

    @Test
    fun settingsAllowsRemovingPasswordAndSystemLockWithBiometrics() = runBlocking {
        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val lock = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000, system = system)
        assertTrue(lock.setPassword("mon-mot-de-passe", lockNow = false))
        assertEquals(SystemAnswer.Verified, lock.setSystemUnlock(true, getString(Res.string.lock_system_reason_mac)))
        val remove = getString(Res.string.lock_settings_remove)
        val removeConfirm = getString(Res.string.lock_remove_button)
        val useTouchId = getString(Res.string.lock_system_use_touch_id)
        TestScene {
            val state by lock.state.collectAsState()
            NoteeTheme {
                Column(Modifier.padding(16.dp)) {
                    LockSection(lock)
                    state.settingsDialog?.let { LockSettingsDialogHost(lock, it) }
                }
            }
        }.use { screen ->
            app.waitUntil("settings remove action", WAIT) { screen.shows(remove) }
            screen.clickText(remove)
            app.waitUntil("remove dialog with password field and Touch ID button", WAIT) {
                screen.shows(removeConfirm) && screen.shows(useTouchId)
            }
            assertEquals(1, screen.textFields.size)
            screen.clickText(useTouchId)
            app.waitUntil("lock removed via biometrics", WAIT) { !lock.state.value.isEnabled }
        }
    }

    @Test
    fun setupDialogCanSetBothPasswordAndSystemUnlock() = runBlocking {
        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val lock = appWithLock(system)
        scene().use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            lock.onPadlock()
            val setBtn = getString(Res.string.lock_set_password)
            val touchSwitch = getString(Res.string.lock_system_switch_touch_id)
            app.waitUntil("setup dialog shows Touch ID option", WAIT) { screen.shows(touchSwitch) && screen.textFields.size >= 2 }

            // Enter short matching password while biometric checkbox remains checked
            val fields = screen.textFields.reversed()
            screen.clickAt(fields[1].second.x, fields[1].second.y)
            screen.typeText("12")
            app.waitUntil("first field filled", WAIT) { screen.textFields.reversed()[1].first.length == 2 }
            val fields2 = screen.textFields.reversed()
            screen.clickAt(fields2[0].second.x, fields2[0].second.y)
            screen.typeText("12")
            app.waitUntil("second field filled", WAIT) { screen.textFields.reversed()[0].first.length == 2 }
            app.waitUntil("confirm button switches to set password", WAIT) { screen.shows(setBtn) }
            app.settle()

            screen.clickText(setBtn)
            app.waitUntil("locked with both password and biometrics", WAIT) { lock.state.value.isLocked }
            assertTrue(lock.state.value.hasPassword)
            assertTrue(lock.state.value.systemUnlock)
        }
    }
}
