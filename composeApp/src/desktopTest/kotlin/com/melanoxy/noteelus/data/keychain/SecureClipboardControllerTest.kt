package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.vault.FakeClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecureClipboardControllerTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clipboard = FakeClipboard()
    private val settings = InMemoryDeviceSettings()

    @AfterTest
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun clearsSecretAfterConfiguredTimeoutUnlessClipboardChangedExternally() = runBlocking {
        settings.setInt("keychain.clipboardClearSeconds", 15)
        val controller = SecureClipboardController(
            clipboard = clipboard,
            settings = settings,
            scope = scope,
            tickMillis = 20L,
        )

        controller.copySecret("top-secret-1", "Password")
        assertEquals("top-secret-1", clipboard.copied)
        delay(500L)
        assertNull(clipboard.text())
        assertNull(clipboard.copied)

        // If user copied something else meanwhile, controller must not wipe it
        controller.copySecret("top-secret-2", "Password")
        clipboard.copy("something-else")
        delay(500L)
        assertEquals("something-else", clipboard.text())
    }

    @Test
    fun clearPendingIfMatchesImmediatelyWipesActiveSecret() {
        val controller = SecureClipboardController(
            clipboard = clipboard,
            settings = settings,
            scope = scope,
        )
        controller.copySecret("immediate-wipe", "PIN")
        assertEquals("immediate-wipe", clipboard.text())
        controller.clearPendingIfMatches()
        assertNull(clipboard.text())
    }

    @Test
    fun copyPublicCancelsPendingSecretTimerAndKeepsPublicText(): Unit = runBlocking {
        settings.setInt("keychain.clipboardClearSeconds", 15)
        val controller = SecureClipboardController(
            clipboard = clipboard,
            settings = settings,
            scope = scope,
            tickMillis = 20L,
        )

        controller.copySecret("my-secret-pw", "Password")
        assertEquals("my-secret-pw", clipboard.text())
        controller.copyPublic("https://example.com", "URL")
        assertNull(controller.statusFlow.value)
        assertEquals("https://example.com", clipboard.text())

        delay(500L)
        assertEquals("https://example.com", clipboard.text())
    }
}
