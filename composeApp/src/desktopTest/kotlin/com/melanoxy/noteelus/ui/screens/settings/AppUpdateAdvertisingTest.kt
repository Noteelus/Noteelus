package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.update.AppUpdateState
import com.melanoxy.noteelus.data.update.AppUpdater
import com.melanoxy.noteelus.data.update.AvailableUpdate
import com.melanoxy.noteelus.data.update.DisabledAppUpdatePlatform
import com.melanoxy.noteelus.data.update.UpdateAsset
import com.melanoxy.noteelus.data.update.UpdateFetchResult
import com.melanoxy.noteelus.data.update.UpdateManifest
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.settings_close
import noteelus.composeapp.generated.resources.update_banner_action
import noteelus.composeapp.generated.resources.update_banner_install
import noteelus.composeapp.generated.resources.update_banner_ready
import noteelus.composeapp.generated.resources.update_banner_ready_manual
import noteelus.composeapp.generated.resources.update_banner_restart
import noteelus.composeapp.generated.resources.update_banner_title
import org.jetbrains.compose.resources.getString
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppUpdateAdvertisingTest {

    private val prevLocale = Locale.getDefault()

    @BeforeTest
    fun setFrenchLocale() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(prevLocale)
    }

    private fun sampleUpdate(version: String = "1.0.97") = AvailableUpdate(
        version = version,
        publishedAt = "2026-12-03",
        summary = "Annonce plus visible des mises à jour sur mobile et desktop.",
        releaseNotesUrl = "https://noteelus.github.io/release-notes/#v$version",
        asset = UpdateAsset(
            name = "Noteelus-$version-mac-apple-silicon.pkg",
            url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v$version/Noteelus-$version-mac-apple-silicon.pkg",
            size = 124_000_000L,
            sha256 = "0".repeat(64),
        ),
        canInstallInApp = true,
    )

    private fun TestScene.clickText(text: String) {
        val rect = texts.first { it.first == text }.second
        clickAt(rect.center.x, rect.center.y)
        renderFrame()
    }

    @Test
    fun bannerSupportsAvailableSilentRestartAndManualInstallActions() = runBlocking {
        val opens = AtomicInteger(0)
        val restarts = AtomicInteger(0)
        val installs = AtomicInteger(0)
        val dismisses = AtomicInteger(0)

        val update = sampleUpdate("1.0.97")
        val availableTitle = getString(Res.string.update_banner_title, update.version)
        val actionLabel = getString(Res.string.update_banner_action)
        val closeDesc = getString(Res.string.settings_close)

        TestScene(440, 100) {
            NoteeTheme {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    AppUpdateBanner(
                        version = update.version,
                        onOpenUpdate = { opens.incrementAndGet() },
                        onDismiss = { dismisses.incrementAndGet() },
                        summary = update.summary,
                        currentVersion = "1.0.96",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == availableTitle })
            scene.clickText(actionLabel)
            assertEquals(1, opens.get())
            val closeRect = scene.boundsOf {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(closeDesc) == true
            }
            // Verify close button exists and triggers dismiss
            if (closeRect != null) {
                scene.clickAt(closeRect.center.x, closeRect.center.y)
                scene.renderFrame()
            }
            assertEquals(1, dismisses.get())
        }

        val readyTitle = getString(Res.string.update_banner_ready, update.version)
        val restartLabel = getString(Res.string.update_banner_restart)
        TestScene(440, 100) {
            NoteeTheme {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    AppUpdateBanner(
                        version = update.version,
                        onOpenUpdate = { opens.incrementAndGet() },
                        onDismiss = {},
                        isReadyToRestart = true,
                        onRestartNow = { restarts.incrementAndGet() },
                        currentVersion = "1.0.96",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == readyTitle })
            scene.clickText(restartLabel)
            assertEquals(1, restarts.get())
        }

        val manualTitle = getString(Res.string.update_banner_ready_manual, update.version)
        val installLabel = getString(Res.string.update_banner_install)
        TestScene(440, 100) {
            NoteeTheme {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    AppUpdateBanner(
                        version = update.version,
                        onOpenUpdate = { opens.incrementAndGet() },
                        onDismiss = {},
                        isReadyToInstallManual = true,
                        onInstallNow = { installs.incrementAndGet() },
                        currentVersion = "1.0.96",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == manualTitle })
            scene.clickText(installLabel)
            assertEquals(1, installs.get())
        }
    }

    @Test
    fun desktopTabBarOmitsUpdatePillEvenWhenUpdateIsAvailable() = runBlocking {
        val update = sampleUpdate("1.0.97")
        val updater = AppUpdater(
            currentVersion = "1.0.96",
            fetcher = {
                UpdateFetchResult.Success(
                    UpdateManifest(
                        version = update.version,
                        publishedAt = update.publishedAt,
                        releaseNotesUrl = update.releaseNotesUrl,
                        summary = update.summary,
                        assets = emptyMap(),
                    )
                )
            },
            platform = DisabledAppUpdatePlatform,
            settings = InMemoryDeviceSettings(),
            scope = this,
            enabled = true,
        )
        updater.checkNow()
        withTimeout(2_000) {
            updater.state.first { it is AppUpdateState.Available }
        }

        TestScene(800, 60) {
            NoteeTheme {
                CompositionLocalProvider(LocalAppUpdater provides updater) {
                    NoteeTabContent(
                        noteeTabUiState = NoteeTabUiState(
                            tabListStateFlow = MutableStateFlow(listOf(NoteTabStateItem(0, 1L, "Note", true))),
                            onTabClick = {},
                            onAdditionalTabAction = {},
                        ),
                        withDriveWarning = false,
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            assertFalse(scene.texts.any { it.first.contains(update.version) })
        }
    }

    @Test
    fun floatingBannerIsSuppressedWhileOverlayIsOpen() = runBlocking {
        val update = sampleUpdate("1.0.97")
        val bannerTitle = getString(Res.string.update_banner_title, update.version)

        val bannerHost = AppUpdateBannerHostState()
        var isDrawerOpen by mutableStateOf(false)
        var isSettingsOpen by mutableStateOf(false)

        TestScene(420, 200) {
            NoteeTheme {
                CompositionLocalProvider(LocalAppUpdateBannerHost provides bannerHost) {
                    Box(Modifier.fillMaxSize().padding(8.dp)) {
                        SuppressAppUpdateBanner(active = isDrawerOpen)
                        if (isSettingsOpen) {
                            SuppressAppUpdateBanner()
                        }
                        if (!bannerHost.isSuppressed) {
                            AppUpdateBanner(
                                version = update.version,
                                onOpenUpdate = {},
                                onDismiss = {},
                                summary = update.summary,
                                currentVersion = "1.0.96",
                                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                            )
                        }
                    }
                }
            }
        }.use { scene ->
            // Main screen: floating banner is visible
            scene.renderFrame()
            assertFalse(bannerHost.isSuppressed)
            assertTrue(scene.texts.any { it.first == bannerTitle })

            // Mobile drawer opens: floating banner hides so it does not cover the drawer header
            isDrawerOpen = true
            scene.renderFrame()
            scene.renderFrame()
            assertTrue(bannerHost.isSuppressed)
            assertFalse(scene.texts.any { it.first == bannerTitle })

            // Transition drawer -> Settings: both active momentarily, then drawer closes; banner stays hidden
            isSettingsOpen = true
            scene.renderFrame()
            scene.renderFrame()
            assertTrue(bannerHost.isSuppressed)
            isDrawerOpen = false
            scene.renderFrame()
            scene.renderFrame()
            assertTrue(bannerHost.isSuppressed)
            assertFalse(scene.texts.any { it.first == bannerTitle })

            // Settings closes: floating banner reappears cleanly
            isSettingsOpen = false
            scene.renderFrame()
            scene.renderFrame()
            assertFalse(bannerHost.isSuppressed)
            assertTrue(scene.texts.any { it.first == bannerTitle })
        }
    }

    @Test
    fun renderLightAndDarkUpdateAdvertisingPreviews() {
        val outPath = System.getenv("NOTEELUS_UPDATE_PREVIEW_DIR")
        val outDir = outPath?.let { File(it).apply { mkdirs() } }
        val update = sampleUpdate("1.0.97")

        listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
            TestScene(width = 1600, height = 1320, density = 2f) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                    UpdateAdvertisingPreviewSheet(update = update)
                }
            }.use { scene ->
                scene.renderFrame()
                val bytes = scene.png()
                assertTrue(bytes.isNotEmpty())
                outDir?.let { File(it, "update-advertising-$suffix.png").writeBytes(bytes) }
            }
        }
    }

    @Composable
    private fun UpdateAdvertisingPreviewSheet(update: AvailableUpdate) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Notee.colors.windowBg)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "Noteelus Update Advertising Preview",
                style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PreviewSection("Desktop Banner (420dp)") {
                        AppUpdateBanner(
                            version = update.version,
                            onOpenUpdate = {},
                            onDismiss = {},
                            summary = update.summary,
                            currentVersion = "1.0.96",
                            modifier = Modifier.width(420.dp),
                        )
                    }
                    PreviewSection("Desktop Banner — Ready to Restart (420dp)") {
                        AppUpdateBanner(
                            version = update.version,
                            onOpenUpdate = {},
                            onDismiss = {},
                            isReadyToRestart = true,
                            summary = update.summary,
                            currentVersion = "1.0.96",
                            modifier = Modifier.width(420.dp),
                        )
                    }
                    PreviewSection("Mobile Top Banner (390dp)") {
                        AppUpdateBanner(
                            version = update.version,
                            onOpenUpdate = {},
                            onDismiss = {},
                            summary = update.summary,
                            currentVersion = "1.0.96",
                            modifier = Modifier.width(366.dp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun PreviewSection(label: String, content: @Composable () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = label,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
            )
            content()
        }
    }
}
