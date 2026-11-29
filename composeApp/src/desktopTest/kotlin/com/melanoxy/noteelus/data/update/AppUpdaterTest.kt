package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdaterTest {

    private val validPkgUrl =
        "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/Noteelus-1.0.71-mac-apple-silicon.pkg"

    private fun validManifest(
        version: String = "1.0.71",
        url: String = validPkgUrl,
        sha256: String? = "0".repeat(64),
    ) = UpdateManifest(
        version = version,
        publishedAt = "2026-12-01",
        releaseNotesUrl = "https://noteelus.github.io/release-notes/#v$version",
        summary = "Faster notes and smoother updates.",
        assets = mapOf(
            UpdatePlatformKey.MAC_APPLE_SILICON.key to UpdateAsset(
                name = "Noteelus-$version-mac-apple-silicon.pkg",
                url = url,
                size = 1024L,
                sha256 = sha256,
            ),
        ),
    )

    private fun TestScope.makeUpdater(
        currentVersion: String = "1.0.70",
        fetcher: UpdateManifestFetcher,
        platform: AppUpdatePlatform = FakeUpdatePlatform(),
        settings: InMemoryDeviceSettings = InMemoryDeviceSettings(),
        enabled: Boolean = true,
        now: () -> Long = { 10_000_000_000L },
    ) = AppUpdater(
        currentVersion = currentVersion,
        fetcher = fetcher,
        platform = platform,
        settings = settings,
        scope = this,
        enabled = enabled,
        now = now,
    )

    @Test
    fun trustValidationAcceptsExpectedUrlsAndRejectsUnsafeOnes() {
        assertTrue(isTrustedDownloadUrl(validPkgUrl))
        assertFalse(isTrustedDownloadUrl("http://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/a.pkg"))
        assertFalse(isTrustedDownloadUrl("https://evil.example.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/a.pkg"))
        assertFalse(isTrustedDownloadUrl("https://user@github.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/a.pkg"))
        assertFalse(isTrustedDownloadUrl("https://github.com/Noteelus/noteelus.github.io/releases/download/../a.pkg"))
        assertFalse(isTrustedDownloadUrl("https://github.com/Other/repo/releases/download/v1.0.71/a.pkg"))

        assertTrue(isTrustedInfoUrl("https://noteelus.github.io/release-notes/#v1.0.71"))
        assertTrue(isTrustedInfoUrl("https://github.com/Noteelus/noteelus.github.io/releases/tag/v1.0.71"))
        assertFalse(isTrustedInfoUrl("https://evil.example.com/release-notes"))
    }

    @Test
    fun detectsDesktopPlatformsAndArchitectures() {
        assertEquals(UpdatePlatformKey.MAC_APPLE_SILICON, detectDesktopUpdatePlatform("Mac OS X", "aarch64"))
        assertEquals(UpdatePlatformKey.MAC_INTEL, detectDesktopUpdatePlatform("Mac OS X", "x86_64"))
        assertEquals(UpdatePlatformKey.WINDOWS, detectDesktopUpdatePlatform("Windows 11", "amd64"))
        assertEquals(UpdatePlatformKey.UNSUPPORTED, detectDesktopUpdatePlatform("Linux", "amd64"))
    }

    @Test
    fun fetcherReadsManifestAndFallsBackToGitHubApiOn404() = runTest {
        val manifestJson = """
            {
              "schemaVersion": 1,
              "version": "1.0.71",
              "publishedAt": "2026-12-01",
              "releaseNotesUrl": "https://noteelus.github.io/release-notes/#v1.0.71",
              "summary": "Update manifest summary",
              "assets": {
                "mac-apple-silicon": {
                  "name": "Noteelus-1.0.71-mac-apple-silicon.pkg",
                  "url": "$validPkgUrl",
                  "size": 1234,
                  "sha256": "${"a".repeat(64)}"
                }
              }
            }
        """.trimIndent()
        val primaryEngine = MockEngine {
            respond(manifestJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val primaryResult = KtorUpdateManifestFetcher(updateHttpClient(primaryEngine)).fetch()
        assertIs<UpdateFetchResult.Success>(primaryResult)
        assertEquals("1.0.71", primaryResult.manifest.version)
        assertEquals("Update manifest summary", primaryResult.manifest.summary)

        val fallbackEngine = MockEngine { request ->
            if (request.url.host == "noteelus.github.io") {
                respond("not found", HttpStatusCode.NotFound)
            } else {
                respond(
                    """
                    {
                      "tag_name": "v1.0.72",
                      "published_at": "2026-12-05T10:00:00Z",
                      "html_url": "https://github.com/Noteelus/noteelus.github.io/releases/tag/v1.0.72",
                      "assets": [
                        {
                          "name": "Noteelus-1.0.72-mac-apple-silicon.pkg",
                          "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.72/Noteelus-1.0.72-mac-apple-silicon.pkg",
                          "size": 999,
                          "digest": "sha256:${"b".repeat(64)}"
                        },
                        {
                          "name": "Noteelus-1.0.72-windows.exe",
                          "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.72/Noteelus-1.0.72-windows.exe",
                          "size": 888
                        }
                      ]
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val fallbackResult = KtorUpdateManifestFetcher(updateHttpClient(fallbackEngine)).fetch()
        assertIs<UpdateFetchResult.Success>(fallbackResult)
        assertEquals("1.0.72", fallbackResult.manifest.version)
        assertEquals("2026-12-05", fallbackResult.manifest.publishedAt)
        assertEquals("b".repeat(64), fallbackResult.manifest.assets["mac-apple-silicon"]?.sha256)
        assertEquals(888L, fallbackResult.manifest.assets["windows"]?.size)

        val brokenEngine = MockEngine { respond("oops", HttpStatusCode.InternalServerError) }
        assertEquals(UpdateFetchResult.Failed, KtorUpdateManifestFetcher(updateHttpClient(brokenEngine)).fetch())
    }

    @Test
    fun checkIfDueRespectsCooldownAutoCheckToggleAndNeverWritesOnConstruction() = runTest(StandardTestDispatcher()) {
        val settings = InMemoryDeviceSettings()
        var currentNow = 10_000_000_000L
        var fetchCount = 0
        val fetcher = UpdateManifestFetcher {
            fetchCount++
            UpdateFetchResult.Success(validManifest(version = "1.0.70"))
        }

        val updater = makeUpdater(fetcher = fetcher, settings = settings, now = { currentNow })
        // Construction must not write settings
        assertNull(settings.boolean("update.autoCheck"))
        assertNull(settings.long("update.lastCheckMillis"))

        updater.checkIfDue()
        advanceUntilIdle()
        assertEquals(1, fetchCount)
        assertIs<AppUpdateState.UpToDate>(updater.state.value)

        // Within 24h cooldown: skipped
        currentNow += 60_000L
        updater.checkIfDue()
        advanceUntilIdle()
        assertEquals(1, fetchCount)

        // After 24h, with auto-check off: skipped
        currentNow += 24L * 60L * 60L * 1000L + 1L
        updater.setAutoCheckEnabled(false)
        updater.checkIfDue()
        advanceUntilIdle()
        assertEquals(1, fetchCount)

        // Re-enable auto-check: runs
        updater.setAutoCheckEnabled(true)
        updater.checkIfDue()
        advanceUntilIdle()
        assertEquals(2, fetchCount)
    }

    @Test
    fun silentCheckErrorStaysIdleWhileManualCheckShowsError() = runTest(StandardTestDispatcher()) {
        val updater = makeUpdater(fetcher = UpdateManifestFetcher { UpdateFetchResult.Failed })
        updater.checkIfDue()
        advanceUntilIdle()
        assertIs<AppUpdateState.Idle>(updater.state.value)

        updater.checkNow()
        advanceUntilIdle()
        val err = assertIs<AppUpdateState.Error>(updater.state.value)
        assertEquals(UpdateErrorKind.CheckFailed, err.kind)
    }

    @Test
    fun dismissBannerPersistsPerVersionOnly() = runTest(StandardTestDispatcher()) {
        val settings = InMemoryDeviceSettings()
        var remoteVersion = "1.0.71"
        val fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(validManifest(version = remoteVersion)) }

        val first = makeUpdater(fetcher = fetcher, settings = settings)
        first.checkNow()
        advanceUntilIdle()
        assertFalse(assertIs<AppUpdateState.Available>(first.state.value).isDismissed)

        first.dismissBanner()
        assertTrue(assertIs<AppUpdateState.Available>(first.state.value).isDismissed)

        // Re-checking same version stays dismissed
        val second = makeUpdater(fetcher = fetcher, settings = settings)
        second.checkNow()
        advanceUntilIdle()
        assertTrue(assertIs<AppUpdateState.Available>(second.state.value).isDismissed)

        // Newer version shows banner again
        remoteVersion = "1.0.72"
        second.checkNow()
        advanceUntilIdle()
        val newer = assertIs<AppUpdateState.Available>(second.state.value)
        assertEquals("1.0.72", newer.update.version)
        assertFalse(newer.isDismissed)
    }

    @Test
    fun downloadAndInstallHandlesSuccessPermissionAndIntegrityFailure() = runTest(StandardTestDispatcher()) {
        val platform = FakeUpdatePlatform()
        val updater = makeUpdater(
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(validManifest()) },
            platform = platform,
        )
        var exitRequested = false
        updater.onRequestAppExit = { exitRequested = true }

        updater.checkNow()
        advanceUntilIdle()
        assertIs<AppUpdateState.Available>(updater.state.value)

        // Integrity mismatch
        platform.nextDownload = UpdateDownloadResult.IntegrityMismatch
        updater.downloadAndInstall()
        advanceUntilIdle()
        assertEquals(UpdateErrorKind.IntegrityFailed, assertIs<AppUpdateState.Error>(updater.state.value).kind)

        // Android install permission prompt
        platform.nextDownload = UpdateDownloadResult.Success("/tmp/Noteelus-1.0.71-mac-apple-silicon.pkg")
        platform.nextInstall = UpdateInstallResult.NeedsInstallPermission
        updater.downloadAndInstall()
        advanceUntilIdle()
        assertTrue(assertIs<AppUpdateState.ReadyToInstall>(updater.state.value).needsInstallPermission)
        assertFalse(exitRequested)

        // Success with app exit (Windows behavior)
        platform.nextInstall = UpdateInstallResult.Launched(shouldExitApp = true)
        updater.installDownloaded()
        advanceUntilIdle()
        assertFalse(assertIs<AppUpdateState.ReadyToInstall>(updater.state.value).needsInstallPermission)
        assertTrue(exitRequested)
    }

    @Test
    fun desktopPlatformVerifiesSha256AndDeletesCorruptedStagingFiles() = runTest {
        val staging = Files.createTempDirectory("noteelus-update-staging").toFile()
        try {
            val payload = "fake-installer-binary-content".encodeToByteArray()
            val validSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
            val engine = MockEngine {
                respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, payload.size.toString()))
            }
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(engine),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { staging },
            )

            val bad = platform.downloadToStaging(
                url = validPkgUrl,
                fileName = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                expectedSize = payload.size.toLong(),
                expectedSha256 = "f".repeat(64),
            ) { _, _ -> }
            assertEquals(UpdateDownloadResult.IntegrityMismatch, bad)
            assertEquals(emptyList(), staging.list().orEmpty().toList())

            val ok = platform.downloadToStaging(
                url = validPkgUrl,
                fileName = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                expectedSize = payload.size.toLong(),
                expectedSha256 = validSha,
            ) { _, _ -> }
            val success = assertIs<UpdateDownloadResult.Success>(ok)
            assertTrue(File(success.filePath).isFile)
            assertEquals(payload.toList(), File(success.filePath).readBytes().toList())
        } finally {
            staging.deleteRecursively()
        }
    }

    private class FakeUpdatePlatform : AppUpdatePlatform {
        override val platformKey: UpdatePlatformKey = UpdatePlatformKey.MAC_APPLE_SILICON
        override val supportsInAppInstall: Boolean = true
        var nextDownload: UpdateDownloadResult = UpdateDownloadResult.Success("/tmp/update.pkg")
        var nextInstall: UpdateInstallResult = UpdateInstallResult.Launched(shouldExitApp = false)

        override suspend fun downloadToStaging(
            url: String,
            fileName: String,
            expectedSize: Long?,
            expectedSha256: String?,
            onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        ): UpdateDownloadResult {
            onProgress(512L, 1024L)
            onProgress(1024L, 1024L)
            return nextDownload
        }

        override suspend fun launchInstaller(filePath: String): UpdateInstallResult = nextInstall
    }
}
