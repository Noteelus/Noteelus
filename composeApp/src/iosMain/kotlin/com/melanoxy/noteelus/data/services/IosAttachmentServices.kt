package com.melanoxy.noteelus.data.services

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIDocumentInteractionControllerDelegateProtocol
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject

// The Quick Look preview of the file, with its share button to open it in another app. It is shown
// by the window in front, as the share sheet is
class QuickLookFileOpener : FileOpener {

    // UIKit holds neither the controller nor its delegate: without these, the preview never shows
    private var shown: UIDocumentInteractionController? = null
    private var presenter: Presenter? = null

    override suspend fun open(path: String) = withContext(Dispatchers.Main) {
        val root = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
            ?.keyWindow
            ?.rootViewController
            ?: throw IllegalStateException("No window to show the file")
        val controller = UIDocumentInteractionController.interactionControllerWithURL(NSURL.fileURLWithPath(path))
        val delegate = Presenter(root)
        controller.delegate = delegate
        shown = controller
        presenter = delegate
        check(controller.presentPreviewAnimated(true)) { "No preview for this file" }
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

    override fun release() = player.stop()
}
