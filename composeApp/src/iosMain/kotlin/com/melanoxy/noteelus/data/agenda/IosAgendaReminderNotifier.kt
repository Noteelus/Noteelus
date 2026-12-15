package com.melanoxy.noteelus.data.agenda

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter

private const val IOS_REMINDER_ID_PREFIX = "noteelus.agenda.reminder."
private const val IOS_MAX_PENDING_REMINDERS = 48

class IosAgendaReminderNotifier : AgendaReminderNotifier {
    private var requestedAuth = false

    private fun ensureAuthorization() {
        if (requestedAuth) return
        requestedAuth = true
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val options = UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge
        center.requestAuthorizationWithOptions(options) { _, _ -> }
    }

    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
        ensureAuthorization()
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(body)
            setSound(UNNotificationSound.defaultSound)
        }
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(1.0, repeats = false)
        val req = UNNotificationRequest.requestWithIdentifier(
            identifier = "${IOS_REMINDER_ID_PREFIX}now.${batch.id}",
            content = content,
            trigger = trigger,
        )
        center.addNotificationRequest(req) { _ -> }
    }

    override suspend fun syncScheduled(
        upcoming: List<AgendaReminderItem>,
        nextTriggerEpochMs: Long?,
        titleProvider: suspend (AgendaReminderItem) -> String,
        bodyProvider: suspend (AgendaReminderItem) -> String,
    ) {
        if (upcoming.isNotEmpty()) ensureAuthorization()
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val nowSec = NSDate().timeIntervalSince1970
        val prepared = upcoming
            .take(IOS_MAX_PENDING_REMINDERS)
            .mapNotNull { item ->
                val delaySec = (item.triggerEpochMs / 1000.0) - nowSec
                if (delaySec < 5.0) null
                else Triple(item, titleProvider(item), bodyProvider(item)) to delaySec
            }

        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            val staleIds = requests.orEmpty()
                .mapNotNull { (it as? UNNotificationRequest)?.identifier }
                .filter { it.startsWith(IOS_REMINDER_ID_PREFIX) }
            if (staleIds.isNotEmpty()) {
                center.removePendingNotificationRequestsWithIdentifiers(staleIds)
            }
            for ((triple, delaySec) in prepared) {
                val (item, title, body) = triple
                val content = UNMutableNotificationContent().apply {
                    setTitle(title)
                    setBody(body)
                    setSound(UNNotificationSound.defaultSound)
                }
                val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(delaySec, repeats = false)
                val req = UNNotificationRequest.requestWithIdentifier(
                    identifier = "$IOS_REMINDER_ID_PREFIX${item.key}",
                    content = content,
                    trigger = trigger,
                )
                center.addNotificationRequest(req) { _ -> }
            }
        }
    }

    override fun cancelScheduled() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            val ids = requests.orEmpty()
                .mapNotNull { (it as? UNNotificationRequest)?.identifier }
                .filter { it.startsWith(IOS_REMINDER_ID_PREFIX) }
            if (ids.isNotEmpty()) {
                center.removePendingNotificationRequestsWithIdentifiers(ids)
            }
        }
    }
}
