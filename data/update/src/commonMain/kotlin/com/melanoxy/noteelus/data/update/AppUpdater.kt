package com.melanoxy.noteelus.data.update

import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.isNewerVersion
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

private const val KEY_AUTO_CHECK = "update.autoCheck"
private const val KEY_BETA_CHANNEL = "update.betaChannel"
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
    val isBeta: Boolean = false,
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

    private val betaChannelFlow = MutableStateFlow(settings.boolean(KEY_BETA_CHANNEL) ?: false)
    val betaChannelEnabled: StateFlow<Boolean> = betaChannelFlow.asStateFlow()

    private val openDialogRequestsMutable = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openDialogRequests: SharedFlow<Unit> = openDialogRequestsMutable.asSharedFlow()

    fun requestOpenDialog() {
        openDialogRequestsMutable.tryEmit(Unit)
    }

    var onRequestAppExit: (() -> Unit)? = null

    private enum class PreDownloadAttach { Background, Foreground, Completed }

    private class InFlightPreDownload(
        val update: AvailableUpdate,
        val attach: MutableStateFlow<PreDownloadAttach> = MutableStateFlow(PreDownloadAttach.Background),
        val progress: MutableStateFlow<Pair<Long, Long?>>,
        val completedFilePath: MutableStateFlow<String?> = MutableStateFlow(null),
        var job: Job? = null,
    )

    private var activeJob: Job? = null
    private var activePreDownload: InFlightPreDownload? = null
    private var previousCancelledJob: Job? = null

    /** Checks once per [checkIntervalMillis] when automatic checks are enabled. */
    fun checkIfDue() {
        if (!enabled || !autoCheckFlow.value) return
        if (activeJob?.isActive == true) return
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

    fun setBetaChannelEnabled(betaEnabled: Boolean) {
        val changed = betaChannelFlow.value != betaEnabled
        betaChannelFlow.value = betaEnabled
        settings.setBoolean(KEY_BETA_CHANNEL, betaEnabled)
        if (changed && enabled) {
            val currentState = stateFlow.value
            if (currentState !is AppUpdateState.Downloading && currentState !is AppUpdateState.Installing) {
                launchCheck(silent = false)
            }
        }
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

        val inFlight = activePreDownload
        if (inFlight != null &&
            inFlight.update.version == update.version &&
            inFlight.job?.isActive == true &&
            inFlight.attach.compareAndSet(PreDownloadAttach.Background, PreDownloadAttach.Foreground)
        ) {
            activePreDownload = null
            activeJob = inFlight.job
            val (downloaded, total) = inFlight.progress.value
            stateFlow.update { existing ->
                if (existing is AppUpdateState.Downloading && existing.update.version == update.version) {
                    existing
                } else {
                    AppUpdateState.Downloading(update, downloaded, total)
                }
            }
            return
        }

        val completedPre = inFlight?.takeIf {
            it.update.version == update.version && it.attach.value == PreDownloadAttach.Completed
        }
        val prevPreToCancel = if (completedPre == null) inFlight?.job else null
        val prevActive = activeJob
        val prevCancelled = previousCancelledJob
        activePreDownload = null
        previousCancelledJob = null
        prevPreToCancel?.cancel()
        prevActive?.cancel()
        prevCancelled?.cancel()

        activeJob = scope.launch {
            prevPreToCancel?.join()
            prevActive?.join()
            prevCancelled?.join()

            if (completedPre != null) {
                completedPre.job?.join()
                val completedPath = completedPre.completedFilePath.value
                if (completedPath != null) {
                    launchDownloadedFile(update, completedPath)
                    return@launch
                }
            }

            var lastEmitMillis = 0L
            var lastEmitBytes = -PROGRESS_EMIT_STEP_BYTES
            val matchingDelta = findMatchingDelta(asset)
            var currentExpectedTotal: Long? = matchingDelta?.size ?: asset.size
            stateFlow.value = AppUpdateState.Downloading(update, 0L, currentExpectedTotal)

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

            handleForegroundDownloadResult(update, downloadResult)
        }
    }

    private suspend fun handleForegroundDownloadResult(update: AvailableUpdate, downloadResult: UpdateDownloadResult) {
        when (downloadResult) {
            is UpdateDownloadResult.Success -> launchDownloadedFile(update, downloadResult.filePath)
            UpdateDownloadResult.IntegrityMismatch -> {
                AppDiagnostics.recordError(
                    tag = "update",
                    event = "integrity_failed",
                    safeTrace = "NonFatal.update.integrity_failed\n\tat AppUpdater.handleForegroundDownloadResult(platform=${platform.platformKey.key},target=${update.version})",
                    reportToTelemetry = true,
                )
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

    fun installDownloaded() {
        val ready = stateFlow.value as? AppUpdateState.ReadyToInstall ?: return
        val prevActive = activeJob
        val prevCancelled = previousCancelledJob
        previousCancelledJob = null
        prevActive?.cancel()
        prevCancelled?.cancel()
        activeJob = scope.launch {
            prevActive?.join()
            prevCancelled?.join()
            launchDownloadedFile(ready.update, ready.localFilePath)
        }
    }

    fun cancelDownload() {
        val downloading = stateFlow.value as? AppUpdateState.Downloading ?: return
        val job = activeJob
        activeJob = null
        previousCancelledJob = job
        job?.cancel()
        stateFlow.value = AppUpdateState.Available(downloading.update, isDismissed = true)
    }

    private fun launchCheck(silent: Boolean) {
        val previousState = stateFlow.value
        val prevPre = activePreDownload?.job
        val prevActive = activeJob
        val prevCancelled = previousCancelledJob
        activePreDownload = null
        previousCancelledJob = null
        prevPre?.cancel()
        prevActive?.cancel()
        prevCancelled?.cancel()
        activeJob = scope.launch {
            prevActive?.join()
            if (!silent) {
                stateFlow.value = AppUpdateState.Checking
            }
            val channel = if (betaChannelFlow.value) UpdateChannel.Beta else UpdateChannel.Stable
            when (val result = fetcher.fetch(channel)) {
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
                                prevPre?.join()
                                prevCancelled?.join()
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
        val prevPre = activePreDownload?.job
        val prevCancelled = previousCancelledJob
        previousCancelledJob = null
        val matchingDelta = findMatchingDelta(asset)
        val initialTotal = matchingDelta?.size ?: asset.size
        val tracker = InFlightPreDownload(
            update = update,
            progress = MutableStateFlow(0L to initialTotal),
        )
        activePreDownload = tracker
        tracker.job = scope.launch {
            prevPre?.cancelAndJoin()
            prevCancelled?.cancelAndJoin()
            var lastEmitMillis = 0L
            var lastEmitBytes = -PROGRESS_EMIT_STEP_BYTES
            var currentExpectedTotal: Long? = initialTotal
            val downloadResult = try {
                downloadAssetWithDeltaFallback(
                    asset = asset,
                    targetVersion = update.version,
                    delta = matchingDelta,
                    onResetTotal = { newTotal ->
                        currentExpectedTotal = newTotal
                        lastEmitBytes = -PROGRESS_EMIT_STEP_BYTES
                        lastEmitMillis = 0L
                        tracker.progress.value = 0L to newTotal
                        if (tracker.attach.value == PreDownloadAttach.Foreground) {
                            stateFlow.value = AppUpdateState.Downloading(update, 0L, newTotal)
                        }
                    },
                ) { downloadedBytes, totalBytes ->
                    val effectiveTotal = totalBytes ?: currentExpectedTotal
                    tracker.progress.value = downloadedBytes to effectiveTotal
                    if (tracker.attach.value == PreDownloadAttach.Foreground) {
                        val currentMillis = now()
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
                }
            } catch (_: CancellationException) {
                if (activePreDownload === tracker) activePreDownload = null
                if (tracker.attach.value == PreDownloadAttach.Foreground) {
                    stateFlow.value = AppUpdateState.Available(update, isDismissed = true)
                }
                return@launch
            }

            if (tracker.attach.compareAndSet(PreDownloadAttach.Background, PreDownloadAttach.Completed)) {
                if (downloadResult is UpdateDownloadResult.Success) {
                    tracker.completedFilePath.value = downloadResult.filePath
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
                if (activePreDownload === tracker) activePreDownload = null
            } else {
                if (activePreDownload === tracker) activePreDownload = null
                handleForegroundDownloadResult(update, downloadResult)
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
            val deltaResult = platform.downloadDeltaToStaging(
                asset = asset,
                delta = delta,
                targetVersion = targetVersion,
                onProgress = onProgress,
            )
            when (deltaResult) {
                is UpdateDownloadResult.Success, UpdateDownloadResult.Cancelled -> return deltaResult
                null, is UpdateDownloadResult.Failed, UpdateDownloadResult.IntegrityMismatch -> {
                    if (deltaResult == UpdateDownloadResult.IntegrityMismatch) {
                        AppDiagnostics.recordError(
                            tag = "update",
                            event = "delta_integrity_failed",
                            safeTrace = "NonFatal.update.delta_integrity_failed\n\tat AppUpdater.downloadAssetWithDeltaFallback(platform=${platform.platformKey.key},target=$targetVersion)",
                            reportToTelemetry = true,
                        )
                    }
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
                AppDiagnostics.recordError(
                    tag = "update",
                    event = "install_failed",
                    safeTrace = "NonFatal.update.install_failed\n\tat AppUpdater.launchDownloadedFile(platform=${platform.platformKey.key},target=${update.version})",
                    reportToTelemetry = true,
                )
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
            isBeta = manifest.isBeta,
        )
    }
}
