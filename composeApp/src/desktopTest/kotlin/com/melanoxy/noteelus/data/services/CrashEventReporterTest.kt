package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CrashEventReporterTest {

    private fun sampleReport(
        version: String = "1.0.266",
        system: String = "Mac OS X 15.2 (aarch64), Java 21.0.5",
        exceptionLine: String = "java.lang.IllegalStateException: secret note text password123",
        frameMethod: String = "com.melanoxy.noteelus.Editor.save",
    ): String = """
        2026-12-22T05:00:00Z
        Noteelus $version — $system
        $exceptionLine
        	at $frameMethod(Editor.kt:42)
        	at com.melanoxy.noteelus.AppKt.App(App.kt:120)
        Caused by: java.io.IOException: /Users/alice/private/secret.md
        	at java.base/java.io.FileInputStream.open0(Native Method)
    """.trimIndent()

    @Test
    fun buildCrashEventPayloadAlwaysStripsMessagesAndNormalizesPlatform() {
        val payload = assertNotNull(buildCrashEventPayload(sampleReport(), currentVersion = "9.9.9", systemSummary = "Fallback"))

        assertEquals("1.0.266", payload.version)
        assertEquals("macos", payload.platform)
        assertEquals("Mac OS X 15.2 (aarch64), Java 21.0.5", payload.system)
        assertEquals("java.lang.IllegalStateException", payload.exceptionClass)
        assertTrue(payload.fingerprint.matches(Regex("^[a-f0-9]{16}$")))

        assertFalse(payload.stackTrace.contains("secret note text"), "Exception message must be stripped")
        assertFalse(payload.stackTrace.contains("password123"), "Exception message must be stripped")
        assertFalse(payload.stackTrace.contains("/Users/alice/private/secret.md"), "Caused-by message must be stripped")
        assertTrue(payload.stackTrace.contains("java.lang.IllegalStateException"))
        assertTrue(payload.stackTrace.contains("at com.melanoxy.noteelus.Editor.save(Editor.kt:42)"))
        assertTrue(payload.stackTrace.contains("Caused by: java.io.IOException"))
    }

    @Test
    fun buildCrashEventPayloadFingerprintIsStableAndCapsOversizedTrace() {
        val p1 = assertNotNull(buildCrashEventPayload(sampleReport(exceptionLine = "java.lang.IllegalStateException: msg A")))
        val p2 = assertNotNull(buildCrashEventPayload(sampleReport(exceptionLine = "java.lang.IllegalStateException: msg B")))
        val p3 = assertNotNull(buildCrashEventPayload(sampleReport(frameMethod = "com.melanoxy.noteelus.Other.run")))

        assertEquals(p1.fingerprint, p2.fingerprint, "Same class and top frames must share fingerprint regardless of message")
        assertNotEquals(p1.fingerprint, p3.fingerprint, "Different top frame must produce a distinct fingerprint")

        val hugeFrames = (1..200).joinToString("\n") { "\tat com.melanoxy.noteelus.Deep.step$it(Deep.kt:$it)" }
        val oversized = "2026-12-22T05:00:00Z\nNoteelus 1.0.266 — Android 15\njava.lang.RuntimeException: boom\n$hugeFrames"
        val capped = assertNotNull(buildCrashEventPayload(oversized))
        assertEquals("android", capped.platform)
        assertTrue(capped.stackTrace.length <= MAX_CRASH_EVENT_TRACE_CHARS)
        assertNull(buildCrashEventPayload("   "))
    }

    @Test
    fun ktorSenderPostsFirestoreCommitWithRequestTimeAndNoOverwrite() = runTest {
        var seenMethod: HttpMethod? = null
        var seenUrl: String? = null
        var seenBody = ""
        val engine = MockEngine { request ->
            seenMethod = request.method
            seenUrl = request.url.toString()
            seenBody = request.body.toByteArray().decodeToString()
            respond(
                content = """{"writeResults":[{}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val sender = KtorCrashEventSender(
            client = crashEventHttpClient(engine),
            idGenerator = { "abcDEF0123456789_-abcdef" },
        )
        val payload = assertNotNull(buildCrashEventPayload(sampleReport()))

        assertTrue(sender.send(payload))
        assertEquals(HttpMethod.Post, seenMethod)
        assertEquals(DEFAULT_CRASH_EVENTS_COMMIT_URL, seenUrl)

        val root = Json.parseToJsonElement(seenBody).jsonObject
        val write = root["writes"]!!.jsonArray.single().jsonObject
        val update = write["update"]!!.jsonObject
        assertEquals(
            "projects/$CRASH_EVENTS_FIREBASE_PROJECT/databases/(default)/documents/crashEvents/abcDEF0123456789_-abcdef",
            update["name"]!!.jsonPrimitive.content,
        )
        val fields = update["fields"]!!.jsonObject
        assertEquals(
            setOf("fingerprint", "version", "platform", "system", "exceptionClass", "stackTrace"),
            fields.keys,
        )
        assertEquals(payload.fingerprint, fields["fingerprint"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content)
        assertEquals("macos", fields["platform"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content)
        assertFalse(fields["stackTrace"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content.contains("password123"))

        assertFalse(write["currentDocument"]!!.jsonObject["exists"]!!.jsonPrimitive.boolean)
        val transform = write["updateTransforms"]!!.jsonArray.single().jsonObject
        assertEquals("createdAt", transform["fieldPath"]!!.jsonPrimitive.content)
        assertEquals("REQUEST_TIME", transform["setToServerValue"]!!.jsonPrimitive.content)

        val failingEngine = MockEngine { respond("rate limited", HttpStatusCode.TooManyRequests) }
        val failingSender = KtorCrashEventSender(crashEventHttpClient(failingEngine))
        assertFalse(failingSender.send(payload))
    }

    @Test
    fun reporterDefaultsOnRespectsOptOutDedupesPerDayCapsAtFiveAndRetriesAfterFailure() = runTest {
        val settings = InMemoryDeviceSettings()
        var currentDay = "2026-12-22"
        var nextOk = false
        val sent = mutableListOf<CrashEventPayload>()
        val reporter = CrashEventReporter(
            sender = CrashEventSender { payload ->
                if (!nextOk) return@CrashEventSender false
                sent += payload
                true
            },
            settings = settings,
            todayUtc = { currentDay },
        )

        // Never writes to DeviceSettings on construction, defaults enabled
        assertTrue(reporter.autoSendEnabled.value)
        assertNull(settings.boolean(KEY_AUTO_SEND_CRASH_REPORTS))
        assertNull(settings.string(KEY_CRASH_DAILY_BUCKET))

        // Failure does not consume daily quota and allows retry
        val r0 = sampleReport(frameMethod = "com.melanoxy.noteelus.Case0.run")
        assertEquals(CrashAutoSendOutcome.Failed, reporter.reportPendingCrashIfEnabled(r0))
        assertEquals(0, sent.size)
        assertNull(settings.string(KEY_CRASH_DAILY_BUCKET))

        nextOk = true
        assertEquals(CrashAutoSendOutcome.Sent, reporter.reportPendingCrashIfEnabled(r0))
        assertEquals(CrashAutoSendOutcome.DuplicateToday, reporter.reportPendingCrashIfEnabled(r0))
        assertEquals(1, sent.size)

        // Next UTC day allows the same fingerprint again
        currentDay = "2026-12-23"
        assertEquals(CrashAutoSendOutcome.Sent, reporter.reportPendingCrashIfEnabled(r0))
        assertEquals(2, sent.size)

        // Cap at MAX_CRASH_EVENTS_PER_DAY (5) per UTC day
        for (i in 1..4) {
            val report = sampleReport(frameMethod = "com.melanoxy.noteelus.Case$i.run")
            assertEquals(CrashAutoSendOutcome.Sent, reporter.reportPendingCrashIfEnabled(report))
        }
        val r6 = sampleReport(frameMethod = "com.melanoxy.noteelus.Case6.run")
        assertEquals(CrashAutoSendOutcome.RateLimited, reporter.reportPendingCrashIfEnabled(r6))
        assertEquals(6, sent.size)

        // Opt-out disables sending immediately
        reporter.setAutoSendEnabled(false)
        assertFalse(reporter.autoSendEnabled.value)
        assertEquals(false, settings.boolean(KEY_AUTO_SEND_CRASH_REPORTS))
        currentDay = "2026-12-24"
        assertEquals(CrashAutoSendOutcome.Disabled, reporter.reportPendingCrashIfEnabled(r6))
    }

    @Test
    fun reporterSkipsOutdatedVersionAndAllowsLatestOrNewerWithoutConsumingQuota() = runTest {
        val settings = InMemoryDeviceSettings()
        val sent = mutableListOf<CrashEventPayload>()
        val reporter = CrashEventReporter(
            sender = CrashEventSender { payload ->
                sent += payload
                true
            },
            settings = settings,
            todayUtc = { "2026-12-22" },
            latestVersionProvider = { "v1.0.267" },
        )

        val oldReport = sampleReport(version = "1.0.266", frameMethod = "com.melanoxy.noteelus.Old.run")
        assertEquals(CrashAutoSendOutcome.OutdatedVersion, reporter.reportPendingCrashIfEnabled(oldReport))
        assertEquals(0, sent.size)
        assertNull(settings.string(KEY_CRASH_DAILY_BUCKET))

        val latestReport = sampleReport(version = "1.0.267", frameMethod = "com.melanoxy.noteelus.Latest.run")
        assertEquals(CrashAutoSendOutcome.Sent, reporter.reportPendingCrashIfEnabled(latestReport))
        assertEquals(1, sent.size)

        val devReport = sampleReport(version = "1.0.268", frameMethod = "com.melanoxy.noteelus.Dev.run")
        assertEquals(CrashAutoSendOutcome.Sent, reporter.reportPendingCrashIfEnabled(devReport))
        assertEquals(2, sent.size)
    }
}
