package com.melanoxy.noteelus.data.comictranslation

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Locale

private const val DEFAULT_IDLE_UNLOAD_MS = 5L * 60 * 1000L

/**
 * Shared ONNX Runtime session option builder for comic translation models.
 * Tries CoreML Execution Provider on macOS for vision acceleration and cleanly falls back to
 * multi-threaded CPU execution when unavailable or unsupported for a given graph.
 */
internal fun createOrtSessionOptions(preferCoreMl: Boolean, maxThreads: Int = 4): OrtSession.SessionOptions {
    val opts = OrtSession.SessionOptions()
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    opts.setIntraOpNumThreads(maxThreads.coerceAtMost(cores))
    opts.setInterOpNumThreads(1)
    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    if (preferCoreMl && isMacOs()) {
        runCatching { opts.addCoreML() }
    }
    return opts
}

internal fun openOrtSession(
    env: OrtEnvironment,
    modelFile: File,
    preferCoreMl: Boolean = false,
    maxThreads: Int = 4,
): OrtSession {
    if (preferCoreMl && isMacOs()) {
        val coreMlAttempt = runCatching {
            createOrtSessionOptions(preferCoreMl = true, maxThreads = maxThreads).use { opts ->
                env.createSession(modelFile.absolutePath, opts)
            }
        }
        coreMlAttempt.getOrNull()?.let { return it }
    }
    return createOrtSessionOptions(preferCoreMl = false, maxThreads = maxThreads).use { opts ->
        env.createSession(modelFile.absolutePath, opts)
    }
}

private fun isMacOs(): Boolean =
    System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("mac")

/**
 * Thread-safe lazy ONNX session holder with idle unload so resting RAM returns to 0 MB.
 */
internal class LazyOrtSession(
    private val modelFileProvider: () -> File?,
    private val scope: CoroutineScope,
    private val preferCoreMl: Boolean = false,
    private val idleUnloadMillis: Long = DEFAULT_IDLE_UNLOAD_MS,
) : AutoCloseable {
    private val mutex = Mutex()
    private val activeRuns = mutableSetOf<OrtSession.RunOptions>()
    private var loadedPath: String? = null
    private var session: OrtSession? = null
    private var idleJob: Job? = null
    @Volatile
    private var closed = false

    suspend fun <T> withSession(block: (OrtEnvironment, OrtSession, OrtSession.RunOptions) -> T): T =
        mutex.withLock {
            check(!closed) { "ORT session holder is closed" }
            val file = modelFileProvider()
                ?: throw IllegalStateException("Required ONNX model file is not installed")
            val env = OrtEnvironment.getEnvironment()
            val cur = session
            val active = if (cur != null && loadedPath == file.absolutePath) {
                cur
            } else {
                cur?.runCatching { close() }
                openOrtSession(env, file, preferCoreMl = preferCoreMl).also {
                    session = it
                    loadedPath = file.absolutePath
                }
            }
            val runOpts = OrtSession.RunOptions()
            synchronized(activeRuns) {
                if (closed) {
                    runOpts.close()
                    throw IllegalStateException("ORT session holder is closed")
                }
                activeRuns += runOpts
            }
            val cancelHook = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    runCatching { runOpts.setTerminate(true) }
                }
            }
            try {
                block(env, active, runOpts)
            } finally {
                cancelHook?.dispose()
                synchronized(activeRuns) { activeRuns.remove(runOpts) }
                runCatching { runOpts.close() }
                touchIdleTimer()
            }
        }

    fun unload() {
        idleJob?.cancel()
        idleJob = null
        synchronized(activeRuns) {
            for (r in activeRuns) runCatching { r.setTerminate(true) }
        }
        val toClose = session
        session = null
        loadedPath = null
        toClose?.runCatching { close() }
    }

    private fun touchIdleTimer() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(idleUnloadMillis)
            mutex.withLock {
                if (activeRuns.isEmpty()) {
                    val toClose = session
                    session = null
                    loadedPath = null
                    toClose?.runCatching { close() }
                }
            }
        }
    }

    override fun close() {
        closed = true
        unload()
    }
}
