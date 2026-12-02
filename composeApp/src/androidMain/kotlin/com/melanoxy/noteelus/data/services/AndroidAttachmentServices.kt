package com.melanoxy.noteelus.data.services

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitNotInitializedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// The app Android picks for the file's kind. The file stays in the app's own folder: another app
// reads it through the FileProvider of the manifest, for as long as it shows it. It opens from the
// activity FileKit holds, so it stays in the app's task
class IntentFileOpener : FileOpener {

    override suspend fun open(path: String) {
        val context = FileKit.currentContext ?: throw FileKitNotInitializedException()
        // The authority the manifest gives, from the package, so that it matches on every build
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(path.substringAfterLast('.', "").lowercase()) ?: "*/*"
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, type)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Only an activity can start one in its own task
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // No app for the kind throws ActivityNotFoundException, which the pane says
        withContext(Dispatchers.Main) { context.startActivity(view) }
    }
}

// MediaPlayer plays every sound the pane shows, .m4a included
class MediaSoundPlayer(private val vault: () -> ContainerVault? = { null }) : SoundPlayer {

    override fun playsItself(name: String) = true

    override suspend fun load(path: String): Sound = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val player = MediaPlayer()
        try {
            if (dataSource != null) {
                player.setDataSource(dataSource)
            } else {
                java.io.FileInputStream(path).use { player.setDataSource(it.fd) }
            }
            player.prepare()
        } catch (e: Throwable) {
            runCatching { player.release() }
            runCatching { dataSource?.close() }
            throw e
        }
        MediaSound(player, dataSource)
    }
}

// A MediaPlayer that has played to its end starts again from the beginning
private class MediaSound(
    private val player: MediaPlayer,
    private val dataSource: SealedMediaDataSource?,
) : Sound {
    private var isReleased = false
    private var volume = 1f
    private var isMuted = false

    override val durationMillis get() = if (isReleased) 0L else player.duration.toLong()
    override val positionMillis get() = if (isReleased) 0L else player.currentPosition.toLong()
    override val isPlaying get() = !isReleased && player.isPlaying
    override fun play() = player.start()
    override fun pause() = player.pause()

    override fun seekTo(positionMillis: Long) {
        if (isReleased) return
        val target = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            player.seekTo(target, MediaPlayer.SEEK_CLOSEST)
        } else {
            player.seekTo(target.toInt())
        }
    }

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        applyAudio()
    }

    override fun setMuted(muted: Boolean) {
        this.isMuted = muted
        applyAudio()
    }

    private fun applyAudio() {
        if (isReleased) return
        val effective = if (isMuted) 0f else volume
        player.setVolume(effective, effective)
    }

    override fun release() {
        isReleased = true
        try {
            player.release()
        } finally {
            runCatching { dataSource?.close() }
        }
    }
}
