package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardChangedNotification
import platform.UIKit.UIPasteboardOptionLocalOnly
import platform.darwin.NSObjectProtocol
import kotlin.time.Clock

// iOS clipboard backed by UIPasteboard.generalPasteboard. Tracks changeCount whenever Noteelus
// writes or the pasteboard changes while Noteelus is active so textCopiedSince() never reads
// another app's clipboard (avoiding iOS 16+ "Allow Paste" prompts on container lock).
@OptIn(ExperimentalForeignApi::class)
class IosSystemClipboard(
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : SystemClipboard {

    private var lastOwnChangeCount: Long? = null
    private var lastOwnCopyMillis: Long = 0L

    private val observer: NSObjectProtocol = NSNotificationCenter.defaultCenter.addObserverForName(
        name = UIPasteboardChangedNotification,
        `object` = null,
        queue = NSOperationQueue.mainQueue,
    ) { _ ->
        if (UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive) {
            recordOwnChange()
        }
    }

    private fun recordOwnChange() {
        lastOwnChangeCount = UIPasteboard.generalPasteboard.changeCount
        lastOwnCopyMillis = nowMillis()
    }

    override fun text(): String? = UIPasteboard.generalPasteboard.string

    override fun html(): String? = readNativeClipboardHtml()

    override fun clear() {
        UIPasteboard.generalPasteboard.setItems(emptyList<Any>())
    }

    override fun copy(text: String) {
        UIPasteboard.generalPasteboard.string = text
        recordOwnChange()
    }

    override fun copySensitive(text: String) {
        UIPasteboard.generalPasteboard.setItems(
            listOf(mapOf<Any?, Any?>("public.utf8-plain-text" to text)),
            options = mapOf<Any?, Any?>(UIPasteboardOptionLocalOnly to true),
        )
        recordOwnChange()
    }

    override fun copyRich(text: String, html: String): Boolean {
        val wrote = writeNativeRichClipboard(text, html)
        if (wrote) recordOwnChange()
        return wrote
    }

    override val isReadOnlyInFront: Boolean = true

    override fun textCopiedSince(millis: Long): String? {
        val pb = UIPasteboard.generalPasteboard
        if (lastOwnChangeCount == null || pb.changeCount != lastOwnChangeCount || lastOwnCopyMillis < millis) {
            return null
        }
        return pb.string
    }
}
