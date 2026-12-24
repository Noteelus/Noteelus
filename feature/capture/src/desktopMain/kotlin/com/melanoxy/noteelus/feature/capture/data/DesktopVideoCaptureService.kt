package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.platform.CaptureTempCleanup
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class VideoRecordingState(
    val isPreparing: Boolean = false,
    val isRecording: Boolean = false,
    val isStopping: Boolean = false,
    val isPaused: Boolean = false,
    val isMicMuted: Boolean = false,
    val elapsedSeconds: Int = 0,
    val isGif: Boolean = false,
    val hasMic: Boolean = false,
    val hasCamera: Boolean = false,
    val isCameraHidden: Boolean = false,
    val outputPath: String? = null,
) {
    val isBusy: Boolean get() = isPreparing || isRecording || isStopping
}

class DesktopVideoCaptureService(
    private val platform: DesktopCapturePlatform,
    private val trayController: DesktopTrayController,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(VideoRecordingState())
    val state: StateFlow<VideoRecordingState> = _state.asStateFlow()

    private val stateLock = Any()
    private val lifecycleMutex = Mutex()
    private var isStarting: Boolean = false
    private var cancelRequestedWhileStarting: Boolean = false

    @Volatile
    private var activeHandle: Long = 0L
    @Volatile
    private var gifFrames: MutableList<BgraFrame>? = null
    @Volatile
    private var pendingGifSelection: RegionSelectionResult? = null
    private var timerJob: Job? = null
    private var gifSampleJob: Job? = null
    private var targetFile: File? = null
    private var currentFps: Int = 30

    fun start(
        selection: RegionSelectionResult,
        fps: Int,
        quality: CaptureVideoQuality = CaptureVideoQuality.HIGH,
        captureClicks: Boolean = false,
        captureKeystrokes: Boolean = false,
        recordCamera: Boolean = false,
        startPaused: Boolean = false,
        onError: (String) -> Unit,
    ): Boolean {
        synchronized(stateLock) {
            if (isStarting || _state.value.isBusy) return false
            isStarting = true
            cancelRequestedWhileStarting = false
        }
        try {
            val isGif = selection.videoFormat == CaptureVideoFormat.GIF
            val outDir = CaptureTempCleanup.defaultCaptureTempDir().apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val tempMp4 = File(outDir, "capture-$stamp.mp4")
            val finalTarget = if (isGif) File(outDir, "capture-$stamp.gif") else tempMp4

            val captureMic = !isGif && (selection.audioSource == CaptureAudioSource.MICROPHONE || selection.audioSource == CaptureAudioSource.BOTH)
            val captureSys = !isGif && (selection.audioSource == CaptureAudioSource.SYSTEM || selection.audioSource == CaptureAudioSource.BOTH)
            currentFps = if (isGif) 10 else fps.coerceIn(15, 60)

            val ffmpegAvailable = resolveFfmpegPath() != null
            if (isGif && !ffmpegAvailable) {
                // Pure-JVM GIF fallback: sample BGRA frames directly
                val list = mutableListOf<BgraFrame>()
                synchronized(stateLock) {
                    if (cancelRequestedWhileStarting || _state.value.isBusy) return false
                    gifFrames = list
                    targetFile = finalTarget
                    activeHandle = -1L
                    if (startPaused) {
                        pendingGifSelection = selection
                        _state.value = VideoRecordingState(
                            isPreparing = true,
                            isRecording = false,
                            isStopping = false,
                            isPaused = false,
                            isMicMuted = false,
                            elapsedSeconds = 0,
                            isGif = true,
                            hasMic = false,
                            outputPath = finalTarget.absolutePath,
                        )
                        return true
                    }
                    pendingGifSelection = null
                    _state.value = VideoRecordingState(
                        isPreparing = false,
                        isRecording = true,
                        isStopping = false,
                        isPaused = false,
                        isMicMuted = false,
                        elapsedSeconds = 0,
                        isGif = true,
                        hasMic = false,
                        outputPath = finalTarget.absolutePath,
                    )
                    startTimerLoop()
                    startGifSampleLoop(selection, list)
                }
                trayController.setRecording(true)
                return true
            }

            val startRes = platform.startVideoRecording(
                outputMp4Path = tempMp4.absolutePath,
                x = selection.x,
                y = selection.y,
                w = selection.width,
                h = selection.height,
                windowId = selection.windowId,
                options = VideoRecordingOptions(
                    fps = currentFps,
                    quality = quality,
                    captureMic = captureMic,
                    captureSystemAudio = captureSys,
                    captureClicks = captureClicks,
                    captureKeystrokes = captureKeystrokes,
                    recordCamera = recordCamera,
                    startPaused = startPaused,
                ),
            )
            if (startRes.isFailure) {
                onError(startRes.exceptionOrNull()?.message ?: "Impossible de démarrer la capture vidéo")
                return false
            }
            val newHandle = startRes.getOrThrow()
            var cancelledDuringStart = false
            synchronized(stateLock) {
                if (cancelRequestedWhileStarting) {
                    cancelledDuringStart = true
                } else {
                    activeHandle = newHandle
                    targetFile = tempMp4
                    gifFrames = null
                    pendingGifSelection = null
                    _state.value = VideoRecordingState(
                        isPreparing = startPaused,
                        isRecording = !startPaused,
                        isStopping = false,
                        isPaused = false,
                        isMicMuted = false,
                        elapsedSeconds = 0,
                        isGif = isGif,
                        hasMic = captureMic,
                        hasCamera = recordCamera,
                        isCameraHidden = false,
                        outputPath = finalTarget.absolutePath,
                    )
                    if (!startPaused) {
                        startTimerLoop()
                    }
                }
            }
            if (cancelledDuringStart) {
                runCatching { platform.stopVideoRecording(newHandle) }
                runCatching { tempMp4.delete() }
                return false
            }
            if (!startPaused) {
                trayController.setRecording(true)
            }
            return true
        } finally {
            synchronized(stateLock) {
                isStarting = false
                cancelRequestedWhileStarting = false
            }
        }
    }

    fun activatePreparedRecording(): Boolean {
        val handle: Long
        synchronized(stateLock) {
            val cur = _state.value
            if (!cur.isPreparing || cur.isStopping || activeHandle == 0L) return false
            handle = activeHandle
            val gifSel = pendingGifSelection
            val frames = gifFrames
            pendingGifSelection = null
            _state.value = cur.copy(
                isPreparing = false,
                isRecording = true,
                isPaused = false,
                elapsedSeconds = 0,
            )
            startTimerLoop()
            if (handle == -1L && gifSel != null && frames != null) {
                startGifSampleLoop(gifSel, frames)
            }
        }
        if (handle > 0L) {
            platform.resumeVideoRecording(handle)
        }
        trayController.setRecording(true)
        return true
    }

    fun togglePause() {
        val handle: Long
        val next: Boolean
        synchronized(stateLock) {
            val cur = _state.value
            if (!cur.isRecording || cur.isStopping) return
            next = !cur.isPaused
            handle = activeHandle
            _state.value = cur.copy(isPaused = next)
        }
        if (handle > 0L) {
            if (next) platform.pauseVideoRecording(handle) else platform.resumeVideoRecording(handle)
        }
    }

    fun toggleMicMute() {
        val handle: Long
        val next: Boolean
        synchronized(stateLock) {
            val cur = _state.value
            if (!cur.isRecording || cur.isStopping || !cur.hasMic) return
            next = !cur.isMicMuted
            handle = activeHandle
            _state.value = cur.copy(isMicMuted = next)
        }
        if (handle > 0L) {
            platform.setVideoMicMuted(handle, next)
        }
    }

    fun toggleCameraHidden() {
        val handle: Long
        val next: Boolean
        synchronized(stateLock) {
            val cur = _state.value
            if (!cur.isRecording || cur.isStopping || !cur.hasCamera) return
            next = !cur.isCameraHidden
            handle = activeHandle
            _state.value = cur.copy(isCameraHidden = next)
        }
        if (handle > 0L) {
            platform.setVideoCameraHidden(handle, next)
        }
    }

    suspend fun stop(): Result<Pair<File, VideoRecordingState>> = withContext(Dispatchers.IO) {
        lifecycleMutex.withLock {
            val snapshot: VideoRecordingState
            val handle: Long
            val srcFile: File?
            val frames: List<BgraFrame>
            synchronized(stateLock) {
                val cur = _state.value
                if (!cur.isRecording) {
                    return@withLock Result.failure(IllegalStateException("No active recording"))
                }
                snapshot = cur
                handle = activeHandle
                srcFile = targetFile
                frames = gifFrames?.let { list -> synchronized(list) { list.toList() } }.orEmpty()
                activeHandle = 0L
                targetFile = null
                gifFrames = null
                timerJob?.cancel()
                gifSampleJob?.cancel()
                timerJob = null
                gifSampleJob = null
                _state.value = cur.copy(isRecording = false, isStopping = true)
            }
            trayController.setRecording(false)

            try {
                if (srcFile == null) {
                    return@withLock Result.failure(IllegalStateException("Missing recording target"))
                }

                if (handle == -1L) {
                    val ok = AnimatedGifEncoder.encodeFromBgraFrames(frames, delayMs = 100, outFile = srcFile)
                    return@withLock if (ok && srcFile.isFile && srcFile.length() > 0L) {
                        Result.success(srcFile to snapshot)
                    } else {
                        runCatching { srcFile.delete() }
                        Result.failure(IllegalStateException("Échec de l'encodage GIF"))
                    }
                }

                val stopped = platform.stopVideoRecording(handle)
                if (stopped.isFailure) {
                    runCatching { srcFile.delete() }
                    return@withLock Result.failure(stopped.exceptionOrNull()!!)
                }

                if (snapshot.isGif) {
                    val gifFile = File(srcFile.parentFile, srcFile.nameWithoutExtension + ".gif")
                    val ffmpeg = resolveFfmpegPath()
                    val converted = if (ffmpeg != null) convertMp4ToGifWithFfmpeg(ffmpeg, srcFile, gifFile) else false
                    runCatching { srcFile.delete() }
                    if (converted && gifFile.isFile && gifFile.length() > 0L) {
                        Result.success(gifFile to snapshot)
                    } else {
                        runCatching { gifFile.delete() }
                        Result.failure(IllegalStateException("Échec de conversion GIF"))
                    }
                } else {
                    if (srcFile.isFile && srcFile.length() > 0L) {
                        Result.success(srcFile to snapshot)
                    } else {
                        runCatching { srcFile.delete() }
                        Result.failure(IllegalStateException("Fichier vidéo vide"))
                    }
                }
            } finally {
                synchronized(stateLock) {
                    _state.value = VideoRecordingState()
                }
            }
        }
    }

    fun cancel(onComplete: (() -> Unit)? = null) {
        synchronized(stateLock) {
            if (isStarting) {
                cancelRequestedWhileStarting = true
            }
        }
        scope.launch(Dispatchers.IO) {
            try {
                lifecycleMutex.withLock {
                    val handle: Long
                    val srcFile: File?
                    synchronized(stateLock) {
                        val cur = _state.value
                        if (isStarting) {
                            cancelRequestedWhileStarting = true
                        }
                        handle = activeHandle
                        srcFile = targetFile
                        if (handle == 0L && srcFile == null && !cur.isRecording && !cur.isPreparing) {
                            return@withLock
                        }
                        activeHandle = 0L
                        targetFile = null
                        gifFrames = null
                        pendingGifSelection = null
                        timerJob?.cancel()
                        gifSampleJob?.cancel()
                        timerJob = null
                        gifSampleJob = null
                        _state.value = cur.copy(isPreparing = false, isRecording = false, isStopping = true)
                    }
                    trayController.setRecording(false)
                    try {
                        if (handle > 0L) {
                            runCatching { platform.stopVideoRecording(handle) }
                        }
                        srcFile?.let { runCatching { it.delete() } }
                    } finally {
                        synchronized(stateLock) {
                            _state.value = VideoRecordingState()
                        }
                    }
                }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    private fun startGifSampleLoop(selection: RegionSelectionResult, list: MutableList<BgraFrame>) {
        gifSampleJob?.cancel()
        gifSampleJob = scope.launch(Dispatchers.IO) {
            while (isActive && _state.value.isRecording) {
                if (!_state.value.isPaused && list.size < 300) {
                    platform.captureRectBgra(selection.x, selection.y, selection.width, selection.height)?.let { frame ->
                        synchronized(list) { list += frame }
                    }
                }
                delay(100L)
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            var keepRunning = true
            while (isActive && keepRunning) {
                delay(1_000L)
                synchronized(stateLock) {
                    val cur = _state.value
                    if (!cur.isRecording || cur.isStopping) {
                        keepRunning = false
                    } else if (!cur.isPaused) {
                        _state.value = cur.copy(elapsedSeconds = cur.elapsedSeconds + 1)
                    }
                }
            }
        }
    }

    private fun convertMp4ToGifWithFfmpeg(ffmpeg: String, mp4: File, gif: File): Boolean = runCatching {
        val proc = ProcessBuilder(
            ffmpeg, "-y",
            "-i", mp4.absolutePath,
            "-vf", "fps=12,scale=720:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse",
            gif.absolutePath,
        ).redirectError(ProcessBuilder.Redirect.DISCARD)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
        val finished = proc.waitFor(30, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching false
        }
        proc.exitValue() == 0 && gif.isFile && gif.length() > 0L
    }.getOrDefault(false)

    private fun resolveFfmpegPath(): String? {
        val candidates = listOf(
            System.getenv("NOTEELUS_FFMPEG"),
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
        ).filterNotNull() + System.getenv("PATH").orEmpty().split(File.pathSeparator).flatMap {
            listOf(File(it, "ffmpeg").absolutePath, File(it, "ffmpeg.exe").absolutePath)
        }
        return candidates.firstOrNull { File(it).let { f -> f.isFile && f.canExecute() } }
    }
}
