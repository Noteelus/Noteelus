package com.melanoxy.noteelus.data.services

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.melanoxy.noteelus.data.vault.SystemClipboard

// The phone's clipboard, as the lock of an encrypted container reads and empties it. Android 10 and
// later give it only to the app in front: a lock that comes in the background leaves it as it is
class AndroidSystemClipboard(context: Context) : SystemClipboard {
    private val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    override fun text(): String? = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    override fun clear() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.clearPrimaryClip() else manager.setPrimaryClip(ClipData.newPlainText("", ""))
    }
}
