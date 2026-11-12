package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.install.PhoneInstallOffer
import com.melanoxy.noteelus.data.install.PhoneInstallSession
import com.melanoxy.noteelus.data.install.PhoneInstaller
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.phone_install_expired
import noteelus.composeapp.generated.resources.phone_install_iphone
import noteelus.composeapp.generated.resources.phone_install_no_apk
import noteelus.composeapp.generated.resources.phone_install_no_network
import noteelus.composeapp.generated.resources.phone_install_qr_description
import noteelus.composeapp.generated.resources.phone_install_step_allow
import noteelus.composeapp.generated.resources.phone_install_step_open
import noteelus.composeapp.generated.resources.phone_install_step_scan
import noteelus.composeapp.generated.resources.settings_phone_install
import noteelus.composeapp.generated.resources.settings_phone_install_action
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The guide of Réglages > Installer sur mon téléphone: what it says for each offer, that the
// session lives and dies with it, and that Réglages open it
class PhoneInstallDialogTest {

    private val app = EditorTestApp()

    @AfterTest
    fun tearDown() = app.close()

    private class FakeSession(override val offer: PhoneInstallOffer) : PhoneInstallSession {
        val open = MutableStateFlow(offer is PhoneInstallOffer.Serving)
        override val isOpen: StateFlow<Boolean> = open
        var closedCount = 0
        override fun close() {
            closedCount++
            open.value = false
        }
    }

    private class FakeInstaller(val offer: PhoneInstallOffer) : PhoneInstaller {
        val sessions = mutableListOf<FakeSession>()
        override fun open() = FakeSession(offer).also { sessions += it }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.has(text: String) = texts.any { it.first == text }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) { NoteeTheme { content() } }
    }

    private val address = "http://192.168.1.23:54321/0123456789abcdef"

    @Test
    fun withoutAnApkTheGuideSaysSoAndShowsNoCode() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.NoApk)
        TestScene { Themed { PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the guide says there is no app") { scene.has(runBlocking { getString(Res.string.phone_install_no_apk) }) }
            assertTrue(scene.has(getString(Res.string.phone_install_iphone)), "the iPhone line is always there")
            assertEquals(null, scene.boundsOf(described(getString(Res.string.phone_install_qr_description))))
        }
    }

    @Test
    fun withoutANetworkTheGuideSaysSo() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.NoNetwork)
        TestScene { Themed { PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the guide says there is no network") { scene.has(runBlocking { getString(Res.string.phone_install_no_network) }) }
            assertEquals(null, scene.boundsOf(described(getString(Res.string.phone_install_qr_description))))
        }
    }

    @Test
    fun servingShowsTheCodeTheAddressAndTheThreeSteps() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address))
        TestScene { Themed { PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the address shows") { scene.has(address) }
            assertTrue(scene.boundsOf(described(getString(Res.string.phone_install_qr_description))) != null)
            assertTrue(scene.has(getString(Res.string.phone_install_step_scan)))
            assertTrue(scene.has(getString(Res.string.phone_install_step_allow)))
            assertTrue(scene.has(getString(Res.string.phone_install_step_open)))
            assertTrue(scene.has(getString(Res.string.phone_install_iphone)))
        }
    }

    @Test
    fun theSessionIsClosedWhenTheGuideLeavesTheScreen() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address))
        var isShown by mutableStateOf(true)
        TestScene { Themed { if (isShown) PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the address shows") { scene.has(address) }
            assertEquals(1, installer.sessions.size)
            assertEquals(0, installer.sessions.single().closedCount)
            isShown = false
            app.waitUntil("the session is closed") { installer.sessions.single().closedCount == 1 }
        }
    }

    @Test
    fun aSessionClosedByTheTimeLimitReplacesTheCodeByAnExplanation() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address))
        TestScene { Themed { PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the address shows") { scene.has(address) }
            installer.sessions.single().close()
            app.waitUntil("the guide says the link closed") { scene.has(runBlocking { getString(Res.string.phone_install_expired) }) }
            assertFalse(scene.has(address))
            assertEquals(null, scene.boundsOf(described(getString(Res.string.phone_install_qr_description))))
        }
    }

    @Test
    fun theRowInReglagesOpensTheGuide() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.NoApk)
        TestScene {
            Themed {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    phoneInstaller = installer,
                )
            }
        }.use { scene ->
            val label = getString(Res.string.settings_phone_install)
            val hasLabel = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            scene.scrollIntoView(hasLabel)
            app.settle()
            assertTrue(installer.sessions.isEmpty(), "nothing is served until the guide is opened")
            val action = getString(Res.string.settings_phone_install_action)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == action } == true }
            app.waitUntil("the guide opens") { scene.has(getString(Res.string.phone_install_no_apk)) }
            assertEquals(1, installer.sessions.size)
        }
    }
}
