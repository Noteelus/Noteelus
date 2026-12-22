package com.melanoxy.noteelus.data.update

sealed interface UpdateDownloadResult {
    data class Success(val filePath: String) : UpdateDownloadResult
    data object IntegrityMismatch : UpdateDownloadResult
    data object Cancelled : UpdateDownloadResult
    data class Failed(val detail: String = "") : UpdateDownloadResult
}

sealed interface UpdateInstallResult {
    data class Launched(val shouldExitApp: Boolean) : UpdateInstallResult
    data object NeedsInstallPermission : UpdateInstallResult
    data class Failed(val detail: String = "") : UpdateInstallResult
}

interface AppUpdatePlatform {
    val platformKey: UpdatePlatformKey
    val supportsInAppInstall: Boolean

    /** True when the platform can pre-download in the background and install silently on restart. */
    val supportsSilentUpdate: Boolean get() = false

    suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult

    /**
     * Optional delta download and reconstruction into staging. Returning `null` (or a failure
     * result) tells [AppUpdater] to fall back transparently to [downloadToStaging] with the full
     * installer.
     */
    suspend fun downloadDeltaToStaging(
        asset: UpdateAsset,
        delta: UpdateDelta,
        targetVersion: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult? = null

    suspend fun launchInstaller(filePath: String): UpdateInstallResult
}

object DisabledAppUpdatePlatform : AppUpdatePlatform {
    override val platformKey: UpdatePlatformKey = UpdatePlatformKey.UNSUPPORTED
    override val supportsInAppInstall: Boolean = false

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = UpdateDownloadResult.Failed("Updates are disabled")

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult =
        UpdateInstallResult.Failed("Updates are disabled")
}

/** Keeps only the base filename and validates it has no traversal characters. */
internal fun sanitizeUpdateFileName(rawName: String, allowedExtensions: Set<String>): String? {
    val clean = rawName.trim().substringAfterLast('/').substringAfterLast('\\')
    if (clean.isEmpty() || clean == "." || clean == ".." || ".." in clean) return null
    val ext = clean.substringAfterLast('.', "").lowercase()
    if (ext !in allowedExtensions) return null
    return clean
}
