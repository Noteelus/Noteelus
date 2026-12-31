package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityItemSourceProtocol
import platform.UIKit.UIActivityType
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

// The system's share sheet, shown by the window in front, as FileKit shows its pickers. An iPad
// shows it in a popover, which Apple wants pointed at something: the middle of the window, with
// no arrow
class ShareSheetSharer : NoteSharer {

    override val copiesToClipboard = false
    override val supportsFileShare = true

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun shareText(subject: String, text: String) = withContext(Dispatchers.Main) {
        presentSheet(listOf(SharedNote(subject, text)))
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun shareFile(fileName: String, mimeType: String, bytes: ByteArray) {
        val url = withContext(Dispatchers.Default) {
            val fm = NSFileManager.defaultManager
            val baseDir = "${NSTemporaryDirectory()}noteelus-share/${NSUUID().UUIDString}"
            fm.createDirectoryAtPath(
                path = baseDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
            val safeName = sanitizeEmailFileName(fileName)
            val targetPath = "$baseDir/$safeName"
            val written = bytes.toNSData().writeToFile(targetPath, atomically = true)
            check(written) { "Could not stage file for sharing" }
            NSURL.fileURLWithPath(targetPath)
        }
        withContext(Dispatchers.Main) {
            presentSheet(listOf(url))
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun presentSheet(items: List<Any>) {
        val presenter = topViewController()
            ?: throw IllegalStateException("No window to show the share sheet")
        val sheet = UIActivityViewController(
            activityItems = items,
            applicationActivities = null,
        )
        sheet.popoverPresentationController?.let { popover -> // null on a phone
            popover.sourceView = presenter.view
            popover.sourceRect = presenter.view.bounds.useContents {
                CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
            }
            popover.permittedArrowDirections = 0u
        }
        presenter.presentViewController(sheet, animated = true, completion = null)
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
}

// The text, with the title as the subject of a mail
private class SharedNote(
    private val subject: String,
    private val text: String,
) : NSObject(), UIActivityItemSourceProtocol {

    override fun activityViewControllerPlaceholderItem(activityViewController: UIActivityViewController): Any = text

    @ObjCSignatureOverride
    override fun activityViewController(
        activityViewController: UIActivityViewController,
        itemForActivityType: UIActivityType,
    ): Any? = text

    @ObjCSignatureOverride
    override fun activityViewController(
        activityViewController: UIActivityViewController,
        subjectForActivityType: UIActivityType,
    ): String = subject
}
