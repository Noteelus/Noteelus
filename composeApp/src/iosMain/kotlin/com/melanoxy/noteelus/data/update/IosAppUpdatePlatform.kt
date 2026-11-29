package com.melanoxy.noteelus.data.update

object IosAppUpdatePlatform : AppUpdatePlatform {
    override val platformKey: UpdatePlatformKey = UpdatePlatformKey.IOS
    override val supportsInAppInstall: Boolean = false

    override suspend fun downloadToStaging(
        url: String,
        fileName: String,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult = UpdateDownloadResult.Failed("In-app install is not supported on iOS")

    override suspend fun launchInstaller(filePath: String): UpdateInstallResult =
        UpdateInstallResult.Failed("In-app install is not supported on iOS")
}
