package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.PhoneWithKeyboard
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

private const val WAIT = 10_000L

class RecoverFilesDialogTest {

    private val locale = Locale.getDefault()
    private val password = "pain-et-lait"
    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
    private val vault = checkNotNull(app.vault)
    private val dialogs = checkNotNull(app.containerDialogs)

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        app.close()
    }

    private suspend fun coffre(): ContainerEntity {
        val id = app.noteRepository.createContainer("Coffre", ContainerColor.Violet)
        vault.encrypt(id, password.toCharArray())
        return checkNotNull(app.noteRepository.getContainerById(id).first())
    }

    @Composable
    private fun Themed(mode: ThemeMode, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(widthDp.dp, heightDp.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    @Test
    fun recoverFilesDialogRendersWithoutCrashingOnDesktopAndPhoneWithKeyboard() = runBlocking<Unit> {
        val container = coffre()

        TestScene(1600, 1400, 2f) {
            Themed(ThemeMode.Light, 800, 700) { ContainerDialogHost(dialogs, null) }
        }.use { screen ->
            dialogs.show(ContainerDialog.RecoverFiles(container, damagedNames = setOf("video.mp4")))
            app.waitUntil("desktop recovery fields", WAIT) { screen.textFields.size == 3 }
            screen.pressKey(Key.Escape)
            app.waitUntil("Esc closes desktop dialog", WAIT) { dialogs.dialog.value == null }
        }

        TestScene(411, 914) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(411.dp, 914.dp)) {
                NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).then(PhoneWithKeyboard(statusBarHeight = 50, keyboardHeight = 363))) {
                        ContainerDialogHost(dialogs, null)
                    }
                }
            }
        }.use { screen ->
            dialogs.show(ContainerDialog.RecoverFiles(container, damagedNames = setOf("video.mp4")))
            app.waitUntil("phone recovery fields", WAIT) { screen.textFields.size == 3 }
            screen.pressKey(Key.Escape)
            app.waitUntil("Esc closes phone dialog", WAIT) { dialogs.dialog.value == null }
        }
    }
}
