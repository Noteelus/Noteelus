package com.melanoxy.noteelus.data.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import kotlinx.coroutines.CancellationException
import org.koin.mp.KoinPlatform

// Runs pending Google Drive syncs after the Android app leaves the foreground or its process is
// killed. Instantiated by WorkManager after MainApplication.onCreate() initializes Koin.
class DriveSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = KoinPlatform.getKoinOrNull() ?: return Result.success()
        val driveSync = koin.getOrNull<DriveSync>() ?: return Result.success()
        val driveAuth = koin.getOrNull<DriveAuth>()
        if (driveAuth != null) {
            val anySignedIn = driveAuth.account.value is DriveAccount.SignedIn ||
                driveAuth.secondaryAccounts.value.any { it.account is DriveAccount.SignedIn }
            if (!anySignedIn) return Result.success()
        }
        val includeFiles = inputData.getBoolean(KEY_INCLUDE_FILES, true)
        return try {
            var outcome = driveSync.flushForBackground(includeFiles = includeFiles)
            if (outcome == BackgroundSyncOutcome.Done && driveSync.hasPendingWork()) {
                outcome = driveSync.flushForBackground(includeFiles = includeFiles)
            }
            if (outcome == BackgroundSyncOutcome.Retry && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_INCLUDE_FILES = "includeFiles"
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
