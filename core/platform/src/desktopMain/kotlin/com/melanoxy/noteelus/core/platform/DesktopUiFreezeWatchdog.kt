package com.melanoxy.noteelus.core.platform

import java.awt.KeyboardFocusManager
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.Volatile

/**
 * Lightweight production watchdog that detects sustained AWT/Swing EDT stalls (> [freezeThresholdMs])
 * while a Noteelus window is focused, captures a privacy-safe code stack trace, and forwards it to
 * [AppDiagnostics] telemetry (strictly capped per session and cooldown-gated).
 */
class DesktopUiFreezeWatchdog(
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val freezeThresholdMs: Long = DEFAULT_FREEZE_THRESHOLD_MS,
    private val maxSleepGapMs: Long = DEFAULT_MAX_SLEEP_GAP_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val maxReportsPerSession: Int = DEFAULT_MAX_REPORTS_PER_SESSION,
    private val isWindowActive: () -> Boolean = ::isAnyWindowFocused,
    private val postPing: (() -> Unit) -> Unit = { task -> SwingUtilities.invokeLater(task) },
    private val captureEdtStack: () -> Array<StackTraceElement> = ::defaultCaptureEdtStack,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val onFreeze: (String) -> Unit = { trace ->
        AppDiagnostics.recordError(
            tag = "ui",
            event = "edt_freeze",
            safeTrace = trace,
            reportToTelemetry = true,
        )
    },
) {
    private val running = AtomicBoolean(false)
    @Volatile
    private var thread: Thread? = null

    @Volatile
    private var pingPending = false
    private var pingSentAtMs = 0L
    private var hasStepped = false
    private var lastStepMs = 0L
    private var lastReportMs = Long.MIN_VALUE / 2
    private var reportsSent = 0

    fun start() {
        if (!running.compareAndSet(false, true)) return
        lastStepMs = nowMillis()
        hasStepped = true
        pingPending = false
        val worker = Thread(::loop, "noteelus-ui-watchdog").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
        thread = worker
        worker.start()
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        val worker = thread
        thread = null
        worker?.interrupt()
    }

    private fun loop() {
        while (running.get()) {
            try {
                Thread.sleep(pollIntervalMs)
            } catch (_: InterruptedException) {
                if (!running.get()) return
            }
            if (!running.get()) return
            try {
                step()
            } catch (_: Throwable) {
            }
        }
    }

    internal fun step() {
        val now = nowMillis()
        if (hasStepped && (now - lastStepMs) > maxSleepGapMs) {
            // OS sleep/hibernate: discard any in-flight ping instead of reporting a bogus freeze.
            pingPending = false
            lastStepMs = now
            return
        }
        hasStepped = true
        lastStepMs = now

        if (!isWindowActive() || reportsSent >= maxReportsPerSession || (now - lastReportMs) < cooldownMs) {
            pingPending = false
            return
        }

        if (!pingPending) {
            pingPending = true
            pingSentAtMs = now
            postPing {
                if (cachedEdtThread == null) {
                    cachedEdtThread = Thread.currentThread()
                }
                pingPending = false
            }
            return
        }

        if ((now - pingSentAtMs) < freezeThresholdMs) return

        val stack = captureEdtStack()
        if (!isIgnoredFreezeStack(stack)) {
            val formatted = buildString {
                append("NonFatal.ui.edt_freeze")
                stack.take(MAX_CAPTURED_FRAMES).forEach { frame ->
                    append("\n\tat ")
                    append(frame.className)
                    append('.')
                    append(frame.methodName)
                    append('(')
                    append(frame.fileName ?: "Unknown")
                    append(':')
                    append(frame.lineNumber)
                    append(')')
                }
            }
            onFreeze(formatted)
            reportsSent += 1
            lastReportMs = now
        }
        pingPending = false
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 2_000L
        const val DEFAULT_FREEZE_THRESHOLD_MS = 6_000L
        const val DEFAULT_MAX_SLEEP_GAP_MS = 4_500L
        const val DEFAULT_COOLDOWN_MS = 10L * 60L * 1000L
        const val DEFAULT_MAX_REPORTS_PER_SESSION = 2
        private const val MAX_CAPTURED_FRAMES = 40

        @Volatile
        private var cachedEdtThread: Thread? = null

        private val IDLE_METHODS = setOf("wait", "wait0", "park", "getNextEvent")
        private val APP_OR_UI_PREFIXES = listOf("com.melanoxy.", "androidx.compose.", "org.jetbrains.skiko.")
        private val IGNORED_DIALOG_MARKERS = listOf(
            "CFileDialog",
            "WFileDialogPeer",
            "FileDialog",
            "JFileChooser",
            "tinyfd",
            "NSOpenPanel",
            "NSSavePanel",
            "CDesktopPeer",
            "WDesktopPeer",
            "java.awt.Desktop",
            "com.melanoxy.noteelus.core.filekit",
            "StartupCrashGuard",
        )

        private fun isAnyWindowFocused(): Boolean =
            runCatching { KeyboardFocusManager.getCurrentKeyboardFocusManager().focusedWindow != null }
                .getOrDefault(false)

        private fun defaultCaptureEdtStack(): Array<StackTraceElement> {
            val cached = cachedEdtThread
            if (cached != null && cached.isAlive) {
                return cached.stackTrace
            }
            val found = Thread.getAllStackTraces().keys.firstOrNull { it.name.startsWith("AWT-EventQueue") }
            cachedEdtThread = found
            return found?.stackTrace ?: emptyArray()
        }

        internal fun isIgnoredFreezeStack(stack: Array<StackTraceElement>): Boolean {
            if (stack.isEmpty()) return true
            val top = stack.first()
            val topIsIdle = top.methodName in IDLE_METHODS
            val hasAppOrUiInTop = stack.take(8).any { frame ->
                APP_OR_UI_PREFIXES.any { prefix -> frame.className.startsWith(prefix) }
            }
            if (topIsIdle && !hasAppOrUiInTop) return true
            return stack.any { frame ->
                val className = frame.className
                IGNORED_DIALOG_MARKERS.any { marker -> marker in className }
            }
        }
    }
}
