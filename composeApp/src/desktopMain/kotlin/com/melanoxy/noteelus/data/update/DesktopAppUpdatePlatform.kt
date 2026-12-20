package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.data.services.appDataDirectory
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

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

class DesktopAppUpdatePlatform(
    private val downloadClient: HttpClient,
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val osArch: String = System.getProperty("os.arch").orEmpty(),
    private val stagingDirProvider: () -> File = { File(appDataDirectory(), "updates") },
    private val macAppBundleProvider: () -> File? = { detectCurrentMacAppBundle() },
    private val macAppWritableCheck: (File) -> Boolean = { canSilentlyReplaceMacApp(it) },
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
) : AppUpdatePlatform {

    override val platformKey: UpdatePlatformKey = detectDesktopUpdatePlatform(osName, osArch)
    override val supportsInAppInstall: Boolean = platformKey != UpdatePlatformKey.UNSUPPORTED
    override val supportsSilentUpdate: Boolean = platformKey != UpdatePlatformKey.UNSUPPORTED

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        val safeName = sanitizeUpdateFileName(fileName, ALLOWED_EXTENSIONS)
            ?: return@withContext UpdateDownloadResult.Failed("Unsupported installer file name")
        val dir = stagingDirProvider()
        runCatching {
            dir.mkdirs()
            dir.listFiles()?.forEach { existing ->
                if (existing.name != safeName) existing.deleteRecursively()
            }
        }
        val partFile = File(dir, "$safeName.part")
        val destFile = File(dir, safeName)
        partFile.delete()

        if (destFile.isFile && !expectedSha256.isNullOrBlank()) {
            val existingSha = runCatching { sha256Hex(destFile) }.getOrNull()
            if (existingSha != null && existingSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                val len = destFile.length()
                onProgress(len, len)
                return@withContext UpdateDownloadResult.Success(destFile.absolutePath)
            }
        }

        try {
            downloadClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) {
                    return@execute UpdateDownloadResult.Failed("HTTP ${response.status.value}")
                }
                val totalBytes = response.contentLength() ?: expectedSize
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
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, totalBytes)
                    }
                    out.flush()
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                    partFile.delete()
                    return@execute UpdateDownloadResult.IntegrityMismatch
                }

                try {
                    Files.move(
                        partFile.toPath(),
                        destFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(partFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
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

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.isFile) return@withContext UpdateInstallResult.Failed("Installer file missing")
        try {
            when (platformKey) {
                UpdatePlatformKey.MAC_APPLE_SILICON, UpdatePlatformKey.MAC_INTEL -> launchMacInstaller(file)
                UpdatePlatformKey.WINDOWS -> {
                    processStarter(listOf(file.absolutePath, "/S", "/RELAUNCH"))
                    UpdateInstallResult.Launched(shouldExitApp = true)
                }
                UpdatePlatformKey.LINUX_X64 -> launchLinuxInstaller(file)
                else -> UpdateInstallResult.Failed("Unsupported desktop platform")
            }
        } catch (e: Exception) {
            UpdateInstallResult.Failed(e.message.orEmpty())
        }
    }

    private fun launchMacInstaller(pkgFile: File): UpdateInstallResult {
        val targetApp = macAppBundleProvider()
        if (targetApp == null || !macAppWritableCheck(targetApp)) {
            processStarter(listOf("open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val workDir = File(stagingDirProvider(), "apply-${System.currentTimeMillis()}")
        val expandedDir = File(workDir, "expanded")
        if (!workDir.mkdirs()) {
            processStarter(listOf("open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val expandExit = commandRunner(listOf("pkgutil", "--expand-full", pkgFile.absolutePath, expandedDir.absolutePath))
        if (expandExit != 0) {
            workDir.deleteRecursively()
            processStarter(listOf("open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val extractedApp = findExtractedMacApp(expandedDir)
        if (extractedApp == null) {
            workDir.deleteRecursively()
            processStarter(listOf("open", pkgFile.absolutePath))
            return UpdateInstallResult.Launched(shouldExitApp = false)
        }

        val signExit = commandRunner(listOf("codesign", "--verify", "--deep", "--strict", extractedApp.absolutePath))
        if (signExit != 0) {
            workDir.deleteRecursively()
            return UpdateInstallResult.Failed("Invalid macOS app signature")
        }

        runCatching { commandRunner(listOf("xattr", "-dr", "com.apple.quarantine", extractedApp.absolutePath)) }

        val script = File(workDir, "apply-update.sh")
        script.writeText(
            """
            #!/bin/sh
            set -eu
            PID="$1"
            NEW_APP="$2"
            TARGET_APP="$3"
            WORK_DIR="$4"
            PKG_FILE="$5"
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
                    rm -rf "${'$'}BACKUP_APP" "${'$'}WORK_DIR" "${'$'}PKG_FILE" 2>/dev/null || true
                    open "${'$'}TARGET_APP"
                    exit 0
                else
                    mv "${'$'}BACKUP_APP" "${'$'}TARGET_APP" 2>/dev/null || true
                fi
            fi

            rm -rf "${'$'}WORK_DIR" 2>/dev/null || true
            open "${'$'}PKG_FILE"
            """.trimIndent() + "\n"
        )
        script.setExecutable(true, true)

        processStarter(
            listOf(
                "/bin/sh",
                script.absolutePath,
                currentPidProvider().toString(),
                extractedApp.absolutePath,
                targetApp.absolutePath,
                workDir.absolutePath,
                pkgFile.absolutePath,
            )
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
        runCatching { appImageFile.setExecutable(true, false) }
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
            NEW_FILE="${'$'}{TARGET}.new.${'$'}$"
            BACKUP_FILE="${'$'}{TARGET}.previous.${'$'}$"

            i=0
            while kill -0 "${'$'}PID" 2>/dev/null; do
                i=${'$'}((i + 1))
                if [ "${'$'}i" -ge 150 ]; then
                    break
                fi
                sleep 0.2
            done

            if cp "${'$'}DOWNLOADED" "${'$'}NEW_FILE" && chmod +x "${'$'}NEW_FILE"; then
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
    }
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
