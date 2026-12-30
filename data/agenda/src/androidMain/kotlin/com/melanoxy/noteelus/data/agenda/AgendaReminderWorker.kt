package com.melanoxy.noteelus.data.agenda

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import kotlinx.coroutines.CancellationException
import org.koin.mp.KoinPlatform

/**
 * Evaluates due Noteelus Agenda reminders (day-before & same-day) in the background on Android
 * even when the app is minimized or closed. Instantiated by WorkManager after MainApplication initializes Koin.
 */
class AgendaReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = KoinPlatform.getKoinOrNull() ?: return Result.success()
        val service = koin.getOrNull<AgendaReminderService>() ?: return Result.success()
        return try {
            service.checkNow()
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                AppDiagnostics.recordError(
                    tag = "agenda",
                    event = "reminder_worker_failed",
                    throwable = e,
                    reportToTelemetry = true,
                )
                Result.success()
            }
        }
    }

    private companion object {
        const val MAX_RETRY_ATTEMPTS = 3
    }
}
