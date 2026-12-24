package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.core.common.appDataDirectory
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

fun detectDesktopUpdatePlatform(
    osName: String = System.getProperty("os.name").orEmpty(),
    osArch: String = System.getProperty("os.arch").orEmpty(),
): UpdatePlatformKey {
    val name = osName.lowercase()
    val arch = osArch.lowercase()
    return when {
        "mac" in name -> when {
            "aarch64" in arch || "arm64" in arch -> UpdatePlatformKey.MAC_APPLE_SILICON
            "x86_64" in arch || "amd64" in arch || "x64" in arch -> UpdatePlatformKey.MAC_INTEL
            else -> UpdatePlatformKey.UNSUPPORTED
        }
        "win" in name -> UpdatePlatformKey.WINDOWS
        "linux" in name -> when {
            "x86_64" in arch || "amd64" in arch || "x64" in arch -> UpdatePlatformKey.LINUX_X64
            else -> UpdatePlatformKey.UNSUPPORTED
        }
        else -> UpdatePlatformKey.UNSUPPORTED
    }
}

fun isRunningInSnap(
    snapEnv: String? = System.getenv("SNAP"),
    snapNameEnv: String? = System.getenv("SNAP_NAME"),
): Boolean = !snapEnv.isNullOrBlank() || !snapNameEnv.isNullOrBlank()

class DesktopAppUpdatePlatform(
    private val downloadClient: HttpClient,
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val osArch: String = System.getProperty("os.arch").orEmpty(),
    private val stagingDirProvider: () -> File = { File(appDataDirectory(), "updates") },
    private val macAppBundleProvider: () -> File? = { detectCurrentMacAppBundle() },
    private val macAppWritableCheck: (File) -> Boolean = { canSilentlyReplaceMacApp(it) },
    private val windowsAppDirProvider: () -> File? = { detectCurrentWindowsAppDir() },
    private val windowsAppWritableCheck: (File) -> Boolean = { canSilentlyReplaceWindowsApp(it) },
    private val linuxAppImageProvider: () -> File? = { detectCurrentLinuxAppImage() },
    private val linuxAppImageWritableCheck: (File) -> Boolean = { canSilentlyReplaceLinuxAppImage(it) },
    private val processStarter: (List<String>) -> Process = { cmd ->
        ProcessBuilder(cmd)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
    },
    private val commandRunner: (List<String>) -> Int = { cmd ->
        ProcessBuilder(cmd)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor()
    },
    private val currentPidProvider: () -> Long = { ProcessHandle.current().pid() },
    private val logWarning: (String) -> Unit = { System.err.println(it) },
    private val snapManaged: Boolean = isRunningInSnap(),
) : AppUpdatePlatform {

    private val stagingMutex = Mutex()

    override val platformKey: UpdatePlatformKey = detectDesktopUpdatePlatform(osName, osArch)
    override val supportsInAppInstall: Boolean = platformKey != UpdatePlatformKey.UNSUPPORTED && !snapManaged
    override val supportsSilentUpdate: Boolean = platformKey != UpdatePlatformKey.UNSUPPORTED && !snapManaged

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        stagingMutex.withLock {
            val safeName = sanitizeUpdateFileName(fileName, ALLOWED_EXTENSIONS)
                ?: return@withLock UpdateDownloadResult.Failed("Unsupported installer file name")
            val dir = stagingDirProvider()
            cleanStagingDir(dir, keepName = safeName)
            val attemptId = UUID.randomUUID().toString().substring(0, 8)
            val partFile = File(dir, "$safeName.$attemptId.part")
            val destFile = File(dir, safeName)

            findCachedVerifiedFile(destFile, expectedSha256)?.let { cached ->
                val len = cached.length()
                onProgress(len, len)
                return@withLock UpdateDownloadResult.Success(cached.absolutePath)
            }

            try {
                downloadFileVerified(
                    url = url,
                    partFile = partFile,
                    destFile = destFile,
                    expectedSize = expectedSize,
                    expectedSha256 = expectedSha256,
                    onProgress = onProgress,
                )
            } finally {
                partFile.delete()
            }
        }
    }

    override suspend fun downloadDeltaToStaging(
        asset: UpdateAsset,
        delta: UpdateDelta,
        targetVersion: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult? = withContext(Dispatchers.IO) {
        stagingMutex.withLock {
            if (snapManaged) return@withLock null
            val safeDeltaName = sanitizeUpdateFileName(delta.name, DELTA_EXTENSIONS) ?: return@withLock null
            val safeFullName = sanitizeUpdateFileName(asset.name, ALLOWED_EXTENSIONS) ?: return@withLock null
            val deltaSha = delta.sha256?.trim()?.takeIf { isValidSha256(it) } ?: return@withLock null
            val dir = stagingDirProvider()
            runCatching { dir.mkdirs() }
            val attemptId = UUID.randomUUID().toString().substring(0, 8)

            when {
                platformKey == UpdatePlatformKey.LINUX_X64 && delta.kind == "file" -> {
                    val destFile = File(dir, safeFullName)
                    findCachedVerifiedFile(destFile, asset.sha256)?.let { cached ->
                        val len = cached.length()
                        onProgress(len, len)
                        return@withLock UpdateDownloadResult.Success(cached.absolutePath)
                    }
                    val baseAppImage = linuxAppImageProvider()?.takeIf { it.isFile && it.canRead() } ?: return@withLock null
                    if (!delta.fromSha256.isNullOrBlank()) {
                        val currentSha = runCatching { sha256Hex(baseAppImage) }.getOrNull() ?: return@withLock null
                        if (!currentSha.equals(delta.fromSha256.trim(), ignoreCase = true)) {
                            recordDeltaFallback(dir, "linux baseline sha256 mismatch for ${delta.name}")
                            return@withLock null
                        }
                    }
                    val deltaFile = File(dir, "$safeDeltaName.$attemptId.dl")
                    val deltaPartFile = File(dir, "$safeDeltaName.$attemptId.part")
                    val fullPartFile = File(dir, "$safeFullName.$attemptId.part")
                    cleanStagingDir(dir, keepName = safeFullName)
                    try {
                        val dl = downloadFileVerified(
                            url = delta.url,
                            partFile = deltaPartFile,
                            destFile = deltaFile,
                            expectedSize = delta.size,
                            expectedSha256 = deltaSha,
                            onProgress = onProgress,
                        )
                        if (dl !is UpdateDownloadResult.Success) {
                            if (dl !is UpdateDownloadResult.Cancelled) {
                                recordDeltaFallback(dir, "delta download failed for ${delta.name}: $dl")
                            }
                            return@withLock dl
                        }
                        val job = currentCoroutineContext()[Job]
                        val isCancelled = { job?.isActive == false }
                        var failureReason: String? = null
                        val patched = applyNbd1Patch(
                            oldFile = baseAppImage,
                            patchFile = deltaFile,
                            outFile = fullPartFile,
                            expectedOutputSha256 = asset.sha256,
                            isCancelled = isCancelled,
                            onFailure = { failureReason = it },
                        )
                        if (isCancelled()) {
                            fullPartFile.delete()
                            return@withLock UpdateDownloadResult.Cancelled
                        }
                        if (!patched) {
                            fullPartFile.delete()
                            recordDeltaFallback(dir, "linux patch failed for ${delta.name}: ${failureReason ?: "unknown"}")
                            return@withLock UpdateDownloadResult.IntegrityMismatch
                        }
                        moveReplacing(fullPartFile, destFile)
                        clearDeltaFallback(dir)
                        UpdateDownloadResult.Success(destFile.absolutePath)
                    } finally {
                        deltaPartFile.delete()
                        deltaFile.delete()
                        fullPartFile.delete()
                    }
                }
                (platformKey == UpdatePlatformKey.MAC_APPLE_SILICON || platformKey == UpdatePlatformKey.MAC_INTEL) && delta.kind == "tree" -> {
                    val targetApp = macAppBundleProvider()?.takeIf { macAppWritableCheck(it) } ?: return@withLock null
                    downloadAndApplyTreeDelta(
                        dir = dir,
                        baseDir = targetApp,
                        delta = delta,
                        safeDeltaName = safeDeltaName,
                        deltaSha = deltaSha,
                        targetVersion = targetVersion,
                        attemptId = attemptId,
                        isMac = true,
                        onProgress = onProgress,
                    )
                }
                platformKey == UpdatePlatformKey.WINDOWS && delta.kind == "tree" -> {
                    val targetDir = windowsAppDirProvider()?.takeIf { windowsAppWritableCheck(it) } ?: return@withLock null
                    downloadAndApplyTreeDelta(
                        dir = dir,
                        baseDir = targetDir,
                        delta = delta,
                        safeDeltaName = safeDeltaName,
                        deltaSha = deltaSha,
                        targetVersion = targetVersion,
                        attemptId = attemptId,
                        isMac = false,
                        onProgress = onProgress,
                    )
                }
                else -> null
            }
        }
    }

    private suspend fun downloadAndApplyTreeDelta(
        dir: File,
        baseDir: File,
        delta: UpdateDelta,
        safeDeltaName: String,
        deltaSha: String,
        targetVersion: String,
        attemptId: String,
        isMac: Boolean,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult? {
        val safeVer = targetVersion.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val appDirName = if (isMac) "Noteelus.app" else "Noteelus"
        val stagedContainer = File(dir, "delta-app-$safeVer")
        val stagedAppRoot = File(stagedContainer, appDirName)
        val readyMarker = File(dir, "delta-app-$safeVer.ready")
        val stagedPartContainer = File(dir, "delta-app-$safeVer.$attemptId.part")
        val stagedPartAppRoot = File(stagedPartContainer, appDirName)
        val deltaFile = File(dir, "$safeDeltaName.$attemptId.dl")
        val deltaPartFile = File(dir, "$safeDeltaName.$attemptId.part")

        if (isValidStagedTreeDir(stagedAppRoot, isMac) && readyMarker.isFile) {
            val recordedSha = runCatching { readyMarker.readText().trim() }.getOrNull()
            if (recordedSha != null && recordedSha.equals(deltaSha, ignoreCase = true)) {
                val sz = delta.size ?: 0L
                onProgress(sz, sz)
                return UpdateDownloadResult.Success(stagedAppRoot.absolutePath)
            }
        }

        cleanStagingDir(dir)

        try {
            val dl = downloadFileVerified(
                url = delta.url,
                partFile = deltaPartFile,
                destFile = deltaFile,
                expectedSize = delta.size,
                expectedSha256 = deltaSha,
                onProgress = onProgress,
            )
            if (dl !is UpdateDownloadResult.Success) {
                if (dl !is UpdateDownloadResult.Cancelled) {
                    recordDeltaFallback(dir, "delta download failed for ${delta.name}: $dl")
                }
                return dl
            }

            val job = currentCoroutineContext()[Job]
            val isCancelled = { job?.isActive == false }
            var failureReason: String? = null
            val patched = applyNtd1TreePatch(
                oldRootDir = baseDir,
                deltaZipFile = deltaFile,
                outRootDir = stagedPartAppRoot,
                applyPosixPermissions = isMac,
                isCancelled = isCancelled,
                onFailure = { failureReason = it },
            )
            if (isCancelled()) {
                stagedPartContainer.deleteRecursively()
                return UpdateDownloadResult.Cancelled
            }
            if (!patched || !isValidStagedTreeDir(stagedPartAppRoot, isMac)) {
                stagedPartContainer.deleteRecursively()
                recordDeltaFallback(dir, "tree patch failed for ${delta.name}: ${failureReason ?: "invalid staged tree"}")
                return UpdateDownloadResult.IntegrityMismatch
            }

            if (isMac) {
                val signExit = commandRunner(listOf("/usr/bin/codesign", "--verify", "--deep", "--strict", stagedPartAppRoot.absolutePath))
                if (isCancelled()) {
                    stagedPartContainer.deleteRecursively()
                    return UpdateDownloadResult.Cancelled
                }
                if (signExit != 0) {
                    stagedPartContainer.deleteRecursively()
                    recordDeltaFallback(dir, "macOS codesign verify failed (exit=$signExit) for ${delta.name}")
                    return UpdateDownloadResult.IntegrityMismatch
                }
                runCatching { commandRunner(listOf("/usr/bin/xattr", "-dr", "com.apple.quarantine", stagedPartAppRoot.absolutePath)) }
            }

            stagedContainer.deleteRecursively()
            if (!stagedPartContainer.renameTo(stagedContainer)) {
                stagedPartContainer.copyRecursively(stagedContainer, overwrite = true)
                stagedPartContainer.deleteRecursively()
            }
            readyMarker.writeText(deltaSha)
            clearDeltaFallback(dir)
            return UpdateDownloadResult.Success(stagedAppRoot.absolutePath)
        } finally {
            deltaPartFile.delete()
            deltaFile.delete()
            if (stagedPartContainer.exists()) {
                stagedPartContainer.deleteRecursively()
            }
        }
    }

    private fun recordDeltaFallback(dir: File, reason: String) {
        logWarning("Noteelus update delta fallback: $reason")
        runCatching {
            dir.mkdirs()
            File(dir, DELTA_DIAGNOSTIC_FILE).writeText(reason)
        }
    }

    private fun clearDeltaFallback(dir: File) {
        runCatching { File(dir, DELTA_DIAGNOSTIC_FILE).delete() }
    }

    private suspend fun downloadFileVerified(
        url: String,
        partFile: File,
        destFile: File,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult {
        if (!isTrustedDownloadUrl(url)) return UpdateDownloadResult.Failed("Untrusted download URL")
        if (!isValidSha256(expectedSha256)) return UpdateDownloadResult.IntegrityMismatch
        partFile.delete()
        return try {
            downloadClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) {
                    return@execute UpdateDownloadResult.Failed("HTTP ${response.status.value}")
                }
                val maxDownloadBytes = 512L * 1024 * 1024
                val totalBytes = response.contentLength() ?: expectedSize
                if (totalBytes != null && totalBytes > maxDownloadBytes) {
                    return@execute UpdateDownloadResult.Failed("Download too large")
                }
                val channel = response.bodyAsChannel()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(32_768)
                var downloaded = 0L

                partFile.outputStream().buffered().use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = channel.readAvailable(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        downloaded += read
                        if (downloaded > maxDownloadBytes) {
                            partFile.delete()
                            return@execute UpdateDownloadResult.Failed("Download too large")
                        }
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        onProgress(downloaded, totalBytes)
                    }
                    out.flush()
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(expectedSha256!!.trim(), ignoreCase = true)) {
                    partFile.delete()
                    return@execute UpdateDownloadResult.IntegrityMismatch
                }

                moveReplacing(partFile, destFile)
                UpdateDownloadResult.Success(destFile.absolutePath)
            }
        } catch (_: CancellationException) {
            partFile.delete()
            UpdateDownloadResult.Cancelled
        } catch (e: Exception) {
            partFile.delete()
            UpdateDownloadResult.Failed(e.message.orEmpty())
        }
    }

    private fun moveReplacing(source: File, dest: File) {
        try {
            Files.move(
                source.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext UpdateInstallResult.Failed("Installer file missing")
        try {
            when (platformKey) {
                UpdatePlatformKey.MAC_APPLE_SILICON, UpdatePlatformKey.MAC_INTEL -> {
                    if (file.isDirectory) launchMacStagedApp(file) else launchMacInstaller(file)
                }
                UpdatePlatformKey.WINDOWS -> {
                    if (file.isDirectory) {
                        launchWindowsStagedDir(file)
                    } else {
                        processStarter(listOf(file.absolutePath, "/S", "/RELAUNCH"))
                        UpdateInstallResult.Launched(shouldExitApp = true)
                    }
                }
                UpdatePlatformKey.LINUX_X64 -> launchLinuxInstaller(file)
                else -> UpdateInstallResult.Failed("Unsupported desktop platform")
            }
        } catch (e: Exception) {
            UpdateInstallResult.Failed(e.message.orEmpty())
        }
    }

    private fun launchMacStagedApp(stagedApp: File): UpdateInstallResult {
        if (!isValidStagedTreeDir(stagedApp, isMac = true)) {
            return UpdateInstallResult.Failed("Staged macOS app bundle invalid")
        }
        val targetApp = macAppBundleProvider()
            ?: return UpdateInstallResult.Failed("Current macOS app bundle not found")
        if (!macAppWritableCheck(targetApp)) {
            return UpdateInstallResult.Failed("Current macOS app bundle is not writable")
        }
        val workDir = File(stagingDirProvider(), "apply-${System.currentTimeMillis()}")
        if (!workDir.mkdirs()) {
            return UpdateInstallResult.Failed("Could not create update work directory")
        }
        val stagedContainer = stagedApp.parentFile?.takeIf { it.name.startsWith("delta-app-") } ?: stagedApp
        val readyMarker = File(stagedContainer.parentFile, "${stagedContainer.name}.ready")
        return applyMacAppBundle(
            newApp = stagedApp,
            targetApp = targetApp,
            workDir = workDir,
            cleanupPaths = listOf(stagedContainer, readyMarker),
            fallbackPkg = null,
        )
    }

    private fun launchWindowsStagedDir(stagedDir: File): UpdateInstallResult {
        if (!isValidStagedTreeDir(stagedDir, isMac = false)) {
            return UpdateInstallResult.Failed("Staged Windows update directory invalid")
        }
        val targetDir = windowsAppDirProvider()
            ?: return UpdateInstallResult.Failed("Current Windows installation directory not found")
        if (!windowsAppWritableCheck(targetDir)) {
            return UpdateInstallResult.Failed("Current Windows installation directory is not writable")
        }
        val targetVersion = runCatching {
            val cfg = File(stagedDir, "app/Noteelus.cfg").readText()
            Regex("""-Djpackage\.app-version=([^\r\n]+)""").find(cfg)?.groupValues?.get(1)?.trim()
        }.getOrNull().orEmpty()

        val workDir = File(stagingDirProvider(), "apply-${System.currentTimeMillis()}")
        if (!workDir.mkdirs()) {
            return UpdateInstallResult.Failed("Could not create update work directory")
        }
        val stagedContainer = stagedDir.parentFile?.takeIf { it.name.startsWith("delta-app-") } ?: stagedDir
        val readyMarker = File(stagedContainer.parentFile, "${stagedContainer.name}.ready")
        val script = File(workDir, "apply-update.ps1")
        script.writeText(
            """
            param(
                [int]${'$'}AppPid,
                [string]${'$'}StagedDir,
                [string]${'$'}StagedContainer,
                [string]${'$'}TargetDir,
                [string]${'$'}WorkDir,
                [string]${'$'}ReadyMarker,
                [string]${'$'}NewVersion
            )
            ${'$'}ErrorActionPreference = 'Stop'

            function Move-ItemSafe([string]${'$'}Src, [string]${'$'}Dst) {
                try {
                    Move-Item -LiteralPath ${'$'}Src -Destination ${'$'}Dst
                } catch {
                    Copy-Item -LiteralPath ${'$'}Src -Destination ${'$'}Dst -Recurse -Force
                    Remove-Item -LiteralPath ${'$'}Src -Recurse -Force
                }
            }

            for (${'$'}i = 0; ${'$'}i -lt 150; ${'$'}i++) {
                if (-not (Get-Process -Id ${'$'}AppPid -ErrorAction SilentlyContinue)) { break }
                Start-Sleep -Milliseconds 200
            }
            ${'$'}exePath = Join-Path ${'$'}TargetDir 'Noteelus.exe'
            for (${'$'}i = 0; ${'$'}i -lt 60; ${'$'}i++) {
                if (-not (Test-Path ${'$'}exePath)) { break }
                try {
                    ${'$'}fs = [System.IO.File]::Open(${'$'}exePath, 'Open', 'Write', 'None')
                    ${'$'}fs.Close()
                    break
                } catch {
                    Start-Sleep -Milliseconds 500
                }
            }

            ${'$'}items = @('app', 'runtime', 'Noteelus.exe', 'Noteelus.ico')
            ${'$'}backups = @{}
            ${'$'}applied = @()
            try {
                foreach (${'$'}name in ${'$'}items) {
                    ${'$'}src = Join-Path ${'$'}StagedDir ${'$'}name
                    ${'$'}dst = Join-Path ${'$'}TargetDir ${'$'}name
                    if (-not (Test-Path ${'$'}src)) { continue }
                    if (Test-Path ${'$'}dst) {
                        ${'$'}bak = "${'$'}dst.previous.${'$'}PID"
                        if (Test-Path ${'$'}bak) { Remove-Item -LiteralPath ${'$'}bak -Recurse -Force }
                        Move-Item -LiteralPath ${'$'}dst -Destination ${'$'}bak
                        ${'$'}backups[${'$'}name] = ${'$'}bak
                    }
                    Move-ItemSafe ${'$'}src ${'$'}dst
                    ${'$'}applied += ${'$'}name
                }
                if (${'$'}NewVersion) {
                    ${'$'}regKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\Noteelus'
                    if (Test-Path ${'$'}regKey) {
                        Set-ItemProperty -Path ${'$'}regKey -Name 'DisplayVersion' -Value ${'$'}NewVersion
                    }
                }
                foreach (${'$'}bak in ${'$'}backups.Values) {
                    Remove-Item -LiteralPath ${'$'}bak -Recurse -Force -ErrorAction SilentlyContinue
                }
                Remove-Item -LiteralPath ${'$'}StagedContainer -Recurse -Force -ErrorAction SilentlyContinue
                Remove-Item -LiteralPath ${'$'}ReadyMarker -Force -ErrorAction SilentlyContinue
                Remove-Item -LiteralPath ${'$'}WorkDir -Recurse -Force -ErrorAction SilentlyContinue
            } catch {
                foreach (${'$'}name in ${'$'}applied) {
                    ${'$'}dst = Join-Path ${'$'}TargetDir ${'$'}name
                    if (Test-Path ${'$'}dst) { Remove-Item -LiteralPath ${'$'}dst -Recurse -Force -ErrorAction SilentlyContinue }
                }
                foreach (${'$'}name in ${'$'}backups.Keys) {
                    ${'$'}dst = Join-Path ${'$'}TargetDir ${'$'}name
                    ${'$'}bak = ${'$'}backups[${'$'}name]
                    if (Test-Path ${'$'}bak) { Move-Item -LiteralPath ${'$'}bak -Destination ${'$'}dst -ErrorAction SilentlyContinue }
                }
            }
            if (Test-Path ${'$'}exePath) {
                Start-Process -FilePath ${'$'}exePath
            }
            """.trimIndent() + "\r\n"
        )

        val sysRoot = (System.getenv("SystemRoot") ?: "C:\\Windows").trimEnd('\\', '/')
        val psExe = "$sysRoot\\System32\\WindowsPowerShell\\v1.0\\powershell.exe"
        processStarter(
            listOf(
                psExe,
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-WindowStyle",
                "Hidden",
                "-File",
                script.absolutePath,
                "-AppPid",
                currentPidProvider().toString(),
                "-StagedDir",
                stagedDir.absolutePath,
                "-StagedContainer",
                stagedContainer.absolutePath,
                "-TargetDir",
                targetDir.absolutePath,
                "-WorkDir",
                workDir.absolutePath,
                "-ReadyMarker",
                readyMarker.absolutePath,
                "-NewVersion",
                targetVersion,
            )
        )
        return UpdateInstallResult.Launched(shouldExitApp = true)
    }

    private fun launchMacInstaller(pkgFile: File): UpdateInstallResult {
        val targetApp = macAppBundleProvider()
        if (targetApp == null || !macAppWritableCheck(targetApp)) {
            processStarter(listOf("/usr/bin/open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val workDir = File(stagingDirProvider(), "apply-${System.currentTimeMillis()}")
        val expandedDir = File(workDir, "expanded")
        if (!workDir.mkdirs()) {
            processStarter(listOf("/usr/bin/open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val expandExit = commandRunner(listOf("/usr/sbin/pkgutil", "--expand-full", pkgFile.absolutePath, expandedDir.absolutePath))
        if (expandExit != 0) {
            workDir.deleteRecursively()
            processStarter(listOf("/usr/bin/open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val extractedApp = findExtractedMacApp(expandedDir)
        if (extractedApp == null) {
            workDir.deleteRecursively()
            processStarter(listOf("/usr/bin/open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        return applyMacAppBundle(
            newApp = extractedApp,
            targetApp = targetApp,
            workDir = workDir,
            cleanupPaths = listOf(pkgFile),
            fallbackPkg = pkgFile,
        )
    }

    private fun applyMacAppBundle(
        newApp: File,
        targetApp: File,
        workDir: File,
        cleanupPaths: List<File>,
        fallbackPkg: File?,
    ): UpdateInstallResult {
        val signExit = commandRunner(listOf("/usr/bin/codesign", "--verify", "--deep", "--strict", newApp.absolutePath))
        if (signExit != 0) {
            workDir.deleteRecursively()
            return UpdateInstallResult.Failed("Invalid macOS app signature")
        }

        runCatching { commandRunner(listOf("/usr/bin/xattr", "-dr", "com.apple.quarantine", newApp.absolutePath)) }

        val script = File(workDir, "apply-update.sh")
        val fallbackOpen = fallbackPkg?.absolutePath ?: targetApp.absolutePath
        script.writeText(
            """
            #!/bin/sh
            set -eu
            PID="$1"
            NEW_APP="$2"
            TARGET_APP="$3"
            WORK_DIR="$4"
            FALLBACK_OPEN="$5"
            shift 5
            BACKUP_APP="${'$'}{TARGET_APP}.previous.${'$'}$"

            i=0
            while kill -0 "${'$'}PID" 2>/dev/null; do
                i=${'$'}((i + 1))
                if [ "${'$'}i" -ge 150 ]; then
                    break
                fi
                sleep 0.2
            done

            if mv "${'$'}TARGET_APP" "${'$'}BACKUP_APP"; then
                if mv "${'$'}NEW_APP" "${'$'}TARGET_APP"; then
                    rm -rf "${'$'}BACKUP_APP" "${'$'}WORK_DIR" "${'$'}@" 2>/dev/null || true
                    open "${'$'}TARGET_APP"
                    exit 0
                else
                    mv "${'$'}BACKUP_APP" "${'$'}TARGET_APP" 2>/dev/null || true
                fi
            fi

            rm -rf "${'$'}WORK_DIR" 2>/dev/null || true
            open "${'$'}FALLBACK_OPEN"
            """.trimIndent() + "\n"
        )
        script.setExecutable(true, true)

        processStarter(
            buildList {
                add("/bin/sh")
                add(script.absolutePath)
                add(currentPidProvider().toString())
                add(newApp.absolutePath)
                add(targetApp.absolutePath)
                add(workDir.absolutePath)
                add(fallbackOpen)
                cleanupPaths.forEach { add(it.absolutePath) }
            }
        )
        return UpdateInstallResult.Launched(shouldExitApp = true)
    }

    private fun findExtractedMacApp(expandedDir: File): File? {
        val standard = File(expandedDir, "Noteelus-app.pkg/Payload/Noteelus.app")
        if (standard.isDirectory && File(standard, "Contents/Info.plist").isFile) {
            return standard
        }
        return expandedDir.walkTopDown()
            .maxDepth(4)
            .firstOrNull { dir ->
                dir.isDirectory &&
                    dir.name == "Noteelus.app" &&
                    File(dir, "Contents/Info.plist").isFile
            }
    }

    private fun launchLinuxInstaller(appImageFile: File): UpdateInstallResult {
        if (snapManaged) return UpdateInstallResult.Failed("Updates are managed by Snap")
        runCatching { appImageFile.setExecutable(true, true) }
        val targetAppImage = linuxAppImageProvider()
        if (targetAppImage == null || !linuxAppImageWritableCheck(targetAppImage)) {
            val folder = appImageFile.parentFile ?: appImageFile
            runCatching { processStarter(listOf("xdg-open", folder.absolutePath)) }
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val workDir = File(stagingDirProvider(), "apply-${System.currentTimeMillis()}")
        if (!workDir.mkdirs()) {
            val folder = appImageFile.parentFile ?: appImageFile
            runCatching { processStarter(listOf("xdg-open", folder.absolutePath)) }
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val script = File(workDir, "apply-update.sh")
        script.writeText(
            """
            #!/bin/sh
            set -eu
            PID="$1"
            DOWNLOADED="$2"
            TARGET="$3"
            WORK_DIR="$4"
            TARGET_DIR="${'$'}(dirname "${'$'}TARGET")"
            NEW_FILE="${'$'}(mktemp "${'$'}TARGET_DIR/.noteelus-new.XXXXXX")"
            BACKUP_FILE="${'$'}(mktemp "${'$'}TARGET_DIR/.noteelus-prev.XXXXXX")"
            rm -f "${'$'}BACKUP_FILE"

            i=0
            while kill -0 "${'$'}PID" 2>/dev/null; do
                i=${'$'}((i + 1))
                if [ "${'$'}i" -ge 150 ]; then
                    break
                fi
                sleep 0.2
            done

            if cp --no-dereference "${'$'}DOWNLOADED" "${'$'}NEW_FILE" && chmod 0700 "${'$'}NEW_FILE"; then
                if mv "${'$'}TARGET" "${'$'}BACKUP_FILE"; then
                    if mv "${'$'}NEW_FILE" "${'$'}TARGET"; then
                        rm -f "${'$'}BACKUP_FILE" "${'$'}DOWNLOADED" 2>/dev/null || true
                        rm -rf "${'$'}WORK_DIR" 2>/dev/null || true
                        cd "${'$'}(dirname "${'$'}TARGET")" 2>/dev/null || cd /
                        unset APPIMAGE APPDIR ARGV0 OWD
                        nohup "${'$'}TARGET" >/dev/null 2>&1 &
                        exit 0
                    else
                        mv "${'$'}BACKUP_FILE" "${'$'}TARGET" 2>/dev/null || true
                    fi
                fi
                rm -f "${'$'}NEW_FILE" 2>/dev/null || true
            fi

            rm -rf "${'$'}WORK_DIR" 2>/dev/null || true
            xdg-open "${'$'}(dirname "${'$'}DOWNLOADED")" >/dev/null 2>&1 || true
            """.trimIndent() + "\n"
        )
        script.setExecutable(true, true)

        processStarter(
            listOf(
                "/bin/sh",
                script.absolutePath,
                currentPidProvider().toString(),
                appImageFile.absolutePath,
                targetAppImage.absolutePath,
                workDir.absolutePath,
            )
        )
        return UpdateInstallResult.Launched(shouldExitApp = true)
    }

    private companion object {
        val ALLOWED_EXTENSIONS = setOf("pkg", "exe", "appimage")
        val DELTA_EXTENSIONS = setOf("ndelta")
    }
}

private fun isValidStagedTreeDir(dir: File, isMac: Boolean): Boolean =
    if (isMac) {
        dir.isDirectory && File(dir, "Contents/Info.plist").isFile
    } else {
        dir.isDirectory && File(dir, "Noteelus.exe").isFile && File(dir, "app/Noteelus.cfg").isFile
    }

internal fun detectCurrentWindowsAppDir(
    commandPath: String? = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
    javaHome: String? = System.getProperty("java.home"),
): File? {
    val candidates = listOfNotNull(commandPath, javaHome)
    for (rawPath in candidates) {
        var current: File? = File(rawPath)
        while (current != null) {
            if (File(current, "Noteelus.exe").isFile &&
                File(current, "app/Noteelus.cfg").isFile &&
                File(current, "runtime/bin/java.exe").isFile
            ) {
                return current
            }
            current = current.parentFile
        }
    }
    return null
}

internal fun canSilentlyReplaceWindowsApp(targetDir: File): Boolean {
    if (!File(targetDir, "Noteelus.exe").isFile || !File(targetDir, "app/Noteelus.cfg").isFile) return false
    val appDir = File(targetDir, "app")
    val runtimeDir = File(targetDir, "runtime")
    return Files.isWritable(targetDir.toPath()) &&
        Files.isWritable(appDir.toPath()) &&
        (!runtimeDir.exists() || Files.isWritable(runtimeDir.toPath()))
}

internal fun detectCurrentLinuxAppImage(
    appImageEnv: String? = System.getenv("APPIMAGE"),
): File? {
    val raw = appImageEnv?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return File(raw).takeIf { it.isFile }
}

internal fun canSilentlyReplaceLinuxAppImage(targetAppImage: File): Boolean {
    if (!targetAppImage.isFile) return false
    val parent = targetAppImage.parentFile ?: return false
    return Files.isWritable(parent.toPath()) && Files.isWritable(targetAppImage.toPath())
}

internal fun detectCurrentMacAppBundle(
    commandPath: String? = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
    javaHome: String? = System.getProperty("java.home"),
): File? {
    val candidates = listOfNotNull(commandPath, javaHome)
    for (rawPath in candidates) {
        var current: File? = File(rawPath)
        while (current != null) {
            if (current.name.endsWith(".app") && File(current, "Contents/Info.plist").isFile) {
                return current
            }
            current = current.parentFile
        }
    }
    return null
}

internal fun canSilentlyReplaceMacApp(targetApp: File): Boolean {
    if (!targetApp.isDirectory || !File(targetApp, "Contents/Info.plist").isFile) return false
    val parent = targetApp.parentFile ?: return false
    val contents = File(targetApp, "Contents")
    return Files.isWritable(parent.toPath()) &&
        Files.isWritable(targetApp.toPath()) &&
        Files.isWritable(contents.toPath())
}

private const val DELTA_DIAGNOSTIC_FILE = "last-delta-fallback.txt"

private fun cleanStagingDir(dir: File, keepName: String? = null) {
    runCatching {
        dir.mkdirs()
        dir.listFiles()?.forEach { existing ->
            val keep = (keepName != null && existing.name == keepName) || existing.name == DELTA_DIAGNOSTIC_FILE
            if (!keep) existing.deleteRecursively()
        }
    }
}

private fun findCachedVerifiedFile(file: File, expectedSha256: String?): File? {
    if (!file.isFile || expectedSha256.isNullOrBlank()) return null
    val existingSha = runCatching { sha256Hex(file) }.getOrNull() ?: return null
    return file.takeIf { existingSha.equals(expectedSha256.trim(), ignoreCase = true) }
}

private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32_768)
    file.inputStream().buffered().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
