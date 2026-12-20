package com.melanoxy.noteelus.data.services

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val EMAIL_CACHE_DIR = "email"
private const val EMAIL_CACHE_STALE_MILLIS = 60L * 60L * 1000L

/**
 * Android native email composer using `mailto:` selector intents and `FileProvider` URIs
 * staged under `cacheDir/email/`.
 */
class AndroidEmailComposer : EmailComposer {

    override suspend fun compose(draft: EmailDraft): EmailComposeResult {
        val context = FileKit.currentContext
            ?: return EmailComposeResult.Failed(IllegalStateException("No Android context available"))

        val stagedUris = if (draft.attachments.isNotEmpty()) {
            try {
                withContext(Dispatchers.IO) {
                    val rootDir = File(context.cacheDir, EMAIL_CACHE_DIR)
                    if (!rootDir.exists()) rootDir.mkdirs()
                    pruneStaleDirs(rootDir)
                    val batchDir = File(rootDir, System.currentTimeMillis().toString()).apply { mkdirs() }
                    val usedNames = mutableSetOf<String>()
                    val authority = "${context.packageName}.fileprovider"
                    draft.attachments.map { att ->
                        val uniqueName = uniqueFileName(sanitizeEmailFileName(att.fileName), usedNames)
                        val file = File(batchDir, uniqueName)
                        file.writeBytes(att.bytes)
                        att to FileProvider.getUriForFile(context, authority, file)
                    }
                }
            } catch (e: Throwable) {
                return EmailComposeResult.Failed(e)
            }
        } else {
            emptyList()
        }

        val mailtoSelector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val intent = when (stagedUris.size) {
            0 -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                if (draft.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                if (!draft.plainBody.isNullOrEmpty()) putExtra(Intent.EXTRA_TEXT, draft.plainBody)
                if (!draft.htmlBody.isNullOrEmpty()) putExtra(Intent.EXTRA_HTML_TEXT, draft.htmlBody)
            }
            1 -> {
                val (att, uri) = stagedUris.single()
                Intent(Intent.ACTION_SEND).apply {
                    type = att.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    if (draft.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                    if (!draft.plainBody.isNullOrEmpty()) putExtra(Intent.EXTRA_TEXT, draft.plainBody)
                    if (!draft.htmlBody.isNullOrEmpty()) putExtra(Intent.EXTRA_HTML_TEXT, draft.htmlBody)
                    clipData = ClipData.newRawUri(att.fileName, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    selector = mailtoSelector
                }
            }
            else -> {
                val uris = ArrayList<Uri>(stagedUris.size)
                var clip: ClipData? = null
                for ((att, uri) in stagedUris) {
                    uris.add(uri)
                    val item = ClipData.Item(uri)
                    clip = if (clip == null) {
                        ClipData(att.fileName, arrayOf(att.mimeType, "*/*"), item)
                    } else {
                        clip.addItem(item)
                        clip
                    }
                }
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    if (draft.subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                    if (!draft.plainBody.isNullOrEmpty()) putExtra(Intent.EXTRA_TEXT, draft.plainBody)
                    if (!draft.htmlBody.isNullOrEmpty()) putExtra(Intent.EXTRA_HTML_TEXT, draft.htmlBody)
                    if (clip != null) clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    selector = mailtoSelector
                }
            }
        }

        return withContext(Dispatchers.Main) {
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                EmailComposeResult.Opened
            } catch (_: ActivityNotFoundException) {
                if (stagedUris.isEmpty()) {
                    EmailComposeResult.NoEmailClient
                } else {
                    // Fallback when an OEM device rejects ACTION_SEND(MULTIPLE) + mailto selector
                    intent.selector = null
                    val chooser = Intent.createChooser(intent, null).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(chooser)
                        EmailComposeResult.Opened
                    } catch (_: ActivityNotFoundException) {
                        EmailComposeResult.NoEmailClient
                    } catch (e: Throwable) {
                        EmailComposeResult.Failed(e)
                    }
                }
            } catch (e: Throwable) {
                EmailComposeResult.Failed(e)
            }
        }
    }

    private fun pruneStaleDirs(rootDir: File) {
        val cutoff = System.currentTimeMillis() - EMAIL_CACHE_STALE_MILLIS
        runCatching {
            rootDir.listFiles()?.forEach { child ->
                if (child.isDirectory && child.lastModified() < cutoff) {
                    child.deleteRecursively()
                }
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
