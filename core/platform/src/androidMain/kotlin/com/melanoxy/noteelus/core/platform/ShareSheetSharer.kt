package com.melanoxy.noteelus.core.platform

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.FileKitNotInitializedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val SHARE_CACHE_DIR = "share"
private const val SHARE_CACHE_STALE_MILLIS = 60L * 60L * 1000L

// The system's share sheet, with the title as the subject of a mail. It opens from the activity
// FileKit holds, so it stays in the app's task
class ShareSheetSharer : NoteSharer {

    override val copiesToClipboard = false
    override val supportsFileShare = true

    override suspend fun shareText(subject: String, text: String) {
        val context = FileKit.currentContext ?: throw FileKitNotInitializedException()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, null)
        // Only an activity can start one in its own task
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
    }

    override suspend fun shareFile(fileName: String, mimeType: String, bytes: ByteArray) {
        val context = FileKit.currentContext ?: throw FileKitNotInitializedException()
        val safeName = sanitizeEmailFileName(fileName)
        val uri = withContext(Dispatchers.IO) {
            val rootDir = File(context.cacheDir, SHARE_CACHE_DIR)
            if (!rootDir.exists()) rootDir.mkdirs()
            val cutoff = System.currentTimeMillis() - SHARE_CACHE_STALE_MILLIS
            rootDir.listFiles()?.forEach { entry ->
                if (entry.lastModified() < cutoff) entry.deleteRecursively()
            }
            val batchDir = File(rootDir, System.currentTimeMillis().toString()).apply { mkdirs() }
            val file = File(batchDir, safeName)
            file.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "application/octet-stream" }
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(safeName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, null).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
    }
}
