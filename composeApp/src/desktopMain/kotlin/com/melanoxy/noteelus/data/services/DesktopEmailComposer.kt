package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.appDataDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.util.Locale

private const val MAX_MAILTO_URI_LENGTH = 1800
private const val EML_STALE_MILLIS = 24L * 60L * 60L * 1000L
private const val EML_DIR_NAME = "noteelus-email-drafts"

/**
 * Desktop native email composer (macOS, Windows, Linux).
 *
 * Uses `mailto:` for short plain-text drafts with no attachments, and writes an RFC-5322
 * `.eml` draft (`X-Unsent: 1`) opened by the default mail handler whenever HTML formatting,
 * attachments, or long body text are present.
 */
class DesktopEmailComposer : EmailComposer {

    override suspend fun compose(draft: EmailDraft): EmailComposeResult = withContext(Dispatchers.IO) {
        val simplePlainOnly = draft.attachments.isEmpty() && draft.htmlBody.isNullOrBlank()
        if (simplePlainOnly) {
            val mailto = buildMailtoUri(draft.subject, draft.plainBody)
            if (mailto.length <= MAX_MAILTO_URI_LENGTH) {
                if (tryOpenMailto(mailto)) return@withContext EmailComposeResult.Opened
            }
        }

        val emlFile = try {
            writeEmlTempFile(draft)
        } catch (e: Throwable) {
            return@withContext EmailComposeResult.Failed(e)
        }

        val openResult = openEmlFile(emlFile)
        if (openResult is EmailComposeResult.Opened) {
            return@withContext openResult
        }

        if (draft.attachments.isEmpty()) {
            val mailto = buildMailtoUri(draft.subject, draft.plainBody).take(MAX_MAILTO_URI_LENGTH)
            if (tryOpenMailto(mailto)) return@withContext EmailComposeResult.Opened
        }

        openResult
    }

    private fun tryOpenMailto(mailto: String): Boolean {
        if (!Desktop.isDesktopSupported()) return false
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.MAIL)) return false
        return runCatching { desktop.mail(URI(mailto)) }.isSuccess
    }

    private fun writeEmlTempFile(draft: EmailDraft): File {
        val dir = File(appDataDirectory(), EML_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        runCatching {
            java.nio.file.Files.setPosixFilePermissions(
                dir.toPath(),
                setOf(
                    java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                    java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                    java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE,
                ),
            )
        }
        pruneStaleEmlFiles(dir)
        val rawBase = sanitizeEmailFileName(draft.subject.ifBlank { "Noteelus" })
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .take(64)
            .ifEmpty { "Noteelus" }
        val file = File(dir, "$rawBase-${System.currentTimeMillis()}.eml")
        file.writeBytes(buildEmlDraft(draft))
        runCatching {
            java.nio.file.Files.setPosixFilePermissions(
                file.toPath(),
                setOf(
                    java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                    java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                ),
            )
        }
        return file
    }

    private fun pruneStaleEmlFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - EML_STALE_MILLIS
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".eml", ignoreCase = true) && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        }
    }

    private fun openEmlFile(file: File): EmailComposeResult {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        val launcherError: Throwable? = when {
            os.contains("mac") -> tryProcessOpen("open", file.absolutePath)
            os.contains("linux") || os.contains("nix") -> tryProcessOpen("xdg-open", file.absolutePath)
            else -> null
        }
        if ((os.contains("mac") || os.contains("linux") || os.contains("nix")) && launcherError == null) {
            return EmailComposeResult.Opened
        }

        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            return try {
                Desktop.getDesktop().open(file)
                EmailComposeResult.Opened
            } catch (e: UnsupportedOperationException) {
                EmailComposeResult.NoEmailClient
            } catch (e: java.io.IOException) {
                EmailComposeResult.NoEmailClient
            } catch (e: Throwable) {
                EmailComposeResult.Failed(e)
            }
        }

        return if (launcherError != null) EmailComposeResult.NoEmailClient else EmailComposeResult.NoEmailClient
    }

    private fun tryProcessOpen(command: String, path: String): Throwable? = try {
        val process = ProcessBuilder(command, path)
            .redirectErrorStream(true)
            .start()
        val exitCode = process.waitFor()
        if (exitCode == 0) null else IllegalStateException("$command exited with $exitCode")
    } catch (e: Throwable) {
        e
    }
}
