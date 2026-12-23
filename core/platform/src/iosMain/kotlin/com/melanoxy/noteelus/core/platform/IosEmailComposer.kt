package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToFile
import platform.MessageUI.MFMailComposeResult
import platform.MessageUI.MFMailComposeViewController
import platform.MessageUI.MFMailComposeViewControllerDelegateProtocol
import platform.UIKit.UIActivityItemSourceProtocol
import platform.UIKit.UIActivityType
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.NSObject

/**
 * iOS native email composer using `MFMailComposeViewController` when Apple Mail is configured,
 * falling back to `UIActivityViewController` (with staged attachment URLs) otherwise.
 */
class IosEmailComposer : EmailComposer {

    // Retain delegate strongly until mailComposeController:didFinishWithResult:error: completes
    private val activeDelegates = mutableSetOf<MFMailComposeViewControllerDelegateProtocol>()

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun compose(draft: EmailDraft): EmailComposeResult = withContext(Dispatchers.Main) {
        val presenter = topViewController()
            ?: return@withContext EmailComposeResult.Failed(IllegalStateException("No view controller to present email composer"))

        try {
            if (MFMailComposeViewController.canSendMail()) {
                val controller = MFMailComposeViewController()
                val delegate = object : NSObject(), MFMailComposeViewControllerDelegateProtocol {
                    override fun mailComposeController(
                        controller: MFMailComposeViewController,
                        didFinishWithResult: MFMailComposeResult,
                        error: NSError?,
                    ) {
                        controller.dismissViewControllerAnimated(true) {
                            activeDelegates.remove(this)
                        }
                    }
                }
                activeDelegates.add(delegate)
                controller.mailComposeDelegate = delegate
                controller.setSubject(draft.subject)
                when {
                    !draft.htmlBody.isNullOrEmpty() -> controller.setMessageBody(draft.htmlBody, isHTML = true)
                    !draft.plainBody.isNullOrEmpty() -> controller.setMessageBody(draft.plainBody, isHTML = false)
                }
                for (attachment in draft.attachments) {
                    val safeName = sanitizeEmailFileName(attachment.fileName)
                    controller.addAttachmentData(
                        attachment = attachment.bytes.toNSData(),
                        mimeType = attachment.mimeType,
                        fileName = safeName,
                    )
                }
                presenter.presentViewController(controller, animated = true, completion = null)
                EmailComposeResult.Opened
            } else {
                val activityItems = mutableListOf<Any>()
                val body = draft.plainBody.orEmpty()
                if (draft.subject.isNotEmpty() || body.isNotEmpty()) {
                    activityItems.add(EmailActivityItem(draft.subject, body))
                }
                val tempUrls = stageAttachments(draft.attachments)
                activityItems.addAll(tempUrls)
                if (activityItems.isEmpty()) {
                    return@withContext EmailComposeResult.NoEmailClient
                }
                val sheet = UIActivityViewController(
                    activityItems = activityItems,
                    applicationActivities = null,
                )
                sheet.popoverPresentationController?.let { popover ->
                    popover.sourceView = presenter.view
                    popover.sourceRect = presenter.view.bounds.useContents {
                        CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
                    }
                    popover.permittedArrowDirections = 0u
                }
                presenter.presentViewController(sheet, animated = true, completion = null)
                EmailComposeResult.Opened
            }
        } catch (e: Throwable) {
            EmailComposeResult.Failed(e)
        }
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

    @OptIn(ExperimentalForeignApi::class)
    private fun stageAttachments(attachments: List<EmailAttachment>): List<NSURL> {
        if (attachments.isEmpty()) return emptyList()
        val fm = NSFileManager.defaultManager
        val dir = "${NSTemporaryDirectory()}noteelus-email-drafts/${NSUUID().UUIDString}"
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        val used = mutableSetOf<String>()
        return attachments.mapNotNull { att ->
            val name = uniqueFileName(sanitizeEmailFileName(att.fileName), used)
            val path = "$dir/$name"
            if (att.bytes.toNSData().writeToFile(path, atomically = true)) {
                NSURL.fileURLWithPath(path)
            } else {
                null
            }
        }
    }

    private fun uniqueFileName(name: String, used: MutableSet<String>): String {
        if (used.add(name.lowercase())) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 2
        while (true) {
            val candidate = "$base-$counter$ext"
            if (used.add(candidate.lowercase())) return candidate
            counter++
        }
    }
}

private class EmailActivityItem(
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
