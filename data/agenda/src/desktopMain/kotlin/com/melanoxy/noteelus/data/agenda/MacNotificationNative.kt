package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.platform.MacCaptureNativeLoader
import com.melanoxy.noteelus.core.platform.NoteelusCaptureLib
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.awt.GraphicsEnvironment

@Serializable
data class MacNotificationClickPayload(
    val dateIso: String? = null,
    val calendarId: String? = null,
    val eventId: String? = null,
    val taskUuid: String? = null,
    val subtaskId: String? = null,
)

@Serializable
internal data class MacScheduledNotificationPayload(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val body: String,
    val threadId: String,
    val payload: String,
    val delaySec: Double,
    val sound: Boolean,
)

object MacNotificationNative {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var activeClickCallback: NoteelusCaptureLib.NotifClickCallback? = null

    private fun loadedLibOrNull(): NoteelusCaptureLib? {
        if (GraphicsEnvironment.isHeadless()) return null
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("mac" !in os) return null
        return MacCaptureNativeLoader.lib
    }

    fun isAvailable(): Boolean =
        runCatching { loadedLibOrNull()?.ncap_notif_available() == 1 }.getOrDefault(false)

    fun isExplicitlyDenied(): Boolean =
        runCatching { loadedLibOrNull()?.ncap_notif_auth_status() == 1 }.getOrDefault(false)

    fun shouldSuppressDesktopToast(): Boolean =
        isAvailable() && !isExplicitlyDenied()

    fun installEarly() {
        val lib = loadedLibOrNull() ?: return
        if (runCatching { lib.ncap_notif_available() == 1 }.getOrDefault(false)) {
            runCatching { lib.ncap_notif_install(activeClickCallback) }
        }
    }

    fun setClickHandler(handler: ((MacNotificationClickPayload) -> Unit)?) {
        val lib = loadedLibOrNull() ?: return
        if (!runCatching { lib.ncap_notif_available() == 1 }.getOrDefault(false)) {
            activeClickCallback = null
            return
        }
        if (handler == null) {
            activeClickCallback = null
            runCatching { lib.ncap_notif_install(null) }
            return
        }
        val callback = NoteelusCaptureLib.NotifClickCallback { payloadJsonUtf8 ->
            val parsed = decodePayload(payloadJsonUtf8)
            handler(parsed)
        }
        activeClickCallback = callback
        runCatching { lib.ncap_notif_install(callback) }
    }

    fun requestAuthorizationIfNeeded() {
        val lib = loadedLibOrNull() ?: return
        if (runCatching { lib.ncap_notif_available() == 1 }.getOrDefault(false)) {
            runCatching { lib.ncap_notif_request_auth() }
        }
    }

    fun deliver(
        identifier: String,
        title: String,
        subtitle: String = "",
        body: String,
        threadId: String,
        payloadJson: String,
        playSound: Boolean,
        delaySeconds: Double = 0.0,
    ): Boolean {
        val lib = loadedLibOrNull() ?: return false
        return runCatching {
            lib.ncap_notif_deliver(
                identifierUtf8 = identifier,
                titleUtf8 = title,
                subtitleUtf8 = subtitle,
                bodyUtf8 = body,
                threadIdUtf8 = threadId,
                payloadJsonUtf8 = payloadJson,
                playSound = if (playSound) 1 else 0,
                delaySeconds = delaySeconds,
            ) == 1
        }.getOrDefault(false)
    }

    fun removePendingIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val lib = loadedLibOrNull() ?: return
        val joined = ids.filter { it.isNotBlank() }.joinToString("\n")
        if (joined.isEmpty()) return
        runCatching { lib.ncap_notif_remove_pending_ids(joined) }
    }

    fun removePendingWithPrefix(prefix: String) {
        if (prefix.isEmpty()) return
        val lib = loadedLibOrNull() ?: return
        runCatching { lib.ncap_notif_remove_pending_with_prefix(prefix) }
    }

    internal fun syncScheduled(
        prefix: String,
        items: List<MacScheduledNotificationPayload>,
    ): Boolean {
        if (prefix.isEmpty()) return false
        val lib = loadedLibOrNull() ?: return false
        val encoded = json.encodeToString(items)
        return runCatching { lib.ncap_notif_sync_scheduled(prefix, encoded) == 1 }.getOrDefault(false)
    }

    internal fun decodePayload(rawJson: String?): MacNotificationClickPayload {
        if (rawJson.isNullOrBlank()) return MacNotificationClickPayload()
        return runCatching {
            json.decodeFromString<MacNotificationClickPayload>(rawJson)
        }.getOrDefault(MacNotificationClickPayload())
    }
}
