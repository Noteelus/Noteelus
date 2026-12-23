package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityItemSourceProtocol
import platform.UIKit.UIActivityType
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

// The system's share sheet, shown by the window in front, as FileKit shows its pickers. An iPad
// shows it in a popover, which Apple wants pointed at something: the middle of the window, with
// no arrow
class ShareSheetSharer : NoteSharer {

    override val copiesToClipboard = false

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun shareText(subject: String, text: String) = withContext(Dispatchers.Main) {
        val root = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
            ?.keyWindow
            ?.rootViewController
            ?: throw IllegalStateException("No window to show the share sheet")

        val sheet = UIActivityViewController(
            activityItems = listOf(SharedNote(subject, text)),
            applicationActivities = null
        )
        sheet.popoverPresentationController?.let { popover -> // null on a phone
            popover.sourceView = root.view
            popover.sourceRect = root.view.bounds.useContents {
                CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
            }
            popover.permittedArrowDirections = 0u
        }
        root.presentViewController(sheet, animated = true, completion = null)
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
