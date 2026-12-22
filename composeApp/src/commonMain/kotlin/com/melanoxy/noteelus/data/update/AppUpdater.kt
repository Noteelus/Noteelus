package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock

private const val KEY_AUTO_CHECK = "update.autoCheck"
private const val KEY_LAST_CHECK = "update.lastCheckMillis"
private const val KEY_DISMISSED_VERSION = "update.dismissedVersion"
private const val PROGRESS_EMIT_STEP_BYTES = 65_536L
private const val PROGRESS_EMIT_INTERVAL_MILLIS = 100L

data class AvailableUpdate(
    val version: String,
    val publishedAt: String?,
    val summary: String?,
    val releaseNotesUrl: String,
    val asset: UpdateAsset?,
    val canInstallInApp: Boolean,
)

enum class UpdateErrorKind {
    CheckFailed,
    DownloadFailed,
    IntegrityFailed,
    InstallFailed,
    UntrustedUrl,
}

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val checkedAtMillis: Long) : AppUpdateState
    data class Available(val update: AvailableUpdate, val isDismissed: Boolean) : AppUpdateState
    data class Downloading(val update: AvailableUpdate, val downloadedBytes: Long, val totalBytes: Long?) : AppUpdateState
    data class ReadyToInstall(
        val update: AvailableUpdate,
        val localFilePath: String,
        val needsInstallPermission: Boolean = false,
        val isDismissed: Boolean = false,
        val isSilentInstallReady: Boolean = false,
    ) : AppUpdateState
    data class Installing(val update: AvailableUpdate) : AppUpdateState
    data class Error(val kind: UpdateErrorKind, val update: AvailableUpdate? = null) : AppUpdateState
}

val AppUpdateState.advertisedUpdate: AvailableUpdate?
    get() = when (this) {
        is AppUpdateState.Available -> update
        is AppUpdateState.Downloading -> update
        is AppUpdateState.ReadyToInstall -> update
        is AppUpdateState.Installing -> update
        is AppUpdateState.Error -> update
        else -> null
    }

val AppUpdateState.isReadyToRestart: Boolean
    get() = this is AppUpdateState.ReadyToInstall && isSilentInstallReady

val AppUpdateState.isReadyToInstallManual: Boolean
    get() = this is AppUpdateState.ReadyToInstall && !isSilentInstallReady

/**
 * Coordinates automatic (6h) and manual app update checks, banner dismissal,
 * verified download staging, and OS installer launch.
 *
 * Never writes to [settings] on construction so untouched installations keep their disk store clean.
 */
class AppUpdater(
    val currentVersion: String,
    private val fetcher: UpdateManifestFetcher,
    val platform: AppUpdatePlatform,
    private val settings: DeviceSettings,
    private val scope: CoroutineScope,
    private val enabled: Boolean = true,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val checkIntervalMillis: Long = 6L * 60L * 60L * 1000L,
) {
    private val stateFlow = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = stateFlow.asStateFlow()

    private val autoCheckFlow = MutableStateFlow(settings.boolean(KEY_AUTO_CHECK) ?: true)
    val autoCheckEnabled: StateFlow<Boolean> = autoCheckFlow.asStateFlow()

    private val openDialogRequestsMutable = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openDialogRequests: SharedFlow<Unit> = openDialogRequestsMutable.asSharedFlow()

    fun requestOpenDialog() {
        openDialogRequestsMutable.tryEmit(Unit)
    }

    var onRequestAppExit: (() -> Unit)? = null

    private var activeJob: Job? = null
    private var preDownloadJob: Job? = null

    /** Checks once per [checkIntervalMillis] when automatic checks are enabled. */
    fun checkIfDue() {
        if (!enabled || !autoCheckFlow.value) return
        val currentState = stateFlow.value
        if (currentState !is AppUpdateState.Idle && currentState !is AppUpdateState.UpToDate) return
        val lastCheck = settings.long(KEY_LAST_CHECK) ?: 0L
        if (now() - lastCheck < checkIntervalMillis) return
        launchCheck(silent = true)
    }

    /** Triggers an immediate user-requested update check. */
    fun checkNow() {
        if (!enabled) {
            stateFlow.value = AppUpdateState.UpToDate(now())
            return
        }
        val currentState = stateFlow.value
        if (currentState is AppUpdateState.Checking || currentState is AppUpdateState.Downloading || currentState is AppUpdateState.Installing) {
            return
        }
        launchCheck(silent = false)
    }

    fun setAutoCheckEnabled(autoCheck: Boolean) {
        autoCheckFlow.value = autoCheck
        settings.setBoolean(KEY_AUTO_CHECK, autoCheck)
    }

    fun dismissBanner() {
        when (val current = stateFlow.value) {
            is AppUpdateState.Available -> {
                if (current.isDismissed) return
                settings.setString(KEY_DISMISSED_VERSION, current.update.version)
                stateFlow.value = current.copy(isDismissed = true)
            }
            is AppUpdateState.ReadyToInstall -> {
                if (current.isDismissed) return
                settings.setString(KEY_DISMISSED_VERSION, current.update.version)
                stateFlow.value = current.copy(isDismissed = true)
            }
            else -> Unit
        }
    }

    fun downloadAndInstall() {
        val update = when (val current = stateFlow.value) {
            is AppUpdateState.Available -> current.update
            is AppUpdateState.Error -> current.update
            is AppUpdateState.ReadyToInstall -> {
                installDownloaded()
                return
            }
            else -> null
        } ?: return

        val asset = update.asset ?: return
        if (!isTrustedDownloadUrl(asset.url)) {
            stateFlow.value = AppUpdateState.Error(UpdateErrorKind.UntrustedUrl, update)
            return
        }

        preDownloadJob?.cancel()
        preDownloadJob = null
        activeJob?.cancel()
        activeJob = scope.launch {
            var lastEmitMillis = 0L
            var lastEmitBytes = -PROGRESS_EMIT_STEP_BYTES
            var currentExpectedTotal: Long? = asset.size
            val matchingDelta = findMatchingDelta(asset)
            stateFlow.value = AppUpdateState.Downloading(update, 0L, matchingDelta?.size ?: asset.size)

            val downloadResult = try {
                downloadAssetWithDeltaFallback(
                    asset = asset,
                    targetVersion = update.version,
                    delta = matchingDelta,
                    onResetTotal = { newTotal ->
                        currentExpectedTotal = newTotal
                        lastEmitBytes = -PROGRESS_EMIT_STEP_BYTES
                        lastEmitMillis = 0L
                        stateFlow.value = AppUpdateState.Downloading(update, 0L, newTotal)
                    },
                ) { downloadedBytes, totalBytes ->
                    val currentMillis = now()
                    val effectiveTotal = totalBytes ?: currentExpectedTotal
                    val isDone = effectiveTotal != null && downloadedBytes >= effectiveTotal
                    if (isDone ||
                        downloadedBytes - lastEmitBytes >= PROGRESS_EMIT_STEP_BYTES ||
                        currentMillis - lastEmitMillis >= PROGRESS_EMIT_INTERVAL_MILLIS
                    ) {
                        lastEmitBytes = downloadedBytes
                        lastEmitMillis = currentMillis
                        stateFlow.value = AppUpdateState.Downloading(update, downloadedBytes, effectiveTotal)
                    }
                }
            } catch (_: CancellationException) {
                stateFlow.value = AppUpdateState.Available(update, isDismissed = true)
                return@launch
            }

            when (downloadResult) {
                is UpdateDownloadResult.Success -> launchDownloadedFile(update, downloadResult.filePath)
                UpdateDownloadResult.IntegrityMismatch -> {
                    stateFlow.value = AppUpdateState.Error(UpdateErrorKind.IntegrityFailed, update)
                }
                UpdateDownloadResult.Cancelled -> {
                    stateFlow.value = AppUpdateState.Available(update, isDismissed = true)
                }
                is UpdateDownloadResult.Failed -> {
                    stateFlow.value = AppUpdateState.Error(UpdateErrorKind.DownloadFailed, update)
                }
            }
        }
    }

    fun installDownloaded() {
        val ready = stateFlow.value as? AppUpdateState.ReadyToInstall ?: return
        activeJob?.cancel()
        activeJob = scope.launch {
            launchDownloadedFile(ready.update, ready.localFilePath)
        }
    }

    fun cancelDownload() {
        val downloading = stateFlow.value as? AppUpdateState.Downloading ?: return
        activeJob?.cancel()
        activeJob = null
        stateFlow.value = AppUpdateState.Available(downloading.update, isDismissed = true)
    }

    private fun launchCheck(silent: Boolean) {
        val previousState = stateFlow.value
        preDownloadJob?.cancel()
        preDownloadJob = null
        activeJob?.cancel()
        activeJob = scope.launch {
            if (!silent) {
                stateFlow.value = AppUpdateState.Checking
            }
            when (val result = fetcher.fetch()) {
                is UpdateFetchResult.Success -> {
                    val checkedAt = now()
                    settings.setLong(KEY_LAST_CHECK, checkedAt)
                    val manifest = result.manifest
                    if (isNewerVersion(manifest.version, currentVersion)) {
                        val update = buildAvailableUpdate(manifest)
                        val isDismissed = settings.string(KEY_DISMISSED_VERSION) == update.version
                        val alreadyStaged = (previousState as? AppUpdateState.ReadyToInstall)
                            ?.takeIf { it.update.version == update.version }
                        if (alreadyStaged != null) {
                            stateFlow.value = alreadyStaged.copy(update = update, isDismissed = isDismissed)
                        } else {
                            stateFlow.value = AppUpdateState.Available(
                                update = update,
                                isDismissed = isDismissed,
                            )
                            if (platform.supportsSilentUpdate && update.canInstallInApp && autoCheckFlow.value) {
                                startBackgroundPreDownload(update)
                            }
                        }
                    } else {
                        stateFlow.value = AppUpdateState.UpToDate(checkedAt)
                    }
                }
                UpdateFetchResult.Failed -> {
                    stateFlow.value = if (silent) previousState else AppUpdateState.Error(UpdateErrorKind.CheckFailed)
                }
            }
        }
    }

    private fun startBackgroundPreDownload(update: AvailableUpdate) {
        val asset = update.asset ?: return
        if (!isTrustedDownloadUrl(asset.url)) return
        preDownloadJob?.cancel()
        preDownloadJob = scope.launch {
            val matchingDelta = findMatchingDelta(asset)
            val downloadResult = try {
                downloadAssetWithDeltaFallback(
                    asset = asset,
                    targetVersion = update.version,
                    delta = matchingDelta,
                    onResetTotal = {},
                ) { _, _ -> }
            } catch (_: CancellationException) {
                return@launch
            }
            if (downloadResult is UpdateDownloadResult.Success) {
                val current = stateFlow.value
                if (current is AppUpdateState.Available && current.update.version == update.version) {
                    val isDismissed = settings.string(KEY_DISMISSED_VERSION) == update.version
                    stateFlow.value = AppUpdateState.ReadyToInstall(
                        update = update,
                        localFilePath = downloadResult.filePath,
                        needsInstallPermission = false,
                        isDismissed = isDismissed,
                        isSilentInstallReady = true,
                    )
                }
            }
        }
    }

    private fun findMatchingDelta(asset: UpdateAsset): UpdateDelta? =
        asset.deltas.firstOrNull { delta ->
            delta.fromVersion == currentVersion &&
                isTrustedDownloadUrl(delta.url) &&
                isValidSha256(delta.sha256)
        }

    private suspend fun downloadAssetWithDeltaFallback(
        asset: UpdateAsset,
        targetVersion: String,
        delta: UpdateDelta?,
        onResetTotal: (Long?) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): UpdateDownloadResult {
        if (delta != null) {
            onResetTotal(delta.size)
            val deltaResult = platform.downloadDeltaToStaging(
                asset = asset,
                delta = delta,
                targetVersion = targetVersion,
                onProgress = onProgress,
            )
            when (deltaResult) {
                is UpdateDownloadResult.Success, UpdateDownloadResult.Cancelled -> return deltaResult
                null, is UpdateDownloadResult.Failed, UpdateDownloadResult.IntegrityMismatch -> {
                    onResetTotal(asset.size)
                }
            }
        }
        return platform.downloadToStaging(
            url = asset.url,
            fileName = asset.name,
            expectedSize = asset.size,
            expectedSha256 = asset.sha256,
            onProgress = onProgress,
        )
    }

    private suspend fun launchDownloadedFile(update: AvailableUpdate, filePath: String) {
        stateFlow.value = AppUpdateState.Installing(update)
        when (val result = platform.launchInstaller(filePath)) {
            is UpdateInstallResult.Launched -> {
                val isDismissed = settings.string(KEY_DISMISSED_VERSION) == update.version
                stateFlow.value = AppUpdateState.ReadyToInstall(
                    update = update,
                    localFilePath = filePath,
                    needsInstallPermission = false,
                    isDismissed = isDismissed,
                    isSilentInstallReady = platform.supportsSilentUpdate,
                )
                if (result.shouldExitApp) {
                    onRequestAppExit?.invoke()
                }
            }
            UpdateInstallResult.NeedsInstallPermission -> {
                stateFlow.value = AppUpdateState.ReadyToInstall(update, filePath, needsInstallPermission = true)
            }
            is UpdateInstallResult.Failed -> {
                stateFlow.value = AppUpdateState.Error(UpdateErrorKind.InstallFailed, update)
            }
        }
    }

    private fun buildAvailableUpdate(manifest: UpdateManifest): AvailableUpdate {
        val rawNotesUrl = manifest.releaseNotesUrl?.takeIf { isTrustedInfoUrl(it) }
            ?: "https://noteelus.github.io/release-notes/#v${manifest.version}"
        val asset = manifest.assets[platform.platformKey.key]
        val canInstall = platform.supportsInAppInstall && asset != null && isTrustedDownloadUrl(asset.url)
        return AvailableUpdate(
            version = manifest.version,
            publishedAt = manifest.publishedAt,
            summary = manifest.summary?.takeIf { it.isNotBlank() },
            releaseNotesUrl = rawNotesUrl,
            asset = asset,
            canInstallInApp = canInstall,
        )
    }
}
