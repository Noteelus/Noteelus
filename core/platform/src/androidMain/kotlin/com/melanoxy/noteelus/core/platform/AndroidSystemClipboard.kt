package com.melanoxy.noteelus.core.platform

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import java.util.concurrent.atomic.AtomicInteger

// The phone's clipboard, as the lock of an encrypted container reads and empties it. Android 10 and
// later give it only to the app in front: a lock that comes in the background leaves it as it is
class AndroidSystemClipboard(context: Context) : SystemClipboard {
    private val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val suppressNextChangeCount = AtomicInteger(0)

    override fun text(): String? = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    override fun clear() {
        suppressNextChangeCount.incrementAndGet()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.clearPrimaryClip() else manager.setPrimaryClip(ClipData.newPlainText("", ""))
        } catch (t: Throwable) {
            suppressNextChangeCount.updateAndGet { if (it > 0) it - 1 else 0 }
            throw t
        }
    }

    override val isReadOnlyInFront: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    // Marked sensitive: Android 13 and later then show « Copié » without the text in their preview
    override fun copy(text: String) {
        val clip = ClipData.newPlainText("", text)
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        suppressNextChangeCount.incrementAndGet()
        try {
            manager.setPrimaryClip(clip)
        } catch (t: Throwable) {
            suppressNextChangeCount.updateAndGet { if (it > 0) it - 1 else 0 }
            throw t
        }
    }

    override fun copySensitive(text: String) = copy(text)

    override fun copyRich(text: String, html: String): Boolean {
        suppressNextChangeCount.incrementAndGet()
        return try {
            manager.setPrimaryClip(ClipData.newHtmlText("", text, html))
            true
        } catch (t: Throwable) {
            suppressNextChangeCount.updateAndGet { if (it > 0) it - 1 else 0 }
            throw t
        }
    }

    override fun addOnChangedListener(listener: () -> Unit): () -> Unit {
        val cb = ClipboardManager.OnPrimaryClipChangedListener {
            if (suppressNextChangeCount.get() > 0) {
                suppressNextChangeCount.updateAndGet { if (it > 0) it - 1 else 0 }
            } else {
                // Never read manager.primaryClip here (would trigger Android 12+ paste toast).
                listener()
            }
        }
        runCatching { manager.addPrimaryClipChangedListener(cb) }
        return { runCatching { manager.removePrimaryClipChangedListener(cb) } }
    }

    // The description says when the text was copied, and reading it shows no message: a text copied
    // before the container was opened is not read, so that the system does not say « Noteelus a collé
    // depuis le presse-papiers » for a text that cannot hold anything of it
    override fun textCopiedSince(millis: Long): String? {
        val description = manager.primaryClipDescription ?: return null
        if (!description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) && !description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) return null
        if (description.timestamp in 1 until millis) return null
        return text()
    }
}
