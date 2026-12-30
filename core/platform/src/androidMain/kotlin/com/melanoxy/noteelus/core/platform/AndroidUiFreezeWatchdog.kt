package com.melanoxy.noteelus.core.platform

import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.Volatile

/**
 * Lightweight production watchdog that detects sustained Android main-thread stalls
 * (> [freezeThresholdMs]) while the activity is resumed, captures a privacy-safe code stack trace,
 * and forwards it to [AppDiagnostics] telemetry (strictly capped per session and cooldown-gated).
 */
class AndroidUiFreezeWatchdog(
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val freezeThresholdMs: Long = DEFAULT_FREEZE_THRESHOLD_MS,
    private val maxSleepGapMs: Long = DEFAULT_MAX_SLEEP_GAP_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val maxReportsPerSession: Int = DEFAULT_MAX_REPORTS_PER_SESSION,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val onFreeze: (String) -> Unit = { trace ->
        AppDiagnostics.recordError(
            tag = "ui",
            event = "main_thread_freeze",
            safeTrace = trace,
            reportToTelemetry = true,
        )
    },
) {
    private val mainLooper = Looper.getMainLooper()
    private val mainHandler = Handler(mainLooper)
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

    private val clearPing = Runnable { pingPending = false }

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
        mainHandler.removeCallbacks(clearPing)
        pingPending = false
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

    private fun step() {
        val now = nowMillis()
        if (hasStepped && (now - lastStepMs) > maxSleepGapMs) {
            pingPending = false
            lastStepMs = now
            return
        }
        hasStepped = true
        lastStepMs = now

        if (reportsSent >= maxReportsPerSession || (now - lastReportMs) < cooldownMs) {
            pingPending = false
            return
        }

        if (!pingPending) {
            pingPending = true
            pingSentAtMs = now
            mainHandler.post(clearPing)
            return
        }

        if ((now - pingSentAtMs) < freezeThresholdMs) return

        val stack = mainLooper.thread.stackTrace
        if (!isIgnoredFreezeStack(stack)) {
            val formatted = buildString {
                append("NonFatal.ui.main_thread_freeze")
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

    private fun isIgnoredFreezeStack(stack: Array<StackTraceElement>): Boolean {
        if (stack.isEmpty()) return true
        val top = stack.first()
        return top.className.endsWith("MessageQueue") && top.methodName == "nativePollOnce"
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 2_000L
        const val DEFAULT_FREEZE_THRESHOLD_MS = 6_000L
        const val DEFAULT_MAX_SLEEP_GAP_MS = 4_500L
        const val DEFAULT_COOLDOWN_MS = 10L * 60L * 1000L
        const val DEFAULT_MAX_REPORTS_PER_SESSION = 2
        private const val MAX_CAPTURED_FRAMES = 40
    }
}
