package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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
        assertEquals(UpdatePlatformKey.LINUX_X64, detectDesktopUpdatePlatform("Linux", "amd64"))
        assertEquals(UpdatePlatformKey.LINUX_X64, detectDesktopUpdatePlatform("Linux", "x86_64"))
        assertEquals(UpdatePlatformKey.UNSUPPORTED, detectDesktopUpdatePlatform("Linux", "aarch64"))
    }

    @Test
    fun detectsSnapEnvironmentAndDisablesInAppLinuxUpdates() = runTest {
        assertFalse(isRunningInSnap(null, null))
        assertFalse(isRunningInSnap("", "   "))
        assertTrue(isRunningInSnap("/snap/noteelus/1", null))
        assertTrue(isRunningInSnap(null, "noteelus"))

        val root = Files.createTempDirectory("noteelus-snap-update-test").toFile()
        try {
            val fakeAppImage = File(root, "Noteelus-1.0.281-linux-x86_64.AppImage").apply { writeText("appimage") }
            var processStarted = false
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine { error("unexpected download") }),
                osName = "Linux",
                osArch = "amd64",
                stagingDirProvider = { File(root, "staging") },
                processStarter = {
                    processStarted = true
                    error("processStarter must not be invoked when snapManaged=true")
                },
                snapManaged = true,
            )

            assertEquals(UpdatePlatformKey.LINUX_X64, platform.platformKey)
            assertFalse(platform.supportsInAppInstall)
            assertFalse(platform.supportsSilentUpdate)

            val deltaResult = platform.downloadDeltaToStaging(
                asset = UpdateAsset(
                    name = fakeAppImage.name,
                    url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.281/${fakeAppImage.name}",
                    size = 8L,
                    sha256 = "a".repeat(64),
                ),
                delta = UpdateDelta(
                    fromVersion = "1.0.280",
                    kind = "file",
                    name = "Noteelus-delta-1.0.280-to-1.0.281-linux-x64.ndelta",
                    url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.281/Noteelus-delta-1.0.280-to-1.0.281-linux-x64.ndelta",
                    size = 4L,
                    sha256 = "b".repeat(64),
                ),
                targetVersion = "1.0.281",
                onProgress = { _, _ -> },
            )
            assertNull(deltaResult)

            val installResult = platform.launchInstaller(fakeAppImage.absolutePath)
            assertIs<UpdateInstallResult.Failed>(installResult)
            assertFalse(processStarted)
        } finally {
            root.deleteRecursively()
        }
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

        // Within 6h cooldown: skipped
        currentNow += 5L * 60L * 60L * 1000L + 59L * 60L * 1000L
        updater.checkIfDue()
        advanceUntilIdle()
        assertEquals(1, fetchCount)

        // After 6h, with auto-check off: skipped
        currentNow += 60L * 1000L + 1L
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
    fun requestOpenDialogEmitsAndStateHelpersReflectUpdateAvailability() = runTest(StandardTestDispatcher()) {
        val updater = makeUpdater(fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(validManifest()) })
        val pendingDialog = async { updater.openDialogRequests.first() }
        advanceUntilIdle()
        updater.requestOpenDialog()
        pendingDialog.await()

        assertNull(AppUpdateState.Idle.advertisedUpdate)
        assertNull(AppUpdateState.Checking.advertisedUpdate)
        assertNull(AppUpdateState.UpToDate(0L).advertisedUpdate)
        assertNull(AppUpdateState.Error(UpdateErrorKind.CheckFailed).advertisedUpdate)

        val update = AvailableUpdate(
            version = "1.0.97",
            publishedAt = "2026-12-03",
            summary = "Release summary",
            releaseNotesUrl = "https://noteelus.github.io/release-notes/#v1.0.97",
            asset = null,
            canInstallInApp = true,
        )
        assertEquals(update, AppUpdateState.Available(update, isDismissed = true).advertisedUpdate)
        assertEquals(update, AppUpdateState.Downloading(update, 10L, 100L).advertisedUpdate)
        assertEquals(update, AppUpdateState.Installing(update).advertisedUpdate)
        assertEquals(update, AppUpdateState.Error(UpdateErrorKind.DownloadFailed, update).advertisedUpdate)

        val silentReady = AppUpdateState.ReadyToInstall(update, "/tmp/a.pkg", isSilentInstallReady = true)
        assertTrue(silentReady.isReadyToRestart)
        assertFalse(silentReady.isReadyToInstallManual)

        val manualReady = AppUpdateState.ReadyToInstall(update, "/tmp/a.apk", isSilentInstallReady = false)
        assertFalse(manualReady.isReadyToRestart)
        assertTrue(manualReady.isReadyToInstallManual)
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
    fun desktopPlatformVerifiesSha256ReusesCachedStagingAndDeletesCorruptedFiles() = runTest {
        val staging = Files.createTempDirectory("noteelus-update-staging").toFile()
        try {
            val payload = "fake-installer-binary-content".encodeToByteArray()
            val validSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
            var httpRequests = 0
            val engine = MockEngine {
                httpRequests++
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
            assertEquals(1, httpRequests)

            val ok = platform.downloadToStaging(
                url = validPkgUrl,
                fileName = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                expectedSize = payload.size.toLong(),
                expectedSha256 = validSha,
            ) { _, _ -> }
            val success = assertIs<UpdateDownloadResult.Success>(ok)
            assertTrue(File(success.filePath).isFile)
            assertEquals(payload.toList(), File(success.filePath).readBytes().toList())
            assertEquals(2, httpRequests)

            // Re-requesting the exact same verified asset reuses the local staged file with zero HTTP calls
            val cached = platform.downloadToStaging(
                url = validPkgUrl,
                fileName = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                expectedSize = payload.size.toLong(),
                expectedSha256 = validSha,
            ) { _, _ -> }
            assertEquals(success.filePath, assertIs<UpdateDownloadResult.Success>(cached).filePath)
            assertEquals(2, httpRequests)
        } finally {
            staging.deleteRecursively()
        }
    }

    @Test
    fun silentBackgroundPreDownloadTransitionsToReadyToInstallAndDismissesPerVersion() = runTest(StandardTestDispatcher()) {
        val settings = InMemoryDeviceSettings()
        val platform = FakeUpdatePlatform(silentSupported = true)
        val updater = makeUpdater(
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(validManifest()) },
            platform = platform,
            settings = settings,
        )
        var exitRequested = false
        updater.onRequestAppExit = { exitRequested = true }

        updater.checkIfDue()
        advanceUntilIdle()

        val ready = assertIs<AppUpdateState.ReadyToInstall>(updater.state.value)
        assertTrue(ready.isSilentInstallReady)
        assertFalse(ready.isDismissed)
        assertFalse(exitRequested)

        updater.dismissBanner()
        assertTrue(assertIs<AppUpdateState.ReadyToInstall>(updater.state.value).isDismissed)

        updater.installDownloaded()
        advanceUntilIdle()
        assertTrue(exitRequested)
    }

    @Test
    fun windowsLaunchInstallerPassesSilentAndRelaunchFlags() = runTest {
        val staging = Files.createTempDirectory("noteelus-win-staging").toFile()
        try {
            val exe = File(staging, "Noteelus-1.0.74-windows.exe").apply { writeText("stub") }
            val launched = mutableListOf<List<String>>()
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine { error("no network") }),
                osName = "Windows 11",
                osArch = "amd64",
                stagingDirProvider = { staging },
                processStarter = { cmd ->
                    launched += cmd
                    ProcessBuilder("true").start()
                },
            )

            val result = platform.launchInstaller(exe.absolutePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = true), result)
            assertEquals(listOf(listOf(exe.absolutePath, "/S", "/RELAUNCH")), launched)
        } finally {
            staging.deleteRecursively()
        }
    }

    @Test
    fun macLaunchInstallerAppliesSilentlyWhenWritableAndFallsBackOtherwise() = runTest {
        val root = Files.createTempDirectory("noteelus-mac-silent").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val appsDir = File(root, "Applications").apply { mkdirs() }
            val currentApp = File(appsDir, "Noteelus.app").apply {
                File(this, "Contents").mkdirs()
                File(this, "Contents/Info.plist").writeText("plist")
            }
            val pkg = File(staging, "Noteelus-1.0.74-mac-apple-silicon.pkg").apply { writeText("pkg") }

            val started = mutableListOf<List<String>>()
            val commands = mutableListOf<List<String>>()
            var codesignExit = 0
            var appWritable = true

            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine { error("no network") }),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { staging },
                macAppBundleProvider = { currentApp },
                macAppWritableCheck = { appWritable },
                processStarter = { cmd ->
                    started += cmd
                    ProcessBuilder("true").start()
                },
                commandRunner = { cmd ->
                    commands += cmd
                    val bin = cmd.firstOrNull()?.substringAfterLast('/')
                    if (bin == "pkgutil") {
                        val expanded = File(cmd.last())
                        val extracted = File(expanded, "Noteelus-app.pkg/Payload/Noteelus.app")
                        File(extracted, "Contents").mkdirs()
                        File(extracted, "Contents/Info.plist").writeText("new-plist")
                    }
                    if (bin == "codesign") codesignExit else 0
                },
                currentPidProvider = { 42424L },
            )

            // 1. Writable bundle -> expand, codesign verify, launch apply-update.sh, exit app
            val silentResult = platform.launchInstaller(pkg.absolutePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = true), silentResult)
            assertEquals(listOf("/usr/sbin/pkgutil", "/usr/bin/codesign", "/usr/bin/xattr"), commands.map { it.first() })
            val shellCmd = started.single()
            assertEquals("/bin/sh", shellCmd[0])
            assertTrue(File(shellCmd[1]).isFile)
            assertEquals("42424", shellCmd[2])
            assertEquals(currentApp.absolutePath, shellCmd[4])
            assertEquals(pkg.absolutePath, shellCmd[6])

            // 2. Non-writable bundle -> falls back cleanly to opening the .pkg without exiting app
            started.clear()
            commands.clear()
            appWritable = false
            val fallbackResult = platform.launchInstaller(pkg.absolutePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = false), fallbackResult)
            assertEquals(listOf(listOf("/usr/bin/open", pkg.absolutePath)), started)
            assertTrue(commands.isEmpty())

            // 3. Invalid signature -> fails safely without opening installer
            started.clear()
            appWritable = true
            codesignExit = 1
            val invalidResult = platform.launchInstaller(pkg.absolutePath)
            assertIs<UpdateInstallResult.Failed>(invalidResult)
            assertTrue(started.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun detectsCurrentMacAppBundleFromExecutableOrJavaHome() {
        val root = Files.createTempDirectory("noteelus-detect-app").toFile()
        try {
            val app = File(root, "Applications/Noteelus.app")
            File(app, "Contents/MacOS").mkdirs()
            File(app, "Contents/runtime/Contents/Home/bin").mkdirs()
            File(app, "Contents/Info.plist").writeText("plist")
            val exec = File(app, "Contents/MacOS/Noteelus").apply { writeText("") }
            val jhome = File(app, "Contents/runtime/Contents/Home")

            assertEquals(app.absolutePath, detectCurrentMacAppBundle(exec.absolutePath, null)?.absolutePath)
            assertEquals(app.absolutePath, detectCurrentMacAppBundle(null, jhome.absolutePath)?.absolutePath)
            assertNull(detectCurrentMacAppBundle("/usr/bin/java", "/Library/Java/JavaVirtualMachines/jdk/Contents/Home"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun linuxAppImageSilentUpdateReplacesInPlaceAndFallsBackWhenNotWritable() = runTest {
        val root = Files.createTempDirectory("noteelus-linux-update").toFile()
        try {
            val stagingDir = File(root, "staging").apply { mkdirs() }
            val downloaded = File(stagingDir, "Noteelus-1.0.254-linux-x86_64.AppImage").apply { writeText("new-appimage") }
            val target = File(root, "Applications/Noteelus.AppImage").apply {
                parentFile.mkdirs()
                writeText("old-appimage")
            }

            assertEquals(target.absolutePath, detectCurrentLinuxAppImage(target.absolutePath)?.absolutePath)
            assertNull(detectCurrentLinuxAppImage(File(root, "missing.AppImage").absolutePath))

            val started = mutableListOf<List<String>>()
            var writable = true
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }),
                osName = "Linux",
                osArch = "amd64",
                stagingDirProvider = { stagingDir },
                linuxAppImageProvider = { target },
                linuxAppImageWritableCheck = { writable },
                processStarter = { cmd ->
                    started += cmd
                    ProcessBuilder("sh", "-c", "exit 0").start()
                },
                currentPidProvider = { 4242L },
            )

            assertEquals(UpdatePlatformKey.LINUX_X64, platform.platformKey)
            assertTrue(platform.supportsSilentUpdate)

            // 1. Writable AppImage -> launches atomic replacement script and requests exit
            val silentResult = platform.launchInstaller(downloaded.absolutePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = true), silentResult)
            assertEquals(1, started.size)
            assertEquals("/bin/sh", started[0][0])
            val scriptText = File(started[0][1]).readText()
            assertTrue("mv \"\$NEW_FILE\" \"\$TARGET\"" in scriptText)
            assertTrue("nohup \"\$TARGET\"" in scriptText)
            assertEquals("4242", started[0][2])
            assertEquals(downloaded.absolutePath, started[0][3])
            assertEquals(target.absolutePath, started[0][4])

            // 2. Non-writable AppImage -> opens containing folder without exiting
            started.clear()
            writable = false
            val fallbackResult = platform.launchInstaller(downloaded.absolutePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = false), fallbackResult)
            assertEquals(listOf(listOf("xdg-open", stagingDir.absolutePath)), started)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun fetcherParsesLinuxAppImageFromGitHubReleaseFallback() = runTest {
        val ghJson = """
            {
              "tag_name": "v1.0.254",
              "published_at": "2026-12-19T10:00:00Z",
              "assets": [
                {
                  "name": "Noteelus-1.0.254-linux-x86_64.AppImage",
                  "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.254/Noteelus-1.0.254-linux-x86_64.AppImage",
                  "size": 123456789
                }
              ]
            }
        """.trimIndent()
        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("update.json")) {
                respond("not found", HttpStatusCode.NotFound)
            } else {
                respond(ghJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }
        val fetcher = KtorUpdateManifestFetcher(updateHttpClient(mockEngine))
        val result = fetcher.fetch()
        assertIs<UpdateFetchResult.Success>(result)
        val linuxAsset = result.manifest.assets[UpdatePlatformKey.LINUX_X64.key]
        assertNotNull(linuxAsset)
        assertEquals("Noteelus-1.0.254-linux-x86_64.AppImage", linuxAsset.name)
        assertEquals(123456789L, linuxAsset.size)
    }

    @Test
    fun fetcherParsesDeltasFromManifestAndGitHubReleaseFallback() = runTest {
        val deltaSha = "d".repeat(64)
        val fromSha = "c".repeat(64)
        val manifestJson = """
            {
              "schemaVersion": 1,
              "version": "1.0.267",
              "assets": {
                "android": {
                  "name": "Noteelus-1.0.267-android.apk",
                  "url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-1.0.267-android.apk",
                  "size": 17000000,
                  "sha256": "${"a".repeat(64)}",
                  "deltas": [
                    {
                      "fromVersion": "1.0.266",
                      "kind": "file",
                      "name": "Noteelus-delta-1.0.266-to-1.0.267-android.ndelta",
                      "url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.266-to-1.0.267-android.ndelta",
                      "size": 7500000,
                      "sha256": "$deltaSha",
                      "fromSha256": "$fromSha"
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val manifestEngine = MockEngine {
            respond(manifestJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val manifestResult = KtorUpdateManifestFetcher(updateHttpClient(manifestEngine)).fetch()
        assertIs<UpdateFetchResult.Success>(manifestResult)
        val androidDelta = manifestResult.manifest.assets["android"]?.deltas?.single()
        assertNotNull(androidDelta)
        assertEquals("1.0.266", androidDelta.fromVersion)
        assertEquals("file", androidDelta.kind)
        assertEquals(7_500_000L, androidDelta.size)
        assertEquals(deltaSha, androidDelta.sha256)
        assertEquals(fromSha, androidDelta.fromSha256)

        val ghJson = """
            {
              "tag_name": "v1.0.267",
              "published_at": "2026-12-22T10:00:00Z",
              "assets": [
                {
                  "name": "Noteelus-1.0.267-mac-apple-silicon.pkg",
                  "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-1.0.267-mac-apple-silicon.pkg",
                  "size": 150000000
                },
                {
                  "name": "Noteelus-delta-1.0.264-to-1.0.267-mac-apple-silicon.ndelta",
                  "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.264-to-1.0.267-mac-apple-silicon.ndelta",
                  "size": 25000000,
                  "digest": "sha256:$deltaSha"
                },
                {
                  "name": "Noteelus-delta-1.0.266-to-1.0.267-mac-apple-silicon.ndelta",
                  "browser_download_url": "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.266-to-1.0.267-mac-apple-silicon.ndelta",
                  "size": 18000000,
                  "digest": "sha256:$deltaSha"
                }
              ]
            }
        """.trimIndent()
        val ghEngine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("update.json")) {
                respond("not found", HttpStatusCode.NotFound)
            } else {
                respond(ghJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }
        val ghResult = KtorUpdateManifestFetcher(updateHttpClient(ghEngine)).fetch()
        assertIs<UpdateFetchResult.Success>(ghResult)
        val macDeltas = ghResult.manifest.assets["mac-apple-silicon"]?.deltas.orEmpty()
        assertEquals(listOf("1.0.266", "1.0.264"), macDeltas.map { it.fromVersion })
        assertEquals(listOf("tree", "tree"), macDeltas.map { it.kind })
    }

    @Test
    fun updaterUsesMatchingDeltaFallsBackOnErrorAndRespectsCancellation() = runTest(StandardTestDispatcher()) {
        val deltaUrl = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/Noteelus-delta-1.0.70-to-1.0.71-mac-apple-silicon.ndelta"
        val manifest = UpdateManifest(
            version = "1.0.71",
            assets = mapOf(
                UpdatePlatformKey.MAC_APPLE_SILICON.key to UpdateAsset(
                    name = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                    url = validPkgUrl,
                    size = 1000L,
                    sha256 = "0".repeat(64),
                    deltas = listOf(
                        UpdateDelta(
                            fromVersion = "1.0.70",
                            kind = "tree",
                            name = "Noteelus-delta-1.0.70-to-1.0.71-mac-apple-silicon.ndelta",
                            url = deltaUrl,
                            size = 200L,
                            sha256 = "1".repeat(64),
                        ),
                    ),
                ),
            ),
        )
        val platform = FakeUpdatePlatform()
        val updater = makeUpdater(
            currentVersion = "1.0.70",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        // 1. Delta succeeds -> full installer is never called
        val updater1 = makeUpdater(
            currentVersion = "1.0.70",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        platform.nextDelta = UpdateDownloadResult.Success("/tmp/staged-app")
        updater1.checkNow()
        advanceUntilIdle()
        updater1.downloadAndInstall()
        advanceUntilIdle()
        assertEquals(1, platform.deltaCalls)
        assertEquals(0, platform.fullCalls)
        assertEquals("/tmp/staged-app", assertIs<AppUpdateState.ReadyToInstall>(updater1.state.value).localFilePath)

        // 2. Delta returns IntegrityMismatch -> falls back to full installer transparently
        val updater2 = makeUpdater(
            currentVersion = "1.0.70",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        platform.nextDelta = UpdateDownloadResult.IntegrityMismatch
        platform.nextDownload = UpdateDownloadResult.Success("/tmp/full.pkg")
        updater2.checkNow()
        advanceUntilIdle()
        updater2.downloadAndInstall()
        advanceUntilIdle()
        assertEquals(2, platform.deltaCalls)
        assertEquals(1, platform.fullCalls)
        assertEquals("/tmp/full.pkg", assertIs<AppUpdateState.ReadyToInstall>(updater2.state.value).localFilePath)

        // 3. Delta cancelled by user -> does NOT fall back to full download
        val updater3 = makeUpdater(
            currentVersion = "1.0.70",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        platform.nextDelta = UpdateDownloadResult.Cancelled
        updater3.checkNow()
        advanceUntilIdle()
        updater3.downloadAndInstall()
        advanceUntilIdle()
        assertEquals(3, platform.deltaCalls)
        assertEquals(1, platform.fullCalls)
        assertIs<AppUpdateState.Available>(updater3.state.value)

        // 4. Installed version not covered by depth-3 deltas -> goes straight to full installer
        val olderUpdater = makeUpdater(
            currentVersion = "1.0.65",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        olderUpdater.checkNow()
        advanceUntilIdle()
        olderUpdater.downloadAndInstall()
        advanceUntilIdle()
        assertEquals(3, platform.deltaCalls)
        assertEquals(2, platform.fullCalls)
    }

    @Test
    fun desktopLinuxFileDeltaChecksBaselineShaAndPatchesAppImage() = runTest {
        val root = Files.createTempDirectory("noteelus-linux-delta").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val oldBytes = "LINUX-APPIMAGE-BASE-".repeat(100).encodeToByteArray()
            val newBytes = "LINUX-APPIMAGE-BASE-".repeat(90).encodeToByteArray() + "NEW-VER".encodeToByteArray()
            val oldSha = MessageDigest.getInstance("SHA-256").digest(oldBytes).joinToString("") { "%02x".format(it) }
            val newSha = MessageDigest.getInstance("SHA-256").digest(newBytes).joinToString("") { "%02x".format(it) }
            val patchBytes = makeNbd1Bytes(oldBytes, newBytes)
            val patchSha = MessageDigest.getInstance("SHA-256").digest(patchBytes).joinToString("") { "%02x".format(it) }

            val baseAppImage = File(root, "Noteelus.AppImage").apply { writeBytes(oldBytes) }
            var httpCalls = 0
            val engine = MockEngine {
                httpCalls++
                respond(patchBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, patchBytes.size.toString()))
            }
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(engine),
                osName = "Linux",
                osArch = "amd64",
                stagingDirProvider = { staging },
                linuxAppImageProvider = { baseAppImage },
            )
            val asset = UpdateAsset(
                name = "Noteelus-1.0.267-linux-x86_64.AppImage",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-1.0.267-linux-x86_64.AppImage",
                size = newBytes.size.toLong(),
                sha256 = newSha,
            )

            // Mismatched fromSha256 skips HTTP download and returns null for full fallback
            val wrongBaseDelta = UpdateDelta(
                fromVersion = "1.0.266",
                kind = "file",
                name = "Noteelus-delta-1.0.266-to-1.0.267-linux-x64.ndelta",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.266-to-1.0.267-linux-x64.ndelta",
                size = patchBytes.size.toLong(),
                sha256 = patchSha,
                fromSha256 = "e".repeat(64),
            )
            assertNull(platform.downloadDeltaToStaging(asset, wrongBaseDelta, "1.0.267") { _, _ -> })
            assertEquals(0, httpCalls)

            // Matching fromSha256 downloads patch and reconstructs exact AppImage
            val goodDelta = wrongBaseDelta.copy(fromSha256 = oldSha)
            val ok = platform.downloadDeltaToStaging(asset, goodDelta, "1.0.267") { _, _ -> }
            val success = assertIs<UpdateDownloadResult.Success>(ok)
            assertEquals(newBytes.toList(), File(success.filePath).readBytes().toList())
            assertEquals(1, httpCalls)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun desktopMacAndWindowsTreeDeltaStageReuseCacheAndLaunch() = runTest {
        val root = Files.createTempDirectory("noteelus-tree-delta").toFile()
        try {
            // --- macOS ---
            val macStaging = File(root, "mac-staging").apply { mkdirs() }
            val macApp = File(root, "Applications/Noteelus.app").apply {
                File(this, "Contents").mkdirs()
                File(this, "Contents/Info.plist").writeText("old-plist")
            }
            val newPlistBytes = "new-plist".encodeToByteArray()
            val macDeltaBytes = makeSingleAddNtd1Bytes("Contents/Info.plist", newPlistBytes, "mac-apple-silicon")
            val macDeltaSha = shaHex(macDeltaBytes)
            var macHttp = 0
            var codesignExit = 0
            val macStarted = mutableListOf<List<String>>()
            val macCodesignPaths = mutableListOf<String>()
            val macPlatform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine {
                    macHttp++
                    respond(macDeltaBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, macDeltaBytes.size.toString()))
                }),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { macStaging },
                macAppBundleProvider = { macApp },
                macAppWritableCheck = { true },
                commandRunner = { cmd ->
                    if (cmd.firstOrNull()?.substringAfterLast('/') == "codesign") {
                        macCodesignPaths += cmd.last()
                        codesignExit
                    } else 0
                },
                processStarter = { cmd -> macStarted += cmd; ProcessBuilder("true").start() },
                currentPidProvider = { 5151L },
            )
            val macAsset = UpdateAsset(
                name = "Noteelus-1.0.267-mac-apple-silicon.pkg",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-1.0.267-mac-apple-silicon.pkg",
            )
            val macDelta = UpdateDelta(
                fromVersion = "1.0.266",
                kind = "tree",
                name = "Noteelus-delta-1.0.266-to-1.0.267-mac-apple-silicon.ndelta",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.266-to-1.0.267-mac-apple-silicon.ndelta",
                size = macDeltaBytes.size.toLong(),
                sha256 = macDeltaSha,
            )
            val macStaged = assertIs<UpdateDownloadResult.Success>(
                macPlatform.downloadDeltaToStaging(macAsset, macDelta, "1.0.267") { _, _ -> }
            )
            assertTrue(macStaged.filePath.endsWith("${File.separator}Noteelus.app"))
            assertTrue(macCodesignPaths.single().endsWith("${File.separator}Noteelus.app"))
            assertEquals("new-plist", File(macStaged.filePath, "Contents/Info.plist").readText())
            assertEquals(1, macHttp)

            // Reusing cache avoids second HTTP call
            val macCached = assertIs<UpdateDownloadResult.Success>(
                macPlatform.downloadDeltaToStaging(macAsset, macDelta, "1.0.267") { _, _ -> }
            )
            assertEquals(macStaged.filePath, macCached.filePath)
            assertEquals(1, macHttp)

            // Launch staged .app directory runs apply-update.sh and cleans parent container + ready marker
            val macLaunch = macPlatform.launchInstaller(macStaged.filePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = true), macLaunch)
            val macCmd = macStarted.single()
            assertEquals("/bin/sh", macCmd[0])
            assertEquals(macStaged.filePath, macCmd[3])
            assertEquals(File(macStaged.filePath).parentFile.absolutePath, macCmd[7])
            assertTrue(macCmd[8].endsWith(".ready"))

            // Failed codesign rejects delta cleanly
            codesignExit = 1
            val macStaging2 = File(root, "mac-staging-2").apply { mkdirs() }
            val macPlatformBadSig = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine {
                    respond(macDeltaBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, macDeltaBytes.size.toString()))
                }),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { macStaging2 },
                macAppBundleProvider = { macApp },
                macAppWritableCheck = { true },
                commandRunner = { cmd -> if (cmd.firstOrNull()?.substringAfterLast('/') == "codesign") 1 else 0 },
            )
            assertEquals(
                UpdateDownloadResult.IntegrityMismatch,
                macPlatformBadSig.downloadDeltaToStaging(macAsset, macDelta, "1.0.267") { _, _ -> },
            )

            // --- Windows ---
            val winStaging = File(root, "win-staging").apply { mkdirs() }
            val winDir = File(root, "WinApp").apply {
                File(this, "app").mkdirs()
                File(this, "runtime/bin").mkdirs()
                File(this, "Noteelus.exe").writeText("old-exe")
                File(this, "app/Noteelus.cfg").writeText("java-options=-Djpackage.app-version=1.0.266\n")
                File(this, "runtime/bin/java.exe").writeText("java")
            }
            val newExe = "new-exe".encodeToByteArray()
            val newCfg = "java-options=-Djpackage.app-version=1.0.267\n".encodeToByteArray()
            val winDeltaBytes = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zos ->
                    val mf = """
                        {"format":"NTD1","entries":[
                          {"path":"Noteelus.exe","op":"add","sha256":"${shaHex(newExe)}","dataEntry":"files/0"},
                          {"path":"app/Noteelus.cfg","op":"add","sha256":"${shaHex(newCfg)}","dataEntry":"files/1"}
                        ]}
                    """.trimIndent()
                    zos.putNextEntry(ZipEntry("manifest.json")); zos.write(mf.toByteArray()); zos.closeEntry()
                    zos.putNextEntry(ZipEntry("files/0")); zos.write(newExe); zos.closeEntry()
                    zos.putNextEntry(ZipEntry("files/1")); zos.write(newCfg); zos.closeEntry()
                }
            }.toByteArray()
            val winStarted = mutableListOf<List<String>>()
            val winPlatform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine {
                    respond(winDeltaBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, winDeltaBytes.size.toString()))
                }),
                osName = "Windows 11",
                osArch = "amd64",
                stagingDirProvider = { winStaging },
                windowsAppDirProvider = { winDir },
                windowsAppWritableCheck = { true },
                processStarter = { cmd -> winStarted += cmd; ProcessBuilder("true").start() },
                currentPidProvider = { 6262L },
            )
            val winAsset = UpdateAsset(
                name = "Noteelus-1.0.267-windows.exe",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-1.0.267-windows.exe",
            )
            val winDelta = UpdateDelta(
                fromVersion = "1.0.266",
                kind = "tree",
                name = "Noteelus-delta-1.0.266-to-1.0.267-windows.ndelta",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.267/Noteelus-delta-1.0.266-to-1.0.267-windows.ndelta",
                size = winDeltaBytes.size.toLong(),
                sha256 = shaHex(winDeltaBytes),
            )
            val winStaged = assertIs<UpdateDownloadResult.Success>(
                winPlatform.downloadDeltaToStaging(winAsset, winDelta, "1.0.267") { _, _ -> }
            )
            val winLaunch = winPlatform.launchInstaller(winStaged.filePath)
            assertEquals(UpdateInstallResult.Launched(shouldExitApp = true), winLaunch)
            val cmd = winStarted.single()
            assertTrue(cmd[0].endsWith("\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"), "Unexpected powershell path: ${cmd[0]}")
            assertTrue(cmd.contains("1.0.267"))
            assertTrue(File(cmd[cmd.indexOf("-File") + 1]).isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun foregroundDownloadPromotesInFlightDeltaPreDownloadWithoutRestarting() = runTest(StandardTestDispatcher()) {
        val deltaUrl = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.71/Noteelus-delta-1.0.70-to-1.0.71-mac-apple-silicon.ndelta"
        val manifest = UpdateManifest(
            version = "1.0.71",
            assets = mapOf(
                UpdatePlatformKey.MAC_APPLE_SILICON.key to UpdateAsset(
                    name = "Noteelus-1.0.71-mac-apple-silicon.pkg",
                    url = validPkgUrl,
                    size = 1000L,
                    sha256 = "0".repeat(64),
                    deltas = listOf(
                        UpdateDelta(
                            fromVersion = "1.0.70",
                            kind = "tree",
                            name = "Noteelus-delta-1.0.70-to-1.0.71-mac-apple-silicon.ndelta",
                            url = deltaUrl,
                            size = 200L,
                            sha256 = "1".repeat(64),
                        ),
                    ),
                ),
            ),
        )
        val deltaStarted = CompletableDeferred<Unit>()
        val deltaRelease = CompletableDeferred<UpdateDownloadResult>()
        var deltaCalls = 0
        var fullCalls = 0
        val launchedPaths = mutableListOf<String>()
        val platform = object : AppUpdatePlatform {
            override val platformKey = UpdatePlatformKey.MAC_APPLE_SILICON
            override val supportsInAppInstall = true
            override val supportsSilentUpdate = true

            override suspend fun downloadToStaging(
                url: String,
                fileName: String,
                expectedSize: Long?,
                expectedSha256: String?,
                onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
            ): UpdateDownloadResult {
                fullCalls++
                return UpdateDownloadResult.Success("/tmp/full.pkg")
            }

            override suspend fun downloadDeltaToStaging(
                asset: UpdateAsset,
                delta: UpdateDelta,
                targetVersion: String,
                onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
            ): UpdateDownloadResult? {
                deltaCalls++
                onProgress(100L, delta.size)
                deltaStarted.complete(Unit)
                return deltaRelease.await()
            }

            override suspend fun launchInstaller(filePath: String): UpdateInstallResult {
                launchedPaths += filePath
                return UpdateInstallResult.Launched(shouldExitApp = true)
            }
        }
        val updater = makeUpdater(
            currentVersion = "1.0.70",
            fetcher = UpdateManifestFetcher { UpdateFetchResult.Success(manifest) },
            platform = platform,
        )
        updater.checkNow()
        testScheduler.runCurrent()
        assertTrue(deltaStarted.isCompleted)
        assertEquals(1, deltaCalls)

        // User clicks Download & install while the background delta is still running
        updater.downloadAndInstall()
        val downloading = assertIs<AppUpdateState.Downloading>(updater.state.value)
        assertEquals(100L, downloading.downloadedBytes)
        assertEquals(200L, downloading.totalBytes)

        // Releasing the original delta completes and launches without starting a second delta or full download
        deltaRelease.complete(UpdateDownloadResult.Success("/tmp/staged-app"))
        advanceUntilIdle()
        assertEquals(1, deltaCalls)
        assertEquals(0, fullCalls)
        assertEquals(listOf("/tmp/staged-app"), launchedPaths)
        assertIs<AppUpdateState.ReadyToInstall>(updater.state.value)
    }

    @Test
    fun overlappingDesktopDeltaAttemptsDoNotDeleteActiveTempFilesAndCodesignCancelReturnsCancelled() = runTest {
        val root = Files.createTempDirectory("noteelus-delta-race").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val macApp = File(root, "Applications/Noteelus.app").apply {
                File(this, "Contents").mkdirs()
                File(this, "Contents/Info.plist").writeText("old-plist")
            }
            val newPlistBytes = "new-plist".encodeToByteArray()
            val macDeltaBytes = makeSingleAddNtd1Bytes("Contents/Info.plist", newPlistBytes, "mac-apple-silicon")
            val macDeltaSha = shaHex(macDeltaBytes)
            val macAsset = UpdateAsset(
                name = "Noteelus-1.0.270-mac-apple-silicon.pkg",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.270/Noteelus-1.0.270-mac-apple-silicon.pkg",
            )
            val macDelta = UpdateDelta(
                fromVersion = "1.0.269",
                kind = "tree",
                name = "Noteelus-delta-1.0.269-to-1.0.270-mac-apple-silicon.ndelta",
                url = "https://github.com/Noteelus/noteelus.github.io/releases/download/v1.0.270/Noteelus-delta-1.0.269-to-1.0.270-mac-apple-silicon.ndelta",
                size = macDeltaBytes.size.toLong(),
                sha256 = macDeltaSha,
            )

            // 1. Overlapping attempts serialize via stagingMutex and isolate temp filenames
            val firstStarted = CompletableDeferred<Unit>()
            val allowFirstCancel = CompletableDeferred<Unit>()
            var reqCount = 0
            val engine = MockEngine {
                val n = ++reqCount
                if (n == 1) {
                    firstStarted.complete(Unit)
                    allowFirstCancel.await()
                }
                respond(macDeltaBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, macDeltaBytes.size.toString()))
            }
            val warnings = mutableListOf<String>()
            val platform = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(engine),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { staging },
                macAppBundleProvider = { macApp },
                macAppWritableCheck = { true },
                commandRunner = { 0 },
                logWarning = { warnings += it },
            )
            val job1 = launch { platform.downloadDeltaToStaging(macAsset, macDelta, "1.0.270") { _, _ -> } }
            firstStarted.await()
            val job2 = async { platform.downloadDeltaToStaging(macAsset, macDelta, "1.0.270") { _, _ -> } }
            job1.cancel()
            allowFirstCancel.complete(Unit)
            job1.join()
            val res2 = assertIs<UpdateDownloadResult.Success>(job2.await())
            assertTrue(File(res2.filePath, "Contents/Info.plist").isFile)
            assertTrue(warnings.isEmpty(), "Unexpected delta fallback warnings: $warnings")
            assertFalse(File(staging, "last-delta-fallback.txt").exists())

            // 2. Cancellation during macOS codesign returns Cancelled (not IntegrityMismatch / full fallback)
            val staging2 = File(root, "staging2").apply { mkdirs() }
            val warnings2 = mutableListOf<String>()
            var cancelJobRef: Job? = null
            val platform2 = DesktopAppUpdatePlatform(
                downloadClient = updateDownloadHttpClient(MockEngine {
                    respond(macDeltaBytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, macDeltaBytes.size.toString()))
                }),
                osName = "Mac OS X",
                osArch = "aarch64",
                stagingDirProvider = { staging2 },
                macAppBundleProvider = { macApp },
                macAppWritableCheck = { true },
                commandRunner = { cmd ->
                    if (cmd.firstOrNull()?.substringAfterLast('/') == "codesign") {
                        cancelJobRef?.cancel()
                    }
                    0
                },
                logWarning = { warnings2 += it },
            )
            var resAfterCancel: UpdateDownloadResult? = null
            var threwCancel = false
            val cancelJob = launch {
                try {
                    resAfterCancel = platform2.downloadDeltaToStaging(macAsset, macDelta, "1.0.270") { _, _ -> }
                } catch (_: CancellationException) {
                    threwCancel = true
                }
            }
            cancelJobRef = cancelJob
            cancelJob.join()
            assertTrue(
                threwCancel || resAfterCancel == UpdateDownloadResult.Cancelled,
                "Expected Cancelled or CancellationException, got threwCancel=$threwCancel res=$resAfterCancel",
            )
            assertTrue(warnings2.isEmpty())
            assertFalse(File(staging2, "last-delta-fallback.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun shaHex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun makeNbd1Bytes(oldBytes: ByteArray, newBytes: ByteArray): ByteArray =
        ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { gz ->
                DataOutputStream(gz).use { dos ->
                    dos.write("NBD1".toByteArray(Charsets.US_ASCII))
                    dos.writeLong(oldBytes.size.toLong())
                    dos.write(MessageDigest.getInstance("SHA-256").digest(oldBytes))
                    dos.writeLong(newBytes.size.toLong())
                    dos.write(MessageDigest.getInstance("SHA-256").digest(newBytes))
                    dos.writeByte(2); dos.writeInt(newBytes.size); dos.write(newBytes)
                    dos.writeByte(0)
                }
            }
        }.toByteArray()

    private fun makeSingleAddNtd1Bytes(path: String, bytes: ByteArray, platform: String): ByteArray =
        ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                val mf = """{"format":"NTD1","platform":"$platform","entries":[{"path":"$path","op":"add","sha256":"${shaHex(bytes)}","dataEntry":"files/0","mode":420}]}"""
                zos.putNextEntry(ZipEntry("manifest.json")); zos.write(mf.toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/0")); zos.write(bytes); zos.closeEntry()
            }
        }.toByteArray()

    private class FakeUpdatePlatform(
        private val silentSupported: Boolean = false,
    ) : AppUpdatePlatform {
        override val platformKey: UpdatePlatformKey = UpdatePlatformKey.MAC_APPLE_SILICON
        override val supportsInAppInstall: Boolean = true
        override val supportsSilentUpdate: Boolean = silentSupported
        var nextDownload: UpdateDownloadResult = UpdateDownloadResult.Success("/tmp/update.pkg")
        var nextDelta: UpdateDownloadResult? = null
        var nextInstall: UpdateInstallResult = UpdateInstallResult.Launched(shouldExitApp = silentSupported)
        var fullCalls: Int = 0
        var deltaCalls: Int = 0

        override suspend fun downloadToStaging(
            url: String,
            fileName: String,
            expectedSize: Long?,
            expectedSha256: String?,
            onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        ): UpdateDownloadResult {
            fullCalls++
            onProgress(512L, 1024L)
            onProgress(1024L, 1024L)
            return nextDownload
        }

        override suspend fun downloadDeltaToStaging(
            asset: UpdateAsset,
            delta: UpdateDelta,
            targetVersion: String,
            onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        ): UpdateDownloadResult? {
            deltaCalls++
            onProgress(100L, delta.size)
            return nextDelta
        }

        override suspend fun launchInstaller(filePath: String): UpdateInstallResult = nextInstall
    }

    @Test
    fun betaChannelDefaultsToStableAndPersistsToggle() = runTest {
        val settings = InMemoryDeviceSettings()
        val fetchedChannels = mutableListOf<UpdateChannel>()
        val stableManifest = validManifest(version = "1.0.70")
        val betaManifest = validManifest(version = "1.0.75").copy(channel = "beta")
        val fetcher = object : UpdateManifestFetcher {
            override suspend fun fetch(): UpdateFetchResult = fetch(UpdateChannel.Stable)
            override suspend fun fetch(channel: UpdateChannel): UpdateFetchResult {
                fetchedChannels += channel
                return UpdateFetchResult.Success(if (channel == UpdateChannel.Beta) betaManifest else stableManifest)
            }
        }
        val updater = makeUpdater(currentVersion = "1.0.70", fetcher = fetcher, settings = settings)
        assertFalse(updater.betaChannelEnabled.value)

        updater.checkNow()
        advanceUntilIdle()
        assertEquals(listOf(UpdateChannel.Stable), fetchedChannels)
        assertIs<AppUpdateState.UpToDate>(updater.state.value)

        updater.setBetaChannelEnabled(true)
        advanceUntilIdle()
        assertTrue(updater.betaChannelEnabled.value)
        assertEquals(true, settings.boolean("update.betaChannel"))
        assertEquals(listOf(UpdateChannel.Stable, UpdateChannel.Beta), fetchedChannels)
        val available = assertIs<AppUpdateState.Available>(updater.state.value)
        assertEquals("1.0.75", available.update.version)
        assertTrue(available.update.isBeta)

        updater.setBetaChannelEnabled(false)
        advanceUntilIdle()
        assertFalse(updater.betaChannelEnabled.value)
        assertEquals(false, settings.boolean("update.betaChannel"))
        assertEquals(listOf(UpdateChannel.Stable, UpdateChannel.Beta, UpdateChannel.Stable), fetchedChannels)
        assertIs<AppUpdateState.UpToDate>(updater.state.value)
    }

    @Test
    fun ktorFetcherUsesBetaManifestAndFallsBackToGitHubPrereleases() = runTest {
        val betaManifestJson = """
            {
              "schemaVersion": 1,
              "version": "1.0.80",
              "channel": "beta",
              "publishedAt": "2026-12-26",
              "assets": {}
            }
        """.trimIndent()
        val primaryEngine = MockEngine { req ->
            if (req.url.encodedPath.endsWith("update-beta.json")) {
                respond(betaManifestJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("missing", HttpStatusCode.NotFound)
            }
        }
        val primaryResult = KtorUpdateManifestFetcher(updateHttpClient(primaryEngine)).fetch(UpdateChannel.Beta)
        val primarySuccess = assertIs<UpdateFetchResult.Success>(primaryResult)
        assertEquals("1.0.80", primarySuccess.manifest.version)
        assertTrue(primarySuccess.manifest.isBeta)

        val releasesListJson = """
            [
              {"tag_name": "v1.0.82", "draft": true, "prerelease": true, "assets": []},
              {"tag_name": "v1.0.81", "draft": false, "prerelease": true, "published_at": "2026-12-26T10:00:00Z", "assets": []},
              {"tag_name": "v1.0.79", "draft": false, "prerelease": false, "published_at": "2026-12-24T10:00:00Z", "assets": []}
            ]
        """.trimIndent()
        val fallbackEngine = MockEngine { req ->
            if (req.url.encodedPath.endsWith("releases")) {
                respond(releasesListJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("not found", HttpStatusCode.NotFound)
            }
        }
        val fallbackResult = KtorUpdateManifestFetcher(updateHttpClient(fallbackEngine)).fetch(UpdateChannel.Beta)
        val fallbackSuccess = assertIs<UpdateFetchResult.Success>(fallbackResult)
        assertEquals("1.0.81", fallbackSuccess.manifest.version)
        assertTrue(fallbackSuccess.manifest.isBeta)
    }
}
