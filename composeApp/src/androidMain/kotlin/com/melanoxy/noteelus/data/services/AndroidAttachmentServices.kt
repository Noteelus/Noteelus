package com.melanoxy.noteelus.data.services

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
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
class MediaSoundPlayer : SoundPlayer {

    override fun playsItself(name: String) = true

    override fun load(path: String): Sound {
        val player = MediaPlayer()
        try {
            player.setDataSource(path)
            player.prepare()
        } catch (e: Exception) {
            player.release()
            throw e
        }
        return MediaSound(player)
    }
}

// A MediaPlayer that has played to its end starts again from the beginning
private class MediaSound(private val player: MediaPlayer) : Sound {
    override val durationMillis get() = player.duration.toLong()
    override val positionMillis get() = player.currentPosition.toLong()
    override val isPlaying get() = player.isPlaying
    override fun play() = player.start()
    override fun pause() = player.pause()
    override fun release() = player.release()
}
