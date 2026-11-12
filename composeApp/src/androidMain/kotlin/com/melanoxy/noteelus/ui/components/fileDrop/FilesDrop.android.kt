package com.melanoxy.noteelus.ui.components.fileDrop

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// A phone takes no drag of files from another app yet
actual fun Modifier.filesDropTarget(
    canDrop: () -> Boolean,
    onMove: (Offset) -> Unit,
    onExit: () -> Unit,
    onDrop: (files: List<PlatformFile>, at: Offset) -> Unit,
): Modifier = this

// What Ctrl+V of a hardware keyboard pastes that is no text: a picture the clipboard holds as a
// content address, as a gallery or a screenshot's share gives it. It is saved as a PNG, as the
// desktop's pasted picture is. A clipboard that also holds words keeps them: the field pastes those
class AndroidClipboardAttachments(private val context: Context) : ClipboardAttachments {
    override fun read(): ClipboardPaste? = runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = manager.primaryClip?.takeIf { it.itemCount > 0 } ?: return@runCatching null
        val item = clip.getItemAt(0)
        val uri = item.uri ?: return@runCatching null
        val hasWords = !item.text.isNullOrBlank() && !ADDRESS.matches(item.text.toString().trim())
        val isPicture = clip.description.hasMimeType("image/*") || context.contentResolver.getType(uri)?.startsWith("image/") == true
        if (hasWords || !isPicture) return@runCatching null
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
        val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        ClipboardPaste.Picture("${SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())}.png", png)
    }.getOrNull()
}

private val ADDRESS = Regex("https?://\\S+")
