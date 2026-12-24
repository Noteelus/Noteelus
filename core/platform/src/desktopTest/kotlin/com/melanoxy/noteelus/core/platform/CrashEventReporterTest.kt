package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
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

    // A crash as an iPad writes it (Kotlin/Native), with a message of several lines, two of which
    // could be taken for frames by someone in a hurry
    private fun iosTrace(
        firstSymbol: String = "kfun:com.melanoxy.noteelus.feature.shell.explorer#ExplorerTree(kotlin.collections.List<com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement>;kotlin.Boolean){}com.melanoxy.noteelus.core.designsystem.tree.tree.Tree<com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement>",
        firstAddress: String = "0x10570674f",
    ): String = listOf(
        "kotlin.IllegalStateException: secret note text",
        "    at home + 5",
        "at 10 Downing Street + 1",
        "at 1 https://x.io/?token=abc 0x1 明日の秘密会議は十時 + 1",
        "    at 0   Noteelus                            $firstAddress        $firstSymbol + 2467 ",
        "    at 1   Noteelus                            0x102d89c9f        kfun:androidx.compose.runtime.CompositionImpl.drainPendingModificationsForCompositionLocked#internal + 731 ",
        "    at 2   UIKitCore                           0x18ab1c0de        -[UIApplication _run] + 812 ",
        "    at 3   Noteelus                            0x1049a8b33        kfun:kotlinx.coroutines.internal.DispatchedContinuation#resumeWith(kotlin.Result<1:0>){} + 583 (/Users/alice/build folder/DispatchedContinuation.kt:233:13)",
        "    at 4   Noteelus                            0x1049a8b77        kfun:com.melanoxy.noteelus.feature.pane#Pane(){} + 12 [inlined] (/Users/alice/old (copy)/Pane+Ext.kt:7:1)",
        "Caused by: kotlin.RuntimeException: /Users/alice/private/secret.md",
        "    at 0   Noteelus                            0x102d82aaf        kfun:kotlin.Throwable#<init>(kotlin.String?){} + 119 ",
        "    ... and 3 more common stack frames skipped",
    ).joinToString("\n")

    private fun iosReport(trace: String = iosTrace()) =
        "2026-12-24T14:02:03.748648Z\nNoteelus 1.0.283 — iOS Version 27.0.1 (Build 24A446)\n$trace\n"

    @Test
    fun anIpadsCrashKeepsItsFramesAndSendsNoMessageAddressOrFolder() {
        val payload = assertNotNull(buildCrashEventPayload(iosReport(), currentVersion = "9.9.9", systemSummary = "Fallback"))

        assertEquals("ios", payload.platform)
        assertEquals("1.0.283", payload.version)
        assertEquals("kotlin.IllegalStateException", payload.exceptionClass)
        val sent = payload.stackTrace
        for (kept in listOf(
            "at 0 Noteelus kfun:com.melanoxy.noteelus.feature.shell.explorer#ExplorerTree + 2467",
            "at 1 Noteelus kfun:androidx.compose.runtime.CompositionImpl.drainPendingModificationsForCompositionLocked#internal + 731",
            "at 3 Noteelus kfun:kotlinx.coroutines.internal.DispatchedContinuation#resumeWith + 583 (DispatchedContinuation.kt:233:13)",
            "at 4 Noteelus kfun:com.melanoxy.noteelus.feature.pane#Pane + 12 (Pane+Ext.kt:7:1)",
            "Caused by: kotlin.RuntimeException",
            "at 0 Noteelus kfun:kotlin.Throwable#<init> + 119",
            "... and 3 more common stack frames skipped",
        )) assertTrue(sent.contains(kept), "missing « $kept » in:\n$sent")
        for (leak in listOf("secret", "home", "Downing", "token", "秘密", "0x", "/Users", "alice", "build folder", "copy", "kotlin.collections.List", "UIApplication")) {
            assertFalse(sent.contains(leak), "« $leak » must not leave the device:\n$sent")
        }

        // The same crash at another launch, its code loaded elsewhere, is the same crash; another
        // place in the code is another one
        val elsewhere = assertNotNull(buildCrashEventPayload(iosReport(iosTrace(firstAddress = "0x204c1a000"))))
        val other = assertNotNull(buildCrashEventPayload(iosReport(iosTrace(firstSymbol = "kfun:com.melanoxy.noteelus.feature.editor#EditorScreen(){}"))))
        assertEquals(payload.fingerprint, elsewhere.fingerprint)
        assertNotEquals(payload.fingerprint, other.fingerprint)
    }

    // Kotlin/Native starts a trace on the exception's own constructors and its throw: two crashes
    // of one class in two places are still two crashes
    @Test
    fun twoIpadCrashesOfOneClassInTwoPlacesAreTold() {
        fun report(place: String) = iosReport(
            listOf(
                "kotlin.NullPointerException",
                "    at 0   Noteelus   0x102d82aaf   kfun:kotlin.Throwable#<init>(){} + 80 ",
                "    at 1   Noteelus   0x102d82abf   kfun:kotlin.Exception#<init>(){} + 60 ",
                "    at 2   Noteelus   0x102d82acf   kfun:kotlin.RuntimeException#<init>(){} + 60 ",
                "    at 3   Noteelus   0x102d82adf   kfun:kotlin.NullPointerException#<init>(){} + 60 ",
                "    at 4   Noteelus   0x102d82aef   ThrowNullPointerException + 40 ",
                "    at 5   Noteelus   0x102d82aff   $place + 300 ",
            ).joinToString("\n")
        )
        val editor = assertNotNull(buildCrashEventPayload(report("kfun:com.melanoxy.noteelus.feature.editor#EditorScreen(){}")))
        val agenda = assertNotNull(buildCrashEventPayload(report("kfun:com.melanoxy.noteelus.feature.agenda#AgendaScreen(){}")))

        assertNotEquals(editor.fingerprint, agenda.fingerprint)
        assertTrue(editor.stackTrace.contains("at 0 Noteelus kfun:kotlin.Throwable#<init> + 80"), editor.stackTrace)
    }

    // The crash log kept on the device, written without messages while an encrypted folder is
    // open, keeps an iPad's frames as they are, and cleaning it twice changes nothing more
    @Test
    fun anIpadsCrashLogWithoutMessagesKeepsItsFrames() {
        val local = withoutMessages(iosTrace())

        assertTrue(local.contains("0x10570674f") && local.contains("#ExplorerTree(kotlin.collections.List"), local)
        for (leak in listOf("secret", "home", "Downing", "token", "秘密")) assertFalse(local.contains(leak), local)
        assertEquals(local, withoutMessages(local))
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
