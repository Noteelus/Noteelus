package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIDocumentInteractionControllerDelegateProtocol
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

// The Quick Look preview of the file, with its share button to open it in another app. Falls back
// to the native Share / Open-in sheet when Quick Look cannot preview the file type (e.g. .conf).
class QuickLookFileOpener : FileOpener {

    // UIKit holds neither the controller nor its delegate: without these, the preview never shows
    private var shown: UIDocumentInteractionController? = null
    private var presenter: Presenter? = null

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun open(path: String) = withContext(Dispatchers.Main) {
        val top = topViewController()
            ?: throw IllegalStateException("No window to show the file")
        val url = NSURL.fileURLWithPath(path)
        val controller = UIDocumentInteractionController.interactionControllerWithURL(url)
        val delegate = Presenter(top)
        controller.delegate = delegate
        shown = controller
        presenter = delegate
        if (!controller.presentPreviewAnimated(true)) {
            val sheet = UIActivityViewController(
                activityItems = listOf(url),
                applicationActivities = null,
            )
            sheet.popoverPresentationController?.let { popover ->
                popover.sourceView = top.view
                popover.sourceRect = top.view.bounds.useContents {
                    CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
                }
                popover.permittedArrowDirections = 0u
            }
            top.presentViewController(sheet, animated = true, completion = null)
        }
    }

    private fun topViewController(): UIViewController? {
        val root = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
            ?.keyWindow
            ?.rootViewController
            ?: return null
        var current = root
        while (current.presentedViewController != null) {
            current = current.presentedViewController!!
        }
        return current
    }

    private class Presenter(private val root: UIViewController) : NSObject(), UIDocumentInteractionControllerDelegateProtocol {
        override fun documentInteractionControllerViewControllerForPreview(controller: UIDocumentInteractionController): UIViewController = root
    }
}

// AVAudioPlayer plays every sound the pane shows, .m4a included
class AvSoundPlayer : SoundPlayer {

    override fun playsItself(name: String) = true

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun load(path: String): Sound {
        // A sound the user asked for plays even when the phone is set to silent
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
        AVAudioSession.sharedInstance().setActive(true, error = null)
        val player = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null)
        check(player.prepareToPlay()) { "This sound cannot be read" }
        return AvSound(player)
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? = withContext(Dispatchers.Default) {
        val safeBuckets = buckets.coerceIn(8, 2048)
        runCatching {
            val url = NSURL.fileURLWithPath(path)
            val audioFile = AVAudioFile(forReading = url, error = null)
            val totalFrames = audioFile.length
            val sampleRate = audioFile.processingFormat.sampleRate.coerceAtLeast(1.0)
            val durationMillis = ((totalFrames.toDouble() / sampleRate) * 1000.0).roundToLong().coerceAtLeast(0L)
            if (totalFrames <= 0L) return@runCatching null
            val peaks = FloatArray(safeBuckets)
            val sumSq = DoubleArray(safeBuckets)
            val counts = IntArray(safeBuckets)
            val chunkSize = 4096u
            val buffer = AVAudioPCMBuffer(pCMFormat = audioFile.processingFormat, frameCapacity = chunkSize)
            var frameCursor = 0L
            while (frameCursor < totalFrames) {
                if (!audioFile.readIntoBuffer(buffer, error = null)) break
                val framesRead = buffer.frameLength.toInt()
                if (framesRead <= 0) break
                val chData = buffer.floatChannelData
                val ch0 = chData?.get(0)
                if (ch0 != null) {
                    for (i in 0 until framesRead) {
                        val amp = min(1f, abs(ch0[i]))
                        val b = ((frameCursor * safeBuckets) / totalFrames).toInt().coerceIn(0, safeBuckets - 1)
                        if (amp > peaks[b]) peaks[b] = amp
                        sumSq[b] += amp.toDouble() * amp.toDouble()
                        counts[b] += 1
                        frameCursor++
                    }
                } else {
                    frameCursor += framesRead
                }
            }
            val maxPeak = peaks.maxOrNull() ?: 0f
            val scale = if (maxPeak > 0.02f && maxPeak < 0.85f) min(1f / maxPeak, 3f) else 1f
            val rms = FloatArray(safeBuckets)
            for (b in 0 until safeBuckets) {
                val p = (peaks[b] * scale).coerceIn(0f, 1f)
                peaks[b] = p
                val r = if (counts[b] > 0) (sqrt(sumSq[b] / counts[b]) * scale).toFloat() else 0f
                rms[b] = r.coerceIn(0f, p)
            }
            AudioWaveform(peaks = peaks, rms = rms, durationMillis = durationMillis)
        }.getOrNull()
    }
}

// An AVAudioPlayer that has played to its end is back at the beginning
private class AvSound(private val player: AVAudioPlayer) : Sound {
    private var volume = 1f
    private var isMuted = false

    override val durationMillis get() = (player.duration * 1000).toLong()
    override val positionMillis get() = (player.currentTime * 1000).toLong()
    override val isPlaying get() = player.playing
    override fun play() {
        player.play()
    }
    override fun pause() = player.pause()

    override fun seekTo(positionMillis: Long) {
        val target = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L))
        player.currentTime = target / 1000.0
    }

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        player.volume = if (isMuted) 0f else this.volume
    }

    override fun setMuted(muted: Boolean) {
        this.isMuted = muted
        player.volume = if (isMuted) 0f else this.volume
    }

    override fun setLooping(looping: Boolean) {
        player.numberOfLoops = if (looping) -1 else 0
    }

    override fun release() = player.stop()
}
