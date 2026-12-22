package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.di.NOTIFICATIONS_SWITCH
import com.melanoxy.noteelus.di.UPDATE_SWITCH
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.awt.GraphicsEnvironment
import java.util.concurrent.TimeUnit

internal const val MAC_REMINDER_ID_PREFIX = "noteelus.agenda.reminder."
internal const val MAC_REMINDER_THREAD_ID = "com.melanoxy.noteelus.agenda"
internal const val MAC_MAX_INDIVIDUAL_PER_BATCH = 4
internal const val MAC_MAX_PENDING_REMINDERS = 48
internal const val MAC_SCHEDULED_GRACE_SEC = 15.0

private val macPayloadJson = Json { ignoreUnknownKeys = true }

internal data class MacReminderNotificationSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val threadId: String,
    val payloadJson: String,
    val playSound: Boolean,
)

internal fun encodeMacClickPayload(item: AgendaReminderItem): String =
    macPayloadJson.encodeToString(
        MacNotificationClickPayload(
            dateIso = item.dateIso,
            calendarId = item.calendarId,
            eventId = item.eventId,
            taskUuid = item.taskUuid,
            subtaskId = item.subtaskId,
        )
    )

internal fun decodeMacClickPayload(rawJson: String?): MacNotificationClickPayload =
    MacNotificationNative.decodePayload(rawJson)

private suspend fun formatMacItemText(
    item: AgendaReminderItem,
    strings: AgendaReminderStrings,
): Triple<String, String, String> {
    val title = item.title.take(120)
    val stageLabel = strings.stageLabel(item.stage)
    val stageWithTime = if (!item.timeLabel.isNullOrBlank()) {
        "$stageLabel · ${item.timeLabel}"
    } else {
        stageLabel
    }
    val rawSub = item.subtitle?.trim()?.takeIf { it.isNotEmpty() }
    return if (rawSub != null) {
        Triple(title, stageWithTime.take(120), rawSub.take(240))
    } else {
        Triple(title, "", stageWithTime.take(240))
    }
}

internal suspend fun buildMacBatchNotifications(
    batch: AgendaReminderBatch,
    strings: AgendaReminderStrings,
): List<MacReminderNotificationSpec> {
    val items = batch.items
    if (items.isEmpty()) return emptyList()

    val individualItems = if (items.size <= MAC_MAX_INDIVIDUAL_PER_BATCH) items else items.take(3)
    val specs = mutableListOf<MacReminderNotificationSpec>()

    individualItems.forEachIndexed { index, item ->
        val (title, subtitle, body) = formatMacItemText(item, strings)
        specs += MacReminderNotificationSpec(
            id = "$MAC_REMINDER_ID_PREFIX${item.key}",
            title = title,
            subtitle = subtitle,
            body = body,
            threadId = MAC_REMINDER_THREAD_ID,
            payloadJson = encodeMacClickPayload(item),
            playSound = index == 0,
        )
    }

    if (items.size > MAC_MAX_INDIVIDUAL_PER_BATCH) {
        val remaining = items.drop(3)
        val lines = remaining.map { item ->
            val stageLabel = strings.stageLabel(item.stage)
            val timePart = item.timeLabel?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            "$stageLabel$timePart · ${item.title}"
        }
        specs += MacReminderNotificationSpec(
            id = "${MAC_REMINDER_ID_PREFIX}more.${batch.id}",
            title = strings.moreCount(remaining.size).take(120),
            subtitle = "",
            body = lines.joinToString("\n").take(240),
            threadId = MAC_REMINDER_THREAD_ID,
            payloadJson = encodeMacClickPayload(remaining.first()),
            playSound = false,
        )
    }

    return specs
}

internal suspend fun buildMacScheduledPayloads(
    upcoming: List<AgendaReminderItem>,
    nowMs: Long,
    strings: AgendaReminderStrings,
): List<MacScheduledNotificationPayload> {
    val seenTriggerEpochs = HashSet<Long>()
    val result = mutableListOf<MacScheduledNotificationPayload>()
    for (item in upcoming) {
        if (result.size >= MAC_MAX_PENDING_REMINDERS) break
        val delaySec = (item.triggerEpochMs - nowMs) / 1000.0
        if (delaySec < 5.0) continue
        val (title, subtitle, body) = formatMacItemText(item, strings)
        val playSound = seenTriggerEpochs.add(item.triggerEpochMs)
        result += MacScheduledNotificationPayload(
            id = "$MAC_REMINDER_ID_PREFIX${item.key}",
            title = title,
            subtitle = subtitle,
            body = body,
            threadId = MAC_REMINDER_THREAD_ID,
            payload = encodeMacClickPayload(item),
            delaySec = delaySec + MAC_SCHEDULED_GRACE_SEC,
            sound = playSound,
        )
    }
    return result
}

class DesktopAgendaReminderNotifier(
    private val strings: AgendaReminderStrings = ResourceAgendaReminderStrings,
) : AgendaReminderNotifier {

    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
        if (isNotificationsDisabled()) return
        withContext(Dispatchers.IO) {
            runCatching {
                when (PlatformUtil.current) {
                    Platform.MacOS -> sendMacNotification(batch)
                    Platform.Linux -> sendLinuxNotification(title, body)
                    Platform.Windows -> sendWindowsNotification(title, body)
                    else -> Unit
                }
            }
        }
    }

    override suspend fun syncScheduled(
        upcoming: List<AgendaReminderItem>,
        nextTriggerEpochMs: Long?,
        titleProvider: suspend (AgendaReminderItem) -> String,
        bodyProvider: suspend (AgendaReminderItem) -> String,
    ) {
        if (isNotificationsDisabled()) return
        if (PlatformUtil.current != Platform.MacOS || !MacNotificationNative.isAvailable()) return
        withContext(Dispatchers.IO) {
            runCatching {
                MacNotificationNative.requestAuthorizationIfNeeded()
                val payloads = buildMacScheduledPayloads(upcoming, System.currentTimeMillis(), strings)
                MacNotificationNative.syncScheduled(MAC_REMINDER_ID_PREFIX, payloads)
            }
        }
    }

    override fun cancelScheduled() {
        if (PlatformUtil.current != Platform.MacOS || !MacNotificationNative.isAvailable()) return
        runCatching {
            MacNotificationNative.removePendingWithPrefix(MAC_REMINDER_ID_PREFIX)
        }
    }

    private fun isNotificationsDisabled(): Boolean =
        System.getProperty(NOTIFICATIONS_SWITCH) == "off" ||
            System.getProperty(UPDATE_SWITCH) == "off" ||
            GraphicsEnvironment.isHeadless()

    private suspend fun sendMacNotification(batch: AgendaReminderBatch) {
        if (!MacNotificationNative.isAvailable()) return
        MacNotificationNative.removePendingIds(batch.items.map { "$MAC_REMINDER_ID_PREFIX${it.key}" })
        val specs = buildMacBatchNotifications(batch, strings)
        for (spec in specs) {
            MacNotificationNative.deliver(
                identifier = spec.id,
                title = spec.title,
                subtitle = spec.subtitle,
                body = spec.body,
                threadId = spec.threadId,
                payloadJson = spec.payloadJson,
                playSound = spec.playSound,
            )
        }
    }

    private fun sendLinuxNotification(title: String, body: String) {
        val process = ProcessBuilder(
            "notify-send",
            "--app-name=Noteelus",
            "--",
            title.take(120),
            body.take(280),
        ).redirectErrorStream(true).start()
        process.waitFor(5, TimeUnit.SECONDS)
    }

    private fun sendWindowsNotification(title: String, body: String) {
        // Read strings from environment variables inside PowerShell to prevent any command/quote injection.
        val d = '$'
        val script = """
            [Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null
            [Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] | Out-Null
            ${d}template = [Windows.UI.Notifications.ToastTemplateType]::ToastText02
            ${d}xml = [Windows.UI.Notifications.ToastNotificationManager]::GetTemplateContent(${d}template)
            ${d}nodes = ${d}xml.GetElementsByTagName("text")
            ${d}nodes.Item(0).AppendChild(${d}xml.CreateTextNode(${d}env:NOTEELUS_REMINDER_TITLE)) | Out-Null
            ${d}nodes.Item(1).AppendChild(${d}xml.CreateTextNode(${d}env:NOTEELUS_REMINDER_BODY)) | Out-Null
            ${d}toast = [Windows.UI.Notifications.ToastNotification]::new(${d}xml)
            [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier("Noteelus").Show(${d}toast)
        """.trimIndent()
        val pb = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-WindowStyle", "Hidden",
            "-Command", script,
        ).redirectErrorStream(true)
        pb.environment()["NOTEELUS_REMINDER_TITLE"] = title.take(120)
        pb.environment()["NOTEELUS_REMINDER_BODY"] = body.replace("\n", " · ").take(240)
        val process = pb.start()
        process.waitFor(6, TimeUnit.SECONDS)
    }
}
