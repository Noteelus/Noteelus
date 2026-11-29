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
        else -> UpdatePlatformKey.UNSUPPORTED
    }
}

class DesktopAppUpdatePlatform(
    private val downloadClient: HttpClient,
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val osArch: String = System.getProperty("os.arch").orEmpty(),
    private val stagingDirProvider: () -> File = { File(appDataDirectory(), "updates") },
) : AppUpdatePlatform {

    override val platformKey: UpdatePlatformKey = detectDesktopUpdatePlatform(osName, osArch)
    override val supportsInAppInstall: Boolean = platformKey != UpdatePlatformKey.UNSUPPORTED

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
                if (existing.name != safeName) existing.delete()
            }
        }
        val partFile = File(dir, "$safeName.part")
        val destFile = File(dir, safeName)
        partFile.delete()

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
                UpdatePlatformKey.MAC_APPLE_SILICON, UpdatePlatformKey.MAC_INTEL -> {
                    ProcessBuilder("open", file.absolutePath).start()
                    UpdateInstallResult.Launched(shouldExitApp = false)
                }
                UpdatePlatformKey.WINDOWS -> {
                    ProcessBuilder(file.absolutePath).start()
                    UpdateInstallResult.Launched(shouldExitApp = true)
                }
                else -> UpdateInstallResult.Failed("Unsupported desktop platform")
            }
        } catch (e: Exception) {
            UpdateInstallResult.Failed(e.message.orEmpty())
        }
    }

    private companion object {
        val ALLOWED_EXTENSIONS = setOf("pkg", "exe")
    }
}
