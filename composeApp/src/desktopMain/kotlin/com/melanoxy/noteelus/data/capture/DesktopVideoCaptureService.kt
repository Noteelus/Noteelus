package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.ui.capture.RegionSelectionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class VideoRecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isMicMuted: Boolean = false,
    val elapsedSeconds: Int = 0,
    val isGif: Boolean = false,
    val hasMic: Boolean = false,
    val outputPath: String? = null,
)

class DesktopVideoCaptureService(
    private val platform: DesktopCapturePlatform,
    private val trayController: DesktopTrayController,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(VideoRecordingState())
    val state: StateFlow<VideoRecordingState> = _state.asStateFlow()

    @Volatile
    private var activeHandle: Long = 0L
    @Volatile
    private var gifFrames: MutableList<BgraFrame>? = null
    private var timerJob: Job? = null
    private var gifSampleJob: Job? = null
    private var targetFile: File? = null
    private var currentFps: Int = 30

    fun start(
        selection: RegionSelectionResult,
        fps: Int,
        onError: (String) -> Unit,
    ): Boolean {
        if (_state.value.isRecording) return false
        val isGif = selection.videoFormat == CaptureVideoFormat.GIF
        val outDir = File(System.getProperty("java.io.tmpdir"), "noteelus-captures").apply { mkdirs() }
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
            gifFrames = list
            targetFile = finalTarget
            activeHandle = -1L
            _state.value = VideoRecordingState(
                isRecording = true,
                isPaused = false,
                isMicMuted = false,
                elapsedSeconds = 0,
                isGif = true,
                hasMic = false,
                outputPath = finalTarget.absolutePath,
            )
            trayController.setRecording(true)
            startTimerLoop()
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
            return true
        }

        val startRes = platform.startVideoRecording(
            outputMp4Path = tempMp4.absolutePath,
            x = selection.x,
            y = selection.y,
            w = selection.width,
            h = selection.height,
            windowId = selection.windowId,
            fps = currentFps,
            captureMic = captureMic,
            captureSystemAudio = captureSys,
        )
        if (startRes.isFailure) {
            onError(startRes.exceptionOrNull()?.message ?: "Impossible de démarrer la capture vidéo")
            return false
        }
        activeHandle = startRes.getOrThrow()
        targetFile = tempMp4
        gifFrames = null
        _state.value = VideoRecordingState(
            isRecording = true,
            isPaused = false,
            isMicMuted = false,
            elapsedSeconds = 0,
            isGif = isGif,
            hasMic = captureMic,
            outputPath = finalTarget.absolutePath,
        )
        trayController.setRecording(true)
        startTimerLoop()
        return true
    }

    fun togglePause() {
        val cur = _state.value
        if (!cur.isRecording) return
        val next = !cur.isPaused
        if (activeHandle > 0L) {
            if (next) platform.pauseVideoRecording(activeHandle) else platform.resumeVideoRecording(activeHandle)
        }
        _state.value = cur.copy(isPaused = next)
    }

    fun toggleMicMute() {
        val cur = _state.value
        if (!cur.isRecording || !cur.hasMic) return
        val next = !cur.isMicMuted
        if (activeHandle > 0L) {
            platform.setVideoMicMuted(activeHandle, next)
        }
        _state.value = cur.copy(isMicMuted = next)
    }

    suspend fun stop(): Result<Pair<File, VideoRecordingState>> = withContext(Dispatchers.IO) {
        val snapshot = _state.value
        timerJob?.cancel()
        gifSampleJob?.cancel()
        timerJob = null
        gifSampleJob = null
        trayController.setRecording(false)
        _state.value = VideoRecordingState()

        val handle = activeHandle
        activeHandle = 0L
        val srcFile = targetFile ?: return@withContext Result.failure(IllegalStateException("Missing recording target"))

        if (handle == -1L) {
            val frames = gifFrames?.let { list -> synchronized(list) { list.toList() } }.orEmpty()
            gifFrames = null
            val ok = AnimatedGifEncoder.encodeFromBgraFrames(frames, delayMs = 100, outFile = srcFile)
            return@withContext if (ok) Result.success(srcFile to snapshot)
            else Result.failure(IllegalStateException("Échec de l'encodage GIF"))
        }

        val stopped = platform.stopVideoRecording(handle)
        targetFile = null
        if (stopped.isFailure) {
            runCatching { srcFile.delete() }
            return@withContext Result.failure(stopped.exceptionOrNull()!!)
        }

        if (snapshot.isGif) {
            val gifFile = File(srcFile.parentFile, srcFile.nameWithoutExtension + ".gif")
            val ffmpeg = resolveFfmpegPath()
            val converted = if (ffmpeg != null) convertMp4ToGifWithFfmpeg(ffmpeg, srcFile, gifFile) else false
            runCatching { srcFile.delete() }
            if (converted && gifFile.isFile) Result.success(gifFile to snapshot)
            else {
                runCatching { gifFile.delete() }
                Result.failure(IllegalStateException("Échec de conversion GIF"))
            }
        } else {
            if (srcFile.isFile && srcFile.length() > 0L) Result.success(srcFile to snapshot)
            else {
                runCatching { srcFile.delete() }
                Result.failure(IllegalStateException("Fichier vidéo vide"))
            }
        }
    }

    fun cancel() {
        scope.launch(Dispatchers.IO) {
            val handle = activeHandle
            activeHandle = 0L
            timerJob?.cancel()
            gifSampleJob?.cancel()
            timerJob = null
            gifSampleJob = null
            gifFrames = null
            trayController.setRecording(false)
            _state.value = VideoRecordingState()
            if (handle > 0L) {
                runCatching { platform.stopVideoRecording(handle) }
            }
            targetFile?.let { runCatching { it.delete() } }
            targetFile = null
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _state.value.isRecording) {
                delay(1_000L)
                val cur = _state.value
                if (cur.isRecording && !cur.isPaused) {
                    _state.value = cur.copy(elapsedSeconds = cur.elapsedSeconds + 1)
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
        proc.waitFor(30, TimeUnit.SECONDS) && proc.exitValue() == 0 && gif.isFile && gif.length() > 0L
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
