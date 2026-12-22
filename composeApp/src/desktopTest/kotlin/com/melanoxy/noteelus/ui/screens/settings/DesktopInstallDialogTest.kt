package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.data.update.DOWNLOAD_PAGE_URL
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.desktop_install_copied
import noteelus.composeapp.generated.resources.desktop_install_copy
import noteelus.composeapp.generated.resources.desktop_install_highlights
import noteelus.composeapp.generated.resources.desktop_install_open_page
import noteelus.composeapp.generated.resources.desktop_install_platforms
import noteelus.composeapp.generated.resources.desktop_install_share
import noteelus.composeapp.generated.resources.desktop_install_share_subject
import noteelus.composeapp.generated.resources.desktop_install_step_drive
import noteelus.composeapp.generated.resources.desktop_install_step_install
import noteelus.composeapp.generated.resources.desktop_install_step_open
import noteelus.composeapp.generated.resources.settings_desktop_install
import noteelus.composeapp.generated.resources.settings_desktop_install_action
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopInstallDialogTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(realLocale)
    }

    private class FakeSharer(override val copiesToClipboard: Boolean) : NoteSharer {
        val shared = AtomicReference<Pair<String, String>?>(null)
        override suspend fun shareText(subject: String, text: String) {
            shared.set(subject to text)
        }
    }

    private fun TestScene.has(text: String) = texts.any { it.first == text }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
            NoteeTheme { content() }
        }
    }

    @Test
    fun dialogShowsDownloadUrlStepsAndHighlightsWithoutDriveWhenSignedOut() = runBlocking {
        TestScene {
            Themed { DesktopInstallDialog(driveConnected = false, noteSharer = null) {} }
        }.use { scene ->
            app.settle()
            assertTrue(scene.has(DOWNLOAD_PAGE_URL))
            assertTrue(scene.has(getString(Res.string.desktop_install_platforms).uppercase()))
            assertTrue(scene.has(getString(Res.string.desktop_install_step_open)))
            assertTrue(scene.has(getString(Res.string.desktop_install_step_install)))
            assertTrue(scene.has(getString(Res.string.desktop_install_highlights)))
            assertFalse(scene.has(getString(Res.string.desktop_install_step_drive)))
            assertFalse(scene.has(getString(Res.string.desktop_install_share)))
        }
    }

    @Test
    fun dialogHidesShareActionWhenSharerOnlyCopiesToClipboard() = runBlocking {
        TestScene {
            Themed { DesktopInstallDialog(noteSharer = FakeSharer(copiesToClipboard = true)) {} }
        }.use { scene ->
            app.settle()
            assertFalse(scene.has(getString(Res.string.desktop_install_share)))
            assertTrue(scene.has(getString(Res.string.desktop_install_copy)))
        }
    }

    @Test
    fun dialogShowsDriveStepWhenConnected() = runBlocking {
        TestScene {
            Themed { DesktopInstallDialog(driveConnected = true) {} }
        }.use { scene ->
            app.settle()
            assertTrue(scene.has(getString(Res.string.desktop_install_step_drive)))
        }
    }

    @Test
    fun copyOpenAndShareActionsInvokePlatformHandlers() = runBlocking {
        val copiedRef = AtomicReference<String?>(null)
        val openedRef = AtomicReference<String?>(null)
        val sharer = FakeSharer(copiesToClipboard = false)
        val fakeClipboard = object : ClipboardManager {
            override fun getText(): AnnotatedString? = copiedRef.get()?.let { AnnotatedString(it) }
            override fun setText(annotatedString: AnnotatedString) {
                copiedRef.set(annotatedString.text)
            }
        }
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedRef.set(uri)
            }
        }

        TestScene {
            CompositionLocalProvider(
                LocalClipboardManager provides fakeClipboard,
                LocalUriHandler provides fakeUriHandler,
            ) {
                Themed {
                    DesktopInstallDialog(noteSharer = sharer) {}
                }
            }
        }.use { scene ->
            app.settle()
            val copyLabel = getString(Res.string.desktop_install_copy)
            val copiedLabel = getString(Res.string.desktop_install_copied)
            val openLabel = getString(Res.string.desktop_install_open_page)
            val shareLabel = getString(Res.string.desktop_install_share)
            val shareSubject = getString(Res.string.desktop_install_share_subject)

            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == copyLabel } == true }
            app.waitUntil("copied label appears") { scene.has(copiedLabel) }
            assertEquals(DOWNLOAD_PAGE_URL, copiedRef.get())

            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == openLabel } == true }
            app.waitUntil("uri handler opened") { openedRef.get() == DOWNLOAD_PAGE_URL }
            assertEquals(DOWNLOAD_PAGE_URL, openedRef.get())

            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == shareLabel } == true }
            app.waitUntil("share handler invoked") { sharer.shared.get() != null }
            assertEquals(shareSubject to DOWNLOAD_PAGE_URL, sharer.shared.get())
        }
    }

    @Test
    fun theRowInReglagesOpensTheDesktopGuideWhenEnabledAndIsHiddenOnDesktop() = runBlocking {
        val label = getString(Res.string.settings_desktop_install)
        val action = getString(Res.string.settings_desktop_install_action)
        val driveStep = getString(Res.string.desktop_install_step_drive)

        // Hidden by default on desktop
        TestScene {
            Themed {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { scene ->
            app.settle()
            assertFalse(scene.has(label))
        }

        // Visible and interactive when enabled (mobile/web)
        TestScene {
            Themed {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = app.userPreferencesRepository,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    driveAuth = FakeDriveAuth(),
                    showDesktopInstall = true,
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { scene ->
            scene.scrollIntoView { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            app.settle()
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == action } == true }
            app.waitUntil("desktop guide opens") { scene.has(DOWNLOAD_PAGE_URL) }
            assertTrue(scene.has(driveStep))
        }
    }
}
