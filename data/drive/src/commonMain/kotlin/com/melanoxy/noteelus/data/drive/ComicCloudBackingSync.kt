package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicCloudRequestDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto
import kotlinx.serialization.Serializable

/** Safety cap for uploading a single external comic file to Google Drive (1 GiB). */
const val MAX_COMIC_CLOUD_FILE_BYTES: Long = 1024L * 1024L * 1024L

/**
 * Reference to a comic file currently staged inside the `ComicCloud` Google Drive folder.
 */
@Serializable
data class ComicCloudFileRef(
    val comicKey: String,
    val fileId: String,
    val accountEmail: String,
    val byteSize: Long = 0L,
    val ext: String = "cbz",
    val uploadedAtMillis: Long = 0L,
)

/**
 * Transient upload/delete/error state exposed to the UI for a comic key.
 */
sealed interface ComicCloudTransferState {
    data class Uploading(val progress: Float) : ComicCloudTransferState
    data object Deleting : ComicCloudTransferState
    data class Failed(val reason: String? = null) : ComicCloudTransferState
}

/**
 * Handle to a locally accessible external comic file ready for streaming upload to Drive.
 * Caller is responsible for closing [randomAccess].
 */
class LocalComicUploadSource(
    val comicKey: String,
    val fileName: String,
    val ext: String,
    val sizeBytes: Long,
    val randomAccess: RandomAccessByteSource,
)

/**
 * Result of classifying portable `fp_...` comics against reading state and Drive requisitions.
 */
data class ComicCloudWantedPlan(
    val keepOnDrive: Set<String>,
    val manualRequested: Set<String>,
    val ongoingReading: Set<String>,
    val completedRequestsToClear: Map<String, Long>,
)

/**
 * Builds a safe, flat temp-cache filename for a Drive-staged comic archive.
 */
fun comicCloudTempFileName(comicKey: String, ext: String): String {
    val safeKey = comicKey.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
        .ifEmpty { "unknown" }
    val safeExt = ext.lowercase()
        .filter { it in 'a'..'z' || it in '0'..'9' }
        .ifEmpty { "cbz" }
    return "comic_cloud_${safeKey}.${safeExt}"
}

/**
 * Returns the MIME type for a comic archive extension uploaded to Google Drive.
 */
fun mimeTypeForComicExt(ext: String): String = when (ext.lowercase().trimStart('.')) {
    "cbz", "zip" -> "application/vnd.comicbook+zip"
    "cbr", "rar" -> "application/vnd.comicbook-rar"
    "cb7", "7z" -> "application/x-7z-compressed"
    "cbt", "tar" -> "application/x-tar"
    "pdf" -> "application/pdf"
    else -> "application/octet-stream"
}

/**
 * Live progress and error status of Google Drive comic cover pack sync (`ComicCovers`).
 */
data class ComicCoverSyncStatus(
    val isRunning: Boolean = false,
    val remotePackCount: Int = 0,
    val remoteCoverCount: Int = 0,
    val localCoverCount: Int = 0,
    val pendingUploadCount: Int = 0,
    val pendingDownloadPacks: Int = 0,
    val lastError: String? = null,
)

/**
 * Classifies portable external comics (`fp_...`) into:
 * - [ComicCloudWantedPlan.ongoingReading]: actively being read (`!isRead && currentPage > 0`) and not ignored
 * - [ComicCloudWantedPlan.manualRequested]: explicitly requested and not superseded by a newer `isRead`
 * - [ComicCloudWantedPlan.keepOnDrive]: union of ongoing reading + manual requests (anything else is deleted)
 * - [ComicCloudWantedPlan.completedRequestsToClear]: active requests superseded by `isRead` with `updatedAt >= req.updatedAt`
 */
fun computeWantedCloudComicKeys(
    states: List<ComicReadingStateDto>,
    requests: List<ComicCloudRequestDto>,
    ignoredOngoingKeys: Set<String> = emptySet(),
): ComicCloudWantedPlan {
    val stateByKey = HashMap<String, ComicReadingStateDto>(states.size)
    val ongoing = LinkedHashSet<String>()
    for (state in states) {
        if (!state.storedName.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) continue
        stateByKey[state.storedName] = state
        if (state.deletedAt == null && !state.isRead && state.currentPage > 0 && state.storedName !in ignoredOngoingKeys) {
            ongoing += state.storedName
        }
    }

    val manualRequested = LinkedHashSet<String>()
    val completedToClear = LinkedHashMap<String, Long>()
    for (req in requests) {
        if (!req.comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) || !req.requested) continue
        val state = stateByKey[req.comicKey]
        val supersededByRead = state != null && state.deletedAt == null && state.isRead && state.updatedAt >= req.updatedAt
        if (supersededByRead) {
            completedToClear[req.comicKey] = state.updatedAt
        } else {
            manualRequested += req.comicKey
        }
    }

    val keepOnDrive = LinkedHashSet<String>(ongoing.size + manualRequested.size).apply {
        addAll(manualRequested)
        addAll(ongoing)
    }
    return ComicCloudWantedPlan(
        keepOnDrive = keepOnDrive,
        manualRequested = manualRequested,
        ongoingReading = ongoing,
        completedRequestsToClear = completedToClear,
    )
}

/**
 * Bridge implemented by `ComicCloudBackingStore` (in `feature:comic`) so `data:drive` can sync
 * Drive backing requests, upload/delete comic files, and publish live availability without
 * depending upward on feature modules.
 */
interface ComicCloudBackingBridge {
    suspend fun exportLocalCloudRequests(): List<ComicCloudRequestDto>
    suspend fun applyMergedCloudRequests(merged: List<ComicCloudRequestDto>): Boolean
    suspend fun clearCompletedCloudRequests(completedAtByKey: Map<String, Long>): Boolean
    fun isAutoBackOngoingReadingEnabled(): Boolean
    suspend fun ignoredOngoingComicKeys(): Set<String> = emptySet()
    suspend fun openLocalFileForUpload(comicKey: String): LocalComicUploadSource?
    fun updateAvailableCloudFiles(files: Map<String, ComicCloudFileRef>)
    fun currentAvailableCloudFiles(): Map<String, ComicCloudFileRef>
    fun updateTransferState(comicKey: String, state: ComicCloudTransferState?)
    suspend fun deleteLocalTempCopy(comicKey: String, ext: String)
}
