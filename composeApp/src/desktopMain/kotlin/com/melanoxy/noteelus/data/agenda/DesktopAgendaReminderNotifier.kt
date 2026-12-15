package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.di.NOTIFICATIONS_SWITCH
import com.melanoxy.noteelus.di.UPDATE_SWITCH
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.Platform
import com.melanoxy.noteelus.ui.components.fileKit.core.platform.util.PlatformUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.GraphicsEnvironment
import java.util.concurrent.TimeUnit

class DesktopAgendaReminderNotifier : AgendaReminderNotifier {

    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
        if (isNotificationsDisabled()) return
        withContext(Dispatchers.IO) {
            runCatching {
                when (PlatformUtil.current) {
                    Platform.MacOS -> sendMacNotification(title, body)
                    Platform.Linux -> sendLinuxNotification(title, body)
                    Platform.Windows -> sendWindowsNotification(title, body)
                    else -> Unit
                }
            }
        }
    }

    private fun isNotificationsDisabled(): Boolean =
        System.getProperty(NOTIFICATIONS_SWITCH) == "off" ||
            System.getProperty(UPDATE_SWITCH) == "off" ||
            GraphicsEnvironment.isHeadless()

    private fun sendMacNotification(title: String, body: String) {
        val compactBody = body.replace("\n", " · ").take(240)
        val process = ProcessBuilder(
            "osascript",
            "-e", "on run argv",
            "-e", "display notification (item 1 of argv) with title (item 2 of argv)",
            "-e", "end run",
            "--",
            compactBody,
            title.take(120),
        ).redirectErrorStream(true).start()
        process.waitFor(5, TimeUnit.SECONDS)
    }

    private fun sendLinuxNotification(title: String, body: String) {
        val process = ProcessBuilder(
            "notify-send",
            "--app-name=Noteelus",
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
