package com.melanoxy.noteelus.data.services

import android.app.Activity
import android.content.Intent
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitNotInitializedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The system's share sheet, with the title as the subject of a mail. It opens from the activity
// FileKit holds, so it stays in the app's task
class ShareSheetSharer : NoteSharer {

    override val copiesToClipboard = false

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
}
