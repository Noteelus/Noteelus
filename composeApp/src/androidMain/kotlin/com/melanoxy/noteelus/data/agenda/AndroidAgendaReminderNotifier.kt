package com.melanoxy.noteelus.data.agenda

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.melanoxy.noteelus.composeapp.R
import com.melanoxy.noteelus.core.common.getString
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_reminder_channel_desc
import noteelus.composeapp.generated.resources.agenda_reminder_channel_name
import java.util.concurrent.TimeUnit

const val AGENDA_REMINDER_CHANNEL_ID = "noteelus_agenda_reminders"
const val AGENDA_REMINDER_NEXT_WORK = "noteelus_agenda_reminder_next"
const val AGENDA_REMINDER_PERIODIC_WORK = "noteelus_agenda_reminder_periodic"

const val EXTRA_AGENDA_REMINDER_DATE = "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_DATE"
const val EXTRA_AGENDA_REMINDER_CALENDAR_ID = "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_CALENDAR_ID"
const val EXTRA_AGENDA_REMINDER_EVENT_ID = "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_EVENT_ID"
const val EXTRA_AGENDA_REMINDER_TASK_UUID = "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_TASK_UUID"
const val EXTRA_AGENDA_REMINDER_SUBTASK_ID = "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_SUBTASK_ID"

class AndroidAgendaReminderNotifier(context: Context) : AgendaReminderNotifier {
    private val appContext = context.applicationContext

    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
        if (!canPostNotifications()) return
        ensureChannel()
        val first = batch.items.firstOrNull()
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (first != null) {
                putExtra(EXTRA_AGENDA_REMINDER_DATE, first.dateIso)
                first.calendarId?.let { putExtra(EXTRA_AGENDA_REMINDER_CALENDAR_ID, it) }
                first.eventId?.let { putExtra(EXTRA_AGENDA_REMINDER_EVENT_ID, it) }
                first.taskUuid?.let { putExtra(EXTRA_AGENDA_REMINDER_TASK_UUID, it) }
                first.subtaskId?.let { putExtra(EXTRA_AGENDA_REMINDER_SUBTASK_ID, it) }
            }
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(appContext, (batch.id % Int.MAX_VALUE).toInt(), it, pendingFlags)
        }

        val notification = NotificationCompat.Builder(appContext, AGENDA_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_noteelus_agenda)
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()

        runCatching {
            val notifId = NOTIFICATION_ID_BASE + ((batch.id and 0x7FFF).toInt())
            NotificationManagerCompat.from(appContext).notify(notifId, notification)
        }
    }

    override suspend fun syncScheduled(
        upcoming: List<AgendaReminderItem>,
        nextTriggerEpochMs: Long?,
        titleProvider: suspend (AgendaReminderItem) -> String,
        bodyProvider: suspend (AgendaReminderItem) -> String,
    ) {
        runCatching {
            val wm = WorkManager.getInstance(appContext)
            if (nextTriggerEpochMs != null) {
                val delayMs = (nextTriggerEpochMs - System.currentTimeMillis()).coerceAtLeast(60_000L)
                val oneTime = OneTimeWorkRequestBuilder<AgendaReminderWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                wm.enqueueUniqueWork(
                    AGENDA_REMINDER_NEXT_WORK,
                    ExistingWorkPolicy.REPLACE,
                    oneTime,
                )
            } else {
                wm.cancelUniqueWork(AGENDA_REMINDER_NEXT_WORK)
            }
            val periodic = PeriodicWorkRequestBuilder<AgendaReminderWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                AGENDA_REMINDER_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic,
            )
        }
    }

    override fun cancelScheduled() {
        runCatching {
            val wm = WorkManager.getInstance(appContext)
            wm.cancelUniqueWork(AGENDA_REMINDER_NEXT_WORK)
            wm.cancelUniqueWork(AGENDA_REMINDER_PERIODIC_WORK)
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    private suspend fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val name = runCatching { getString(Res.string.agenda_reminder_channel_name) }.getOrDefault("Agenda reminders")
        val desc = runCatching { getString(Res.string.agenda_reminder_channel_desc) }.getOrDefault("")
        val channel = NotificationChannel(
            AGENDA_REMINDER_CHANNEL_ID,
            name,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = desc
        }
        manager.createNotificationChannel(channel)
    }

    private companion object {
        const val NOTIFICATION_ID_BASE = 41_000
    }
}
