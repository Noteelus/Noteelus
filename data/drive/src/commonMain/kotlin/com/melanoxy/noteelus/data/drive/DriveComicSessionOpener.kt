package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_ONLINE_COMIC_DOWNLOAD_WAIT_MS = 180_000L

/**
 * Opens a comic book seamlessly whether it is local, inside an unlocked encrypted container, or
 * stored Online-Only on Google Drive:
 * - Local files open directly via [comicOpener].
 * - Online-Only `.cbz` and `.cbt` archives stream page-by-page over Google Drive HTTP Range via
 *   [DriveSync.openVideoStream] (including encrypted sealed files decrypted in memory!).
 * - Online-Only `.cbr`, `.cb7`, `.pdf` (or when Range streaming is unavailable) download on demand
 *   into the bounded temporary cache while reporting progress via [onDownloadProgress].
 */
suspend fun openDriveAwareComicSession(
    localPath: String,
    storedName: String,
    sealedContainerUuid: String?,
    isOnlineOnly: Boolean,
    comicOpener: ComicBookOpener,
    driveSync: DriveSync?,
    storage: FileStorageManager,
    vault: ContainerVault? = null,
    onDownloadProgress: (Float?) -> Unit = {},
): ComicBookSession? {
    val format = ComicFormat.fromFileName(storedName) ?: ComicFormat.CBZ

    // 1. Prefer already-present local file (or sealed file already present locally)
    if (localPath.isNotEmpty() && !isOnlineOnly) {
        comicOpener.open(localPath, storedName)?.let { return it }
    }

    // Check if an earlier on-demand temp fetch already cached this file
    if (runCatching { storage.tempFileExists(storedName) }.getOrDefault(false)) {
        val tempPath = "${storage.getTempStoragePath()}/$storedName"
        comicOpener.open(tempPath, storedName)?.let { return it }
    }

    if (driveSync == null) {
        return if (localPath.isNotEmpty()) comicOpener.open(localPath, storedName) else null
    }

    // 2. For random-access archive formats (.cbz / .cbt), stream directly over Drive HTTP Range!
    if (format == ComicFormat.CBZ || format == ComicFormat.CBT) {
        val stream = runCatching { driveSync.openVideoStream(storedName, sealedContainerUuid) }.getOrNull()
        if (stream != null) {
            val session = runCatching { comicOpener.openSource(stream, format, storedName) }.getOrNull()
            if (session != null) return session
            runCatching { stream.close() }
        }
    }

    // 3. Progressive on-demand download to temporary cache (.cbr, .cb7, .pdf, or Range fallback)
    onDownloadProgress(0.15f)
    return try {
        driveSync.fetchTempAttachments(setOf(storedName))
        val finished = withTimeoutOrNull(MAX_ONLINE_COMIC_DOWNLOAD_WAIT_MS) {
            driveSync.tempTransfers.first { map ->
                val t = map[storedName]
                when (t) {
                    AttachmentTransfer.Coming -> {
                        onDownloadProgress(0.55f)
                        false
                    }
                    AttachmentTransfer.Failed, AttachmentTransfer.NotOnDrive -> true
                    null -> {
                        // Either completed and removed from map, or not yet registered
                        val readyPlain = runCatching { storage.tempFileExists(storedName) }.getOrDefault(false)
                        val readySealed = sealedContainerUuid != null &&
                            vault?.shownPathOf(sealedContainerUuid, storedName)?.let { p ->
                                vault.isSealedFilePresent(p)
                            } == true
                        readyPlain || readySealed
                    }
                }
            }
        }
        onDownloadProgress(0.95f)
        if (finished?.get(storedName) == AttachmentTransfer.Failed) return null

        val sealedShownPath = sealedContainerUuid?.let { vault?.shownPathOf(it, storedName) }
        val resolvedPath = when {
            sealedShownPath != null && vault?.isSealedFilePresent(sealedShownPath) == true -> sealedShownPath
            runCatching { storage.tempFileExists(storedName) }.getOrDefault(false) -> "${storage.getTempStoragePath()}/$storedName"
            localPath.isNotEmpty() -> localPath
            else -> return null
        }
        comicOpener.open(resolvedPath, storedName)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    } finally {
        onDownloadProgress(null)
    }
}
