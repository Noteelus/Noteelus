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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class AndroidAppUpdatePlatform(
    private val appContext: Context,
    private val downloadClient: HttpClient,
) : AppUpdatePlatform {

    override val platformKey: UpdatePlatformKey = UpdatePlatformKey.ANDROID
    override val supportsInAppInstall: Boolean = true

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = withContext(Dispatchers.IO) {
        val safeName = sanitizeUpdateFileName(fileName, ALLOWED_EXTENSIONS)
            ?: return@withContext UpdateDownloadResult.Failed("Unsupported APK file name")
        val dir = File(appContext.cacheDir, "updates")
        runCatching {
            dir.mkdirs()
            dir.listFiles()?.forEach { existing ->
                if (existing.name != safeName) existing.delete()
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

                destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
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

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult {
        val file = File(filePath)
        if (!file.isFile) return UpdateInstallResult.Failed("APK file missing")
        val ctx = FileKit.currentContext ?: appContext

        return try {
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
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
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
