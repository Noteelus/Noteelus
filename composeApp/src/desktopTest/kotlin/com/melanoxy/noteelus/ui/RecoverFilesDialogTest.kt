package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.PhoneWithKeyboard
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialog
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogHost
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryProgress
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryStage
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.OffDriveSync
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.recover_files_stage_drive
import noteelus.composeapp.generated.resources.recover_files_stage_drive_count
import noteelus.composeapp.generated.resources.recover_files_stage_recovering_count
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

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

    @Test
    fun scanningShowsIndeterminateThenDeterminateProgressAndTransitionsToForm() = runBlocking<Unit> {
        val probeStarted = CompletableDeferred<Unit>()
        val releaseProbe = CompletableDeferred<Unit>()
        var emitProgress: ((Int, Int) -> Unit)? = null
        val controlledDriveSync = object : DriveSync by OffDriveSync {
            override suspend fun probeRemoteDamagedSealedFiles(
                containerUuid: String,
                onProgress: (done: Int, total: Int) -> Unit,
                onRemoteRepaired: (Int) -> Unit,
            ): Set<String> {
                emitProgress = onProgress
                probeStarted.complete(Unit)
                releaseProbe.await()
                return setOf("remote.nfile")
            }
        }
        app.close()
        val testApp = EditorTestApp(withVault = true, driveSync = controlledDriveSync, autosaveDebounceMillis = 60_000)
        try {
            val testVault = checkNotNull(testApp.vault)
            val testDialogs = checkNotNull(testApp.containerDialogs)
            val containerId = testApp.noteRepository.createContainer("Coffre", ContainerColor.Violet)
            testVault.encrypt(containerId, password.toCharArray())
            val container = checkNotNull(testApp.noteRepository.getContainerById(containerId).first())

            TestScene(1600, 1400, 2f) {
                Themed(ThemeMode.Light, 800, 700) { ContainerDialogHost(testDialogs, null) }
            }.use { screen ->
                testDialogs.show(ContainerDialog.RecoverFiles(container, damagedNames = setOf("video.mp4")))
                probeStarted.await()

                val scanningDriveLabel = getString(Res.string.recover_files_stage_drive)
                testApp.waitUntil("indeterminate progress bar during scan", WAIT) {
                    screen.boundsOf {
                        it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) == ProgressBarRangeInfo.Indeterminate
                    } != null && screen.texts.any { it.first == scanningDriveLabel }
                }

                emitProgress!!.invoke(1, 3)
                val countedDriveLabel = getString(Res.string.recover_files_stage_drive_count, 1, 3)
                testApp.waitUntil("determinate progress bar during scan", WAIT) {
                    val info = screen.boundsOf {
                        val range = it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                        range != null && range != ProgressBarRangeInfo.Indeterminate && kotlin.math.abs(range.current - (1f / 3f)) < 0.01f
                    }
                    info != null && screen.texts.any { it.first == countedDriveLabel }
                }

                releaseProbe.complete(Unit)
                testApp.waitUntil("form fields appear after scan", WAIT) { screen.textFields.size == 3 }
                assertTrue(screen.boundsOf { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null } == null)
            }
        } finally {
            testApp.close()
        }
    }

    @Test
    fun workingRecoveryShowsDeterminateProgressBarAndFileCount() = runBlocking<Unit> {
        val container = coffre()
        val workingLabel = getString(Res.string.recover_files_stage_recovering_count, 2, 5)

        TestScene(1600, 1400, 2f) {
            Themed(ThemeMode.Light, 800, 700) { ContainerDialogHost(dialogs, null) }
        }.use { screen ->
            dialogs.show(ContainerDialog.RecoverFiles(container, damagedNames = setOf("video.mp4")))
            app.waitUntil("scan finishes before working state", WAIT) { screen.textFields.size == 3 }

            dialogs.show(
                ContainerDialog.RecoverFiles(
                    container = container,
                    damagedNames = setOf("video.mp4"),
                    isWorking = true,
                    progress = RecoveryProgress(RecoveryStage.RecoveringFiles, done = 2, total = 5),
                )
            )

            app.waitUntil("working determinate progress bar and label", WAIT) {
                screen.boundsOf {
                    val range = it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                    range != null && range != ProgressBarRangeInfo.Indeterminate && kotlin.math.abs(range.current - 0.4f) < 0.01f
                } != null && screen.texts.any { it.first == workingLabel }
            }
        }
    }
}
