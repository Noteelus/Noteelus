package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.parseSemVer
import com.melanoxy.noteelus.core.common.getAppVersion
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.Clock

const val CRASH_EVENTS_FIREBASE_PROJECT = "noteelus-community"
const val DEFAULT_CRASH_EVENTS_COMMIT_URL =
    "https://firestore.googleapis.com/v1/projects/$CRASH_EVENTS_FIREBASE_PROJECT/databases/(default)/documents:commit"
const val KEY_AUTO_SEND_CRASH_REPORTS = "crash.autoSend"
const val KEY_CRASH_DAILY_BUCKET = "crash.sentDailyBucket"
const val KEY_DIAGNOSTIC_DAILY_BUCKET = "crash.diagSentDailyBucket"
const val MAX_CRASH_EVENTS_PER_DAY = 5
const val MAX_DIAGNOSTIC_EVENTS_PER_DAY = 5
const val MAX_CRASH_EVENT_TRACE_CHARS = 3900

private const val MAX_VERSION_CHARS = 32
private const val MAX_SYSTEM_CHARS = 140
private const val MAX_EXCEPTION_CLASS_CHARS = 180
private const val MAX_DIAG_TOKEN_CHARS = 40
private const val LATEST_VERSION_CACHE_SUCCESS_MS = 6L * 60L * 60L * 1000L
private const val LATEST_VERSION_CACHE_FAILURE_MS = 5L * 60L * 1000L
private const val CRASH_CONNECT_TIMEOUT_MILLIS = 8_000L
private const val CRASH_SOCKET_TIMEOUT_MILLIS = 10_000L
private const val CRASH_REQUEST_TIMEOUT_MILLIS = 12_000L

private val EVENT_ID_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"
private val CRASH_ISO_LINE = Regex("^\\d{4}-\\d{2}-\\d{2}T\\S+.*")
private val CRASH_HEADER_LINE = Regex("^Noteelus\\s+([^\\s—-]+)(?:\\s+[—-]\\s+(.+))?$")
private val CRASH_CLASS_LINE = Regex("^\\s*(?:Caused by: |Suppressed: )?([A-Za-z_][\\w$]*(?:\\.[A-Za-z_][\\w$]*)*)(?::.*)?$")
private val SAFE_DIAG_TOKEN = Regex("[^A-Za-z0-9_-]+")

data class DiagnosticEvent(
    val tag: String,
    val event: String,
    val throwable: Throwable? = null,
    val safeTrace: String? = null,
)

data class CrashEventPayload(
    val fingerprint: String,
    val version: String,
    val platform: String,
    val system: String,
    val exceptionClass: String,
    val stackTrace: String,
)

fun interface CrashEventSender {
    suspend fun send(payload: CrashEventPayload): Boolean
}

object NoOpCrashEventSender : CrashEventSender {
    override suspend fun send(payload: CrashEventPayload): Boolean = false
}

enum class CrashAutoSendOutcome {
    Disabled,
    InvalidReport,
    OutdatedVersion,
    DuplicateToday,
    RateLimited,
    Sent,
    Failed,
}

fun crashEventHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureCrashEventClient() }

fun <T : HttpClientEngineConfig> crashEventHttpClient(engineFactory: HttpClientEngineFactory<T>): HttpClient =
    HttpClient(engineFactory) { configureCrashEventClient() }

private fun <T : HttpClientEngineConfig> HttpClientConfig<T>.configureCrashEventClient() {
    followRedirects = false
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = CRASH_CONNECT_TIMEOUT_MILLIS
        socketTimeoutMillis = CRASH_SOCKET_TIMEOUT_MILLIS
        requestTimeoutMillis = CRASH_REQUEST_TIMEOUT_MILLIS
    }
}

/**
 * Extracts a privacy-safe crash event payload from a local pending-crash log entry.
 *
 * Exception messages are ALWAYS stripped via [withoutMessages], even if no encrypted container was
 * open at the time of the crash, so note text, file paths, or tokens are never sent.
 */
fun buildCrashEventPayload(
    report: String,
    currentVersion: String = getAppVersion(),
    systemSummary: String = crashSystemSummary(),
): CrashEventPayload? {
    val trimmed = report.trim()
    if (trimmed.isEmpty()) return null

    val lines = trimmed.lines()
    var loggedVersion: String? = null
    var loggedSystem: String? = null
    var traceStartIndex = 0

    for ((idx, rawLine) in lines.withIndex()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        if (CRASH_ISO_LINE.matches(line)) {
            traceStartIndex = idx + 1
            continue
        }
        val headerMatch = CRASH_HEADER_LINE.matchEntire(line)
        if (headerMatch != null) {
            if (loggedVersion == null) loggedVersion = headerMatch.groupValues[1].trim().takeIf { it.isNotEmpty() }
            if (loggedSystem == null) loggedSystem = headerMatch.groupValues[2].trim().takeIf { it.isNotEmpty() }
            traceStartIndex = idx + 1
            continue
        }
        break
    }

    val version = (loggedVersion ?: extractCrashLogVersion(trimmed, keepEnd = false) ?: currentVersion)
        .trim()
        .ifEmpty { "?" }
        .take(MAX_VERSION_CHARS)

    val system = (loggedSystem ?: systemSummary)
        .trim()
        .ifEmpty { "?" }
        .take(MAX_SYSTEM_CHARS)

    val platform = detectCrashPlatform(system)

    val rawTrace = lines.drop(traceStartIndex).joinToString("\n").trim()
    if (rawTrace.isEmpty()) return null

    // No message, and of an iPad's frames only what says where in the code: no address, no folder
    val sanitizedTrace = withoutMessages(rawTrace).lineSequence().joinToString("\n", transform = ::nativeFrameToSend).trim()
    val firstExceptionClass = extractFirstExceptionClass(sanitizedTrace)
        ?: extractFirstExceptionClass(rawTrace)
        ?: "UnknownException"
    val exceptionClass = firstExceptionClass.take(MAX_EXCEPTION_CLASS_CHARS)

    val finalTrace = (sanitizedTrace.ifBlank { exceptionClass }).take(MAX_CRASH_EVENT_TRACE_CHARS)
    val fingerprint = computeCrashFingerprint(exceptionClass, finalTrace)

    return CrashEventPayload(
        fingerprint = fingerprint,
        version = version,
        platform = platform,
        system = system,
        exceptionClass = exceptionClass,
        stackTrace = finalTrace,
    )
}

/**
 * Extracts a privacy-safe non-fatal diagnostic payload compatible with the `crashEvents` schema.
 *
 * Exception messages and native addresses/paths are always stripped via [withoutMessages] and
 * [nativeFrameToSend]; caller-supplied `details` are never accepted or sent.
 */
fun buildDiagnosticEventPayload(
    event: DiagnosticEvent,
    currentVersion: String = getAppVersion(),
    systemSummary: String = crashSystemSummary(),
): CrashEventPayload? {
    val safeTag = sanitizeDiagToken(event.tag) ?: return null
    val safeEvent = sanitizeDiagToken(event.event) ?: return null

    val rawTrace = when {
        event.throwable != null -> event.throwable.stackTraceToString()
        !event.safeTrace.isNullOrBlank() -> event.safeTrace
        else -> ""
    }
    val sanitizedTrace = if (rawTrace.isNotBlank()) {
        withoutMessages(rawTrace).lineSequence().joinToString("\n", transform = ::nativeFrameToSend).trim()
    } else {
        ""
    }
    val throwableClass = if (event.throwable != null) {
        extractFirstExceptionClass(sanitizedTrace) ?: extractFirstExceptionClass(rawTrace)
    } else {
        null
    }

    val baseClass = "NonFatal.$safeTag.$safeEvent"
    val exceptionClass = (if (throwableClass != null) "$baseClass ($throwableClass)" else baseClass)
        .take(MAX_EXCEPTION_CLASS_CHARS)
    val finalTrace = (sanitizedTrace.ifBlank { exceptionClass }).take(MAX_CRASH_EVENT_TRACE_CHARS)

    val version = currentVersion.trim().ifEmpty { "?" }.take(MAX_VERSION_CHARS)
    val system = systemSummary.trim().ifEmpty { "?" }.take(MAX_SYSTEM_CHARS)
    val platform = detectCrashPlatform(system)
    val fingerprint = computeCrashFingerprint(exceptionClass, finalTrace)

    return CrashEventPayload(
        fingerprint = fingerprint,
        version = version,
        platform = platform,
        system = system,
        exceptionClass = exceptionClass,
        stackTrace = finalTrace,
    )
}

private fun sanitizeDiagToken(raw: String): String? =
    raw.trim()
        .replace(SAFE_DIAG_TOKEN, "_")
        .trim('_')
        .take(MAX_DIAG_TOKEN_CHARS)
        .takeIf { it.isNotEmpty() }

internal fun detectCrashPlatform(system: String): String {
    val s = system.lowercase()
    return when {
        "android" in s -> "android"
        "ios" in s || "iphone" in s || "ipad" in s -> "ios"
        "mac" in s || "darwin" in s || "os x" in s -> "macos"
        "win" in s -> "windows"
        "linux" in s || "ubuntu" in s || "fedora" in s || "arch" in s -> "linux"
        "web" in s || "wasm" in s || "browser" in s -> "web"
        else -> "other"
    }
}

private fun extractFirstExceptionClass(text: String): String? {
    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("at ") || line.startsWith("... ")) continue
        val className = CRASH_CLASS_LINE.matchEntire(line)?.groupValues?.get(1) ?: continue
        val looksLikeThrowable = '.' in className ||
            className.endsWith("Exception") ||
            className.endsWith("Error") ||
            className.endsWith("Throwable")
        if (looksLikeThrowable) return className
    }
    return null
}

private fun computeCrashFingerprint(exceptionClass: String, sanitizedTrace: String): String {
    val topFrames = sanitizedTrace.lineSequence()
        .map { it.trim() }
        .filter(::isFrameToSend)
        .dropWhile(::isNativeThrowPreamble)
        .take(5)
        .toList()

    var h = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
    val prime = 0x100000001b3L
    fun mix(s: String) {
        for (ch in s) {
            h = (h xor ch.code.toLong()) * prime
        }
        h = (h xor 0x1fL) * prime
    }

    mix(exceptionClass)
    for (frame in topFrames) mix(frame)

    val hex = "0123456789abcdef"
    return buildString(16) {
        for (shift in 60 downTo 0 step 4) {
            append(hex[((h ushr shift) and 0xfL).toInt()])
        }
    }
}

internal fun randomCrashEventId(length: Int = 24): String {
    return buildString(length) {
        repeat(length) {
            append(EVENT_ID_CHARS[Random.nextInt(EVENT_ID_CHARS.length)])
        }
    }
}

class KtorCrashEventSender(
    private val client: HttpClient,
    private val commitUrl: String = DEFAULT_CRASH_EVENTS_COMMIT_URL,
    private val projectId: String = CRASH_EVENTS_FIREBASE_PROJECT,
    private val idGenerator: () -> String = { randomCrashEventId(24) },
) : CrashEventSender {

    override suspend fun send(payload: CrashEventPayload): Boolean {
        val eventId = idGenerator()
        val docName = "projects/$projectId/databases/(default)/documents/crashEvents/$eventId"
        val bodyJson = buildJsonObject {
            put("writes", buildJsonArray {
                add(buildJsonObject {
                    put("update", buildJsonObject {
                        put("name", docName)
                        put("fields", buildJsonObject {
                            put("fingerprint", stringField(payload.fingerprint))
                            put("version", stringField(payload.version))
                            put("platform", stringField(payload.platform))
                            put("system", stringField(payload.system))
                            put("exceptionClass", stringField(payload.exceptionClass))
                            put("stackTrace", stringField(payload.stackTrace))
                        })
                    })
                    put("currentDocument", buildJsonObject {
                        put("exists", false)
                    })
                    put("updateTransforms", buildJsonArray {
                        add(buildJsonObject {
                            put("fieldPath", "createdAt")
                            put("setToServerValue", "REQUEST_TIME")
                        })
                    })
                })
            })
        }.toString()

        return try {
            val response = client.post(commitUrl) {
                contentType(ContentType.Application.Json)
                setBody(bodyJson)
            }
            response.status.isSuccess()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun stringField(value: String) = buildJsonObject {
        put("stringValue", value)
    }
}

/**
 * Coordinates automatic anonymous crash and non-fatal diagnostic event reporting (opt-out in
 * Settings -> About). Strictly gates sends to the latest stable version when a
 * [latestVersionProvider] is supplied, deduplicates by fingerprint per UTC day, and caps fatal
 * crashes ([MAX_CRASH_EVENTS_PER_DAY]) and non-fatal diagnostics ([MAX_DIAGNOSTIC_EVENTS_PER_DAY])
 * in separate daily buckets so diagnostics never starve fatal crash reports. Never writes to
 * [settings] on construction.
 */
class CrashEventReporter(
    private val sender: CrashEventSender,
    private val settings: DeviceSettings,
    val isAvailable: Boolean = true,
    private val sendingEnabled: Boolean = true,
    private val currentVersion: () -> String = { getAppVersion() },
    private val systemSummary: () -> String = { crashSystemSummary() },
    private val todayUtc: () -> String = { Clock.System.now().toString().take(10) },
    private val latestVersionProvider: (suspend () -> String?)? = null,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _autoSendEnabled = MutableStateFlow(settings.boolean(KEY_AUTO_SEND_CRASH_REPORTS) ?: true)
    val autoSendEnabled: StateFlow<Boolean> = _autoSendEnabled.asStateFlow()

    val isSendingAllowed: Boolean
        get() = isAvailable && sendingEnabled && _autoSendEnabled.value

    private val sendMutex = Mutex()
    private var cachedLatestVersion: String? = null
    private var cachedLatestExpiresAtMs: Long = Long.MIN_VALUE
    private var seenDiagDay: String? = null
    private val seenDiagFingerprints = mutableSetOf<String>()

    fun setAutoSendEnabled(enabled: Boolean) {
        settings.setBoolean(KEY_AUTO_SEND_CRASH_REPORTS, enabled)
        _autoSendEnabled.value = enabled
    }

    suspend fun reportPendingCrashIfEnabled(report: String): CrashAutoSendOutcome {
        if (!isSendingAllowed) return CrashAutoSendOutcome.Disabled
        val payload = buildCrashEventPayload(
            report = report,
            currentVersion = runCatching { currentVersion() }.getOrDefault("?"),
            systemSummary = runCatching { systemSummary() }.getOrDefault("?"),
        ) ?: return CrashAutoSendOutcome.InvalidReport

        return sendPayloadWithQuota(
            payload = payload,
            bucketKey = KEY_CRASH_DAILY_BUCKET,
            dailyCap = MAX_CRASH_EVENTS_PER_DAY,
            isDiagnostic = false,
            requireLatestIfProviderPresent = true,
        )
    }

    suspend fun reportDiagnosticEventIfEnabled(event: DiagnosticEvent): CrashAutoSendOutcome {
        if (!isSendingAllowed) return CrashAutoSendOutcome.Disabled
        val payload = buildDiagnosticEventPayload(
            event = event,
            currentVersion = runCatching { currentVersion() }.getOrDefault("?"),
            systemSummary = runCatching { systemSummary() }.getOrDefault("?"),
        ) ?: return CrashAutoSendOutcome.InvalidReport

        return sendPayloadWithQuota(
            payload = payload,
            bucketKey = KEY_DIAGNOSTIC_DAILY_BUCKET,
            dailyCap = MAX_DIAGNOSTIC_EVENTS_PER_DAY,
            isDiagnostic = true,
            requireLatestIfProviderPresent = true,
        )
    }

    private suspend fun sendPayloadWithQuota(
        payload: CrashEventPayload,
        bucketKey: String,
        dailyCap: Int,
        isDiagnostic: Boolean,
        requireLatestIfProviderPresent: Boolean,
    ): CrashAutoSendOutcome = sendMutex.withLock {
        if (!isSendingAllowed) return@withLock CrashAutoSendOutcome.Disabled

        val today = todayUtc()
        if (isDiagnostic && seenDiagDay == today && payload.fingerprint in seenDiagFingerprints) {
            return@withLock CrashAutoSendOutcome.DuplicateToday
        }

        val bucket = parseDailyBucket(settings.string(bucketKey), today)
        if (payload.fingerprint in bucket.fingerprints) {
            if (isDiagnostic) rememberDiagFingerprint(today, payload.fingerprint)
            return@withLock CrashAutoSendOutcome.DuplicateToday
        }
        if (bucket.count >= dailyCap) {
            return@withLock CrashAutoSendOutcome.RateLimited
        }

        if (latestVersionProvider != null) {
            val latest = resolveLatestStableVersion()
            if (latest == null) {
                if (requireLatestIfProviderPresent) return@withLock CrashAutoSendOutcome.Failed
            } else if (!matchesLatestStableVersion(payload.version, latest)) {
                return@withLock CrashAutoSendOutcome.OutdatedVersion
            }
        }

        val ok = sender.send(payload)
        if (!ok) return@withLock CrashAutoSendOutcome.Failed

        val updated = bucket.copy(
            count = bucket.count + 1,
            fingerprints = bucket.fingerprints + payload.fingerprint,
        )
        settings.setString(bucketKey, updated.serialize())
        if (isDiagnostic) rememberDiagFingerprint(today, payload.fingerprint)
        CrashAutoSendOutcome.Sent
    }

    private fun rememberDiagFingerprint(day: String, fingerprint: String) {
        if (seenDiagDay != day) {
            seenDiagDay = day
            seenDiagFingerprints.clear()
        }
        seenDiagFingerprints += fingerprint
    }

    private suspend fun resolveLatestStableVersion(): String? {
        val now = nowMillis()
        if (now < cachedLatestExpiresAtMs) return cachedLatestVersion
        val provider = latestVersionProvider ?: return null
        val fetched = try {
            provider.invoke()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } catch (_: Exception) {
            null
        }?.trim()
            ?.removePrefix("v")
            ?.removePrefix("V")
            ?.takeIf { it.isNotEmpty() }

        cachedLatestVersion = fetched
        cachedLatestExpiresAtMs = now + if (fetched != null) {
            LATEST_VERSION_CACHE_SUCCESS_MS
        } else {
            LATEST_VERSION_CACHE_FAILURE_MS
        }
        return fetched
    }

    private fun matchesLatestStableVersion(payloadVersion: String, latestStable: String): Boolean {
        val currentSv = parseSemVer(payloadVersion)
        val latestSv = parseSemVer(latestStable)
        return if (currentSv != null && latestSv != null) {
            currentSv == latestSv
        } else {
            payloadVersion == latestStable
        }
    }

    private data class DailyBucket(
        val day: String,
        val count: Int,
        val fingerprints: Set<String>,
    ) {
        fun serialize(): String = "$day|$count|${fingerprints.joinToString(",")}"
    }

    private fun parseDailyBucket(raw: String?, today: String): DailyBucket {
        if (raw.isNullOrBlank()) return DailyBucket(today, 0, emptySet())
        val parts = raw.split('|', limit = 3)
        if (parts.size < 2 || parts[0] != today) return DailyBucket(today, 0, emptySet())
        val count = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: 0
        val fps = parts.getOrNull(2)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()
        return DailyBucket(today, count, fps)
    }
}
