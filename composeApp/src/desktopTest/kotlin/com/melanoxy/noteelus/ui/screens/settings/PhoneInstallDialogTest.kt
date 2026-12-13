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
import noteelus.composeapp.generated.resources.phone_install_preparing
import noteelus.composeapp.generated.resources.phone_install_qr_description
import noteelus.composeapp.generated.resources.phone_install_step_allow
import noteelus.composeapp.generated.resources.phone_install_step_drive
import noteelus.composeapp.generated.resources.phone_install_step_open
import noteelus.composeapp.generated.resources.phone_install_step_scan
import noteelus.composeapp.generated.resources.settings_phone_install
import noteelus.composeapp.generated.resources.settings_phone_install_action
import org.jetbrains.compose.resources.getString
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import javax.swing.SwingUtilities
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

    // gate holds open() back, as a large .apk read and a server started do
    private class FakeInstaller(val offer: PhoneInstallOffer, val gate: CountDownLatch? = null) : PhoneInstaller {
        val sessions = CopyOnWriteArrayList<FakeSession>()
        val openedOnTheMainThread = CopyOnWriteArrayList<Boolean>()
        override fun open(): FakeSession {
            openedOnTheMainThread += SwingUtilities.isEventDispatchThread()
            gate?.await()
            return FakeSession(offer).also { sessions += it }
        }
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
            assertFalse(scene.has(getString(Res.string.phone_install_step_drive)), "no Drive step while this computer is not connected")
        }
    }

    // Connected to Drive here: a fourth step sends the phone to Drive, where the notes are
    @Test
    fun connectedToDriveTheGuideEndsWithTheDriveSignInOnThePhone() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address))
        TestScene { Themed { PhoneInstallDialog(installer, driveConnected = true) {} } }.use { scene ->
            app.waitUntil("the address shows") { scene.has(address) }
            val drive = getString(Res.string.phone_install_step_drive)
            assertTrue(scene.has(drive))
            assertTrue(scene.has("4"), "numbered after the three others")
            assertEquals("Connectez-vous à Google Drive sur le téléphone pour retrouver vos notes.", textIn(java.util.Locale.FRANCE))
        }
    }

    private fun textIn(locale: java.util.Locale): String {
        val before = java.util.Locale.getDefault()
        return try {
            java.util.Locale.setDefault(locale)
            runBlocking { getString(Res.string.phone_install_step_drive) }
        } finally {
            java.util.Locale.setDefault(before)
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

    // The .apk is read and the server started off the main thread: the guide waits quietly meanwhile
    @Test
    fun theGuideOpensItsSessionOffTheMainThreadAndWaitsQuietly() = runBlocking {
        val gate = CountDownLatch(1)
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address), gate)
        TestScene { Themed { PhoneInstallDialog(installer) {} } }.use { scene ->
            val preparing = getString(Res.string.phone_install_preparing)
            app.waitUntil("the guide says it prepares the link") { scene.has(preparing) }
            assertEquals(listOf(false), installer.openedOnTheMainThread.toList(), "opened off the main thread")
            assertFalse(scene.has(address))
            assertTrue(scene.has(getString(Res.string.phone_install_iphone)), "the rest of the guide is there meanwhile")
            gate.countDown()
            app.waitUntil("the address shows") { scene.has(address) }
            assertFalse(scene.has(preparing))
        }
    }

    // A guide closed, or a lock fallen, while the server was starting: the server it started is
    // closed as soon as it is there, never left listening
    @Test
    fun aSessionThatOpensAfterTheGuideLeftIsClosedAtOnce() = runBlocking {
        val gate = CountDownLatch(1)
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address), gate)
        var isShown by mutableStateOf(true)
        TestScene { Themed { if (isShown) PhoneInstallDialog(installer) {} } }.use { scene ->
            app.waitUntil("the guide is opening") { scene.has(runBlocking { getString(Res.string.phone_install_preparing) }) }
            isShown = false
            app.waitUntil("the guide is gone") { !scene.has(runBlocking { getString(Res.string.phone_install_iphone) }) }
            gate.countDown()
            app.waitUntil("the late session is closed") { installer.sessions.singleOrNull()?.closedCount == 1 }
            assertFalse(installer.sessions.single().isOpen.value)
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
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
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

    // Réglages give the guide whether this computer is connected to Drive
    @Test
    fun reglagesConnectedToDriveOpenTheGuideWithItsDriveStep() = runBlocking {
        val installer = FakeInstaller(PhoneInstallOffer.Serving(address))
        TestScene {
            Themed {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    driveAuth = com.melanoxy.noteelus.data.drive.FakeDriveAuth(),
                    phoneInstaller = installer,
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { scene ->
            val label = getString(Res.string.settings_phone_install)
            scene.scrollIntoView { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            app.settle()
            val action = getString(Res.string.settings_phone_install_action)
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == action } == true }
            app.waitUntil("the guide shows its steps") { scene.has(address) }
            assertTrue(scene.has(getString(Res.string.phone_install_step_drive)))
        }
    }
}
