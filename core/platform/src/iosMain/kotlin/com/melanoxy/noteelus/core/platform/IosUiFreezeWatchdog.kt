package com.melanoxy.noteelus.core.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.Volatile
import kotlin.time.Clock

/**
 * Lightweight production watchdog that detects sustained iOS main-queue stalls
 * (> [freezeThresholdMs]) while the app is active in the foreground, and forwards a privacy-safe
 * diagnostic event to [AppDiagnostics] telemetry (capped per session and cooldown-gated).
 *
 * Uses [NSNotificationCenter] observers instead of reading UIApplication.applicationState from a
 * background thread so UIKit's Main Thread Checker is never tripped.
 */
class IosUiFreezeWatchdog(
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val freezeThresholdMs: Long = DEFAULT_FREEZE_THRESHOLD_MS,
    private val maxSleepGapMs: Long = DEFAULT_MAX_SLEEP_GAP_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val maxReportsPerSession: Int = DEFAULT_MAX_REPORTS_PER_SESSION,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val onFreeze: (String) -> Unit = { trace ->
        AppDiagnostics.recordError(
            tag = "ui",
            event = "ios_main_freeze",
            safeTrace = trace,
            reportToTelemetry = true,
        )
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var job: Job? = null

    @Volatile
    private var appActive = true

    @Volatile
    private var pingPending = false

    private var hasStepped = false
    private var lastStepMs = 0L
    private var pingSentAtMs = 0L
    private var lastReportMs = Long.MIN_VALUE / 2
    private var reportsSent = 0
    private val observers = mutableListOf<NSObjectProtocol>()

    fun start() {
        if (job != null) return
        registerLifecycleObservers()
        hasStepped = true
        lastStepMs = nowMillis()
        pingPending = false
        job = scope.launch {
            while (true) {
                delay(pollIntervalMs)
                try {
                    step()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        pingPending = false
        unregisterLifecycleObservers()
    }

    private fun registerLifecycleObservers() {
        if (observers.isNotEmpty()) return
        val center = NSNotificationCenter.defaultCenter
        observers += center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            appActive = true
        }
        observers += center.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            appActive = false
            pingPending = false
        }
        observers += center.addObserverForName(
            name = UIApplicationDidEnterBackgroundNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            appActive = false
            pingPending = false
        }
    }

    private fun unregisterLifecycleObservers() {
        if (observers.isEmpty()) return
        val center = NSNotificationCenter.defaultCenter
        observers.forEach { center.removeObserver(it) }
        observers.clear()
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

        if (!appActive || reportsSent >= maxReportsPerSession || (now - lastReportMs) < cooldownMs) {
            pingPending = false
            return
        }

        if (!pingPending) {
            pingPending = true
            pingSentAtMs = now
            dispatch_async(dispatch_get_main_queue()) {
                pingPending = false
            }
            return
        }

        if ((now - pingSentAtMs) < freezeThresholdMs) return

        // Fixed trace so all iOS main-queue stalls share one stable fingerprint on the dashboard.
        onFreeze("NonFatal.ui.ios_main_freeze\n\tat IosUiFreezeWatchdog.mainQueueStall(IosUiFreezeWatchdog.kt:1)")
        reportsSent += 1
        lastReportMs = now
        pingPending = false
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 2_000L
        const val DEFAULT_FREEZE_THRESHOLD_MS = 6_000L
        const val DEFAULT_MAX_SLEEP_GAP_MS = 4_500L
        const val DEFAULT_COOLDOWN_MS = 10L * 60L * 1000L
        const val DEFAULT_MAX_REPORTS_PER_SESSION = 2
    }
}
