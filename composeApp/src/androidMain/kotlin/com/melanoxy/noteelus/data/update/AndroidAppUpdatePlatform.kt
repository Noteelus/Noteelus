package com.melanoxy.noteelus.data.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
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
import java.security.MessageDigest
import java.util.UUID

class AndroidAppUpdatePlatform(
    private val appContext: Context,
    private val downloadClient: HttpClient,
    private val sourceApkProvider: () -> File? = { appContext.applicationInfo?.sourceDir?.let(::File) },
    private val stagingDirProvider: () -> File = { File(appContext.cacheDir, "updates") },
) : AppUpdatePlatform {

    private val stagingMutex = Mutex()

    override val platformKey: UpdatePlatformKey = UpdatePlatformKey.ANDROID
    override val supportsInAppInstall: Boolean = true

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        stagingMutex.withLock {
            val safeName = sanitizeUpdateFileName(fileName, ALLOWED_EXTENSIONS)
                ?: return@withLock UpdateDownloadResult.Failed("Unsupported APK file name")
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
            if (delta.kind != "file") return@withLock null
            val safeDeltaName = sanitizeUpdateFileName(delta.name, DELTA_EXTENSIONS) ?: return@withLock null
            val safeApkName = sanitizeUpdateFileName(asset.name, ALLOWED_EXTENSIONS) ?: return@withLock null
            val deltaSha = delta.sha256?.trim()?.takeIf { isValidSha256(it) } ?: return@withLock null
            val dir = stagingDirProvider()
            runCatching { dir.mkdirs() }

            val destFile = File(dir, safeApkName)
            findCachedVerifiedFile(destFile, asset.sha256)?.let { cached ->
                val len = cached.length()
                onProgress(len, len)
                return@withLock UpdateDownloadResult.Success(cached.absolutePath)
            }

            val baseApk = sourceApkProvider()?.takeIf { it.isFile && it.canRead() } ?: return@withLock null
            if (!delta.fromSha256.isNullOrBlank()) {
                val currentSha = runCatching { sha256Hex(baseApk) }.getOrNull() ?: return@withLock null
                if (!currentSha.equals(delta.fromSha256.trim(), ignoreCase = true)) {
                    return@withLock null
                }
            }

            cleanStagingDir(dir, keepName = safeApkName)
            val attemptId = UUID.randomUUID().toString().substring(0, 8)
            val deltaFile = File(dir, "$safeDeltaName.$attemptId.dl")
            val deltaPartFile = File(dir, "$safeDeltaName.$attemptId.part")
            val fullPartFile = File(dir, "$safeApkName.$attemptId.part")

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
                    return@withLock dl
                }

                val job = currentCoroutineContext()[Job]
                val isCancelled = { job?.isActive == false }
                val patched = applyAndroidNbd1Patch(
                    oldFile = baseApk,
                    patchFile = deltaFile,
                    outFile = fullPartFile,
                    expectedOutputSha256 = asset.sha256,
                    isCancelled = isCancelled,
                )
                if (isCancelled()) {
                    fullPartFile.delete()
                    return@withLock UpdateDownloadResult.Cancelled
                }
                if (!patched) {
                    fullPartFile.delete()
                    return@withLock UpdateDownloadResult.IntegrityMismatch
                }

                replaceFile(fullPartFile, destFile)
                UpdateDownloadResult.Success(destFile.absolutePath)
            } finally {
                deltaPartFile.delete()
                deltaFile.delete()
                fullPartFile.delete()
            }
        }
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

                replaceFile(partFile, destFile)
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

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult {
        val file = File(filePath)
        if (!file.isFile) return UpdateInstallResult.Failed("APK file missing")
        val ctx = FileKit.currentContext ?: appContext

        return try {
            if (!verifyApkMatchesInstalledApp(ctx, file)) {
                file.delete()
                return UpdateInstallResult.Failed("APK signature or package mismatch")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
                val manageIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}"),
                ).apply {
                    if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) { ctx.startActivity(manageIntent) }
                return UpdateInstallResult.NeedsInstallPermission
            }

            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) { ctx.startActivity(installIntent) }
            UpdateInstallResult.Launched(shouldExitApp = false)
        } catch (e: Exception) {
            UpdateInstallResult.Failed(e.message.orEmpty())
        }
    }

    private companion object {
        val ALLOWED_EXTENSIONS = setOf("apk")
        val DELTA_EXTENSIONS = setOf("ndelta")
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }

    @Suppress("DEPRECATION")
    private fun verifyApkMatchesInstalledApp(ctx: android.content.Context, apkFile: File): Boolean {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            android.content.pm.PackageManager.GET_SIGNATURES
        }
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
        if (archiveInfo.packageName != ctx.packageName) return false
        val installedInfo = pm.getPackageInfo(ctx.packageName, flags)
        val archiveCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
        } else {
            archiveInfo.signatures?.map { it.toByteArray() }
        } ?: return false
        val installedCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
        } else {
            installedInfo.signatures?.map { it.toByteArray() }
        } ?: return false
        if (archiveCerts.isEmpty() || installedCerts.isEmpty()) return false
        val archiveDigests = archiveCerts.map { MessageDigest.getInstance("SHA-256").digest(it).toList() }.toSet()
        val installedDigests = installedCerts.map { MessageDigest.getInstance("SHA-256").digest(it).toList() }.toSet()
        return archiveDigests.intersect(installedDigests).isNotEmpty()
    }
}

private fun cleanStagingDir(dir: File, keepName: String? = null) {
    runCatching {
        dir.mkdirs()
        dir.listFiles()?.forEach { existing ->
            if (keepName == null || existing.name != keepName) existing.delete()
        }
    }
}

private fun findCachedVerifiedFile(file: File, expectedSha256: String?): File? {
    if (!file.isFile || expectedSha256.isNullOrBlank()) return null
    val existingSha = runCatching { sha256Hex(file) }.getOrNull() ?: return null
    return file.takeIf { existingSha.equals(expectedSha256.trim(), ignoreCase = true) }
}

private fun replaceFile(source: File, dest: File) {
    dest.delete()
    if (!source.renameTo(dest)) {
        source.copyTo(dest, overwrite = true)
        source.delete()
    }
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
