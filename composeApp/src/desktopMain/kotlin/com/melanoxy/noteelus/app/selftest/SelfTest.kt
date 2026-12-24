package com.melanoxy.noteelus.app.selftest

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.platform.letGoOfVideos
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.NOTIFICATIONS_SWITCH
import com.melanoxy.noteelus.core.common.UPDATE_SWITCH
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

// Noteelus --self-test [report-file]: the checks of a shrunk build, run by an agent with no screen.
// ProGuard and the small Java runtime can break one feature while the rest works, and the tests,
// which run on the whole classes and a whole JDK, cannot see it. This goes through the app's own
// code and Koin graph, with no window, in a data folder of its own deleted at the end
const val SELF_TEST_ARGUMENT = "--self-test"

// Only for a check that hangs: one that waits for the app gives up sooner, and says what it saw
private const val CHECK_TIMEOUT_MILLIS = 45_000L
private const val STACK_FRAMES = 8

// Runs every check, writes one line for each and a last line, to the standard output and to the
// report (the Windows launcher has no console), and gives the exit code: 0 when all passed
fun runSelfTest(reportFile: File? = null): Int {
    val report = (reportFile ?: File(System.getProperty("java.io.tmpdir"), "noteelus-self-test.txt")).absoluteFile
    report.parentFile?.mkdirs()
    // No Dock icon on the Mac while it runs: nothing of it is ever on the screen
    System.setProperty("apple.awt.UIElement", "true")

    val realLocale = Locale.getDefault()
    val realHandler = Thread.getDefaultUncaughtExceptionHandler()
    // What the app throws on its own threads while a check waits for it, to say why it waited
    val crashes = CopyOnWriteArrayList<Throwable>()
    Thread.setDefaultUncaughtExceptionHandler { _, throwable -> crashes += throwable }
    val folder = Files.createTempDirectory("noteelus-self-test").toFile()
    // Before anything of the app runs: the database, the attachments and the crash log go there
    val dataFolder = File(folder, "data")
    appDataDirectoryOverride = dataFolder
    // The self-test's notes must never go to the owner's Drive, signed in or not
    System.setProperty(DRIVE_SWITCH, "off")
    System.setProperty(UPDATE_SWITCH, "off")
    System.setProperty(NOTIFICATIONS_SWITCH, "off")
    // Nor meet the lock the owner set: its password stays in memory, out of his keychain
    System.setProperty(LOCK_STORE_SWITCH, "memory")
    // Nor read anything of his keychain: the api keys and the Drive sign-in stay in memory too
    System.setProperty(KEY_STORE_SWITCH, "memory")

    report.printWriter().use { out ->
        fun say(line: String) {
            println(line)
            out.println(line)
            out.flush()
        }
        say("# Noteelus ${System.getProperty("jpackage.app-version") ?: "(not packaged)"} self-test, " +
            "${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")}, " +
            "Java ${System.getProperty("java.runtime.version")}")

        val app = StartedOnce { SelfTestApp(folder, dataFolder, crashes) }
        // The app's crash net is let go first: a coroutine that ends with an error while the app
        // closes must not write a crash log
        fun closeTheApp() {
            Thread.setDefaultUncaughtExceptionHandler { _, throwable -> crashes += throwable }
            app.close()
        }
        val checks = selfTestChecks(app::get) + Check("temporary folder removed") {
            closeTheApp()
            // No player of a video still holds a file of the folder: Windows would keep it
            letGoOfVideos()
            check(folder.deleteRecursively()) { "$folder is still there" }
            null
        }
        var failed = 0
        try {
            checks.forEach { check ->
                val outcome = runCheck(check)
                outcome.lines.forEach(::say)
                if (outcome.isFailure) failed++
            }
        } finally {
            closeTheApp()
            folder.deleteRecursively()
            Locale.setDefault(realLocale)
            Thread.setDefaultUncaughtExceptionHandler(realHandler)
            // appDataDirectoryOverride stays on the deleted folder: whatever still runs as the
            // process ends can only write there, never next to the notes
        }
        say(if (failed == 0) "SELF-TEST PASSED" else "SELF-TEST FAILED ($failed of ${checks.size})")
        return if (failed == 0) 0 else 1
    }
}

private class Outcome(val lines: List<String>, val isFailure: Boolean)

// One check on a thread of its own: whatever it throws, LinkageError included, and however long it
// hangs, the next check runs
private fun runCheck(check: Check): Outcome {
    val result = AtomicReference<Result<String?>>()
    val worker = thread(name = "self-test: ${check.name}", isDaemon = true) {
        result.set(runCatching { runBlocking { check.run() } })
    }
    worker.join(CHECK_TIMEOUT_MILLIS)
    val outcome = result.get() ?: Result.failure(
        IllegalStateException("still running after ${CHECK_TIMEOUT_MILLIS / 1000} s").apply { stackTrace = worker.stackTrace }
    )
    return outcome.fold(
        onSuccess = { detail -> Outcome(listOf("OK   ${check.name}" + (detail?.let { ": $it" } ?: "")), isFailure = false) },
        onFailure = { failure -> Outcome(failureLines(check.name, failure), isFailure = true) },
    )
}

// FAIL <name>: <exception class>: <message>, its first frames, then the first cause, which is where a
// missing class or module is named when a library wrapped it
private fun failureLines(name: String, failure: Throwable): List<String> {
    val lines = mutableListOf("FAIL $name: ${oneLine(failure)}")
    lines += failure.stackTrace.take(STACK_FRAMES).map { "    at $it" }
    val cause = generateSequence(failure.cause) { it.cause }.lastOrNull()
    if (cause != null) {
        lines += "    caused by ${oneLine(cause)}"
        lines += cause.stackTrace.take(STACK_FRAMES).map { "    at $it" }
    }
    return lines
}

private fun oneLine(throwable: Throwable) = "${throwable::class.java.name}: ${throwable.message.orEmpty().replace(Regex("\\s*\\n\\s*"), " / ")}"

// The app, started the first time a check asks for it. When it cannot start, every check that asks
// gets the same failure, instead of starting it again over a half-started one
private class StartedOnce(private val start: () -> SelfTestApp) : AutoCloseable {
    private var started: Result<SelfTestApp>? = null

    @Synchronized
    fun get(): SelfTestApp = (started ?: runCatching(start).also { started = it }).getOrThrow()

    @Synchronized
    override fun close() {
        val app = started?.getOrNull() ?: return
        started = Result.failure(IllegalStateException("the app of the self-test is closed"))
        app.close()
    }
}
