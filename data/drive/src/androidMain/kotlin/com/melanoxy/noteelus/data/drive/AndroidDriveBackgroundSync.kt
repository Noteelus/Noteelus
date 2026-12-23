package com.melanoxy.noteelus.data.drive

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

const val DRIVE_SYNC_WORK_NAME = "noteelus_drive_background_sync"

// Schedules a unique network-constrained WorkManager job so edits and attachment uploads started
// right before backgrounding or swiping Noteelus away still finish on Google Drive.
class AndroidDriveBackgroundSync(context: Context) : DriveBackgroundSync {
    private val appContext = context.applicationContext

    override fun schedulePendingSync(includeFiles: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val builder = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(DriveSyncWorker.KEY_INCLUDE_FILES to includeFiles))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        runCatching {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                DRIVE_SYNC_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                builder.build(),
            )
        }
    }

    override fun cancelPendingSync() {
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(DRIVE_SYNC_WORK_NAME)
        }
    }
}
