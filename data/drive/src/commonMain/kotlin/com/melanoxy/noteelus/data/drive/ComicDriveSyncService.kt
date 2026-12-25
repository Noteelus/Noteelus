package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_COMICS_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_COMICS
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStatesPayload
import com.melanoxy.noteelus.data.notes.repository.comicRepository.mergeComicStateDtos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

private val comicSyncJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

data class ComicDriveSyncOutcome(
    val syncedAccounts: Int = 0,
    val localChanged: Boolean = false,
)

/**
 * Syncs non-sealed comic reading progress, bookmarks, PDF comic-library opt-ins, and metadata
 * overrides (`comics-state.json`) across all signed-in Google Drive accounts using deterministic
 * per-file Last-Write-Wins merge.
 */
class ComicDriveSyncService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val repository: ComicStateRepository,
) {
    private val mutex = Mutex()

    suspend fun syncAllAccounts(): ComicDriveSyncOutcome = mutex.withLock {
        val signedInPairs = buildList<Pair<String, DriveAuth>> {
            val primary = auth.account.value as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            if (primary != null) add(primary.email.lowercase() to auth)
            for (sec in auth.secondaryAccounts.value) {
                val signedIn = sec.account as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn ?: continue
                val secAuth = auth.authForSecondary(signedIn.email) ?: continue
                add(signedIn.email.lowercase() to secAuth)
            }
        }
        if (signedInPairs.isEmpty()) return@withLock ComicDriveSyncOutcome()
        var synced = 0
        var anyLocalChanged = false
        val driveDao = database.driveDao()

        for ((accountKey, accountAuth) in signedInPairs) {
            val rootFolderId = driveDao.accountRoot(accountKey)?.rootFolderId?.takeIf { it.isNotBlank() }
                ?: driveDao.accountRoot("")?.rootFolderId?.takeIf { it.isNotBlank() }
                ?: continue
            val accountDrive = if (accountAuth === auth) drive else drive.withAuth(accountAuth)
            try {
                val localItems = repository.exportPlainDtos()
                val remoteFiles = accountDrive.listComicStateFiles(rootFolderId)
                val canonicalFile = remoteFiles.firstOrNull()
                var remoteItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()
                var canonicalItems = emptyList<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingStateDto>()

                for ((index, file) in remoteFiles.withIndex()) {
                    val raw = accountDrive.download(file.id)
                    val decoded = runCatching { comicSyncJson.decodeFromString<ComicStatesPayload>(raw) }.getOrNull() ?: continue
                    if (index == 0) canonicalItems = decoded.items.sortedBy { it.storedName }
                    remoteItems = mergeComicStateDtos(remoteItems, decoded.items)
                }

                if (localItems.isEmpty() && remoteItems.isEmpty()) {
                    synced++
                    continue
                }

                val merged = mergeComicStateDtos(localItems, remoteItems)
                if (merged != localItems) {
                    if (repository.mergeRemoteDtos(merged)) {
                        anyLocalChanged = true
                    }
                }

                val needsUpload = canonicalFile == null || merged != canonicalItems
                if (needsUpload) {
                    val encoded = comicSyncJson.encodeToString(
                        ComicStatesPayload.serializer(),
                        ComicStatesPayload(items = merged),
                    )
                    val props = mapOf(DRIVE_KIND to DRIVE_KIND_COMICS)
                    if (canonicalFile == null) {
                        accountDrive.createFile(
                            name = DRIVE_COMICS_FILE_NAME,
                            parentId = rootFolderId,
                            appProperties = props,
                            content = encoded,
                            mimeType = "application/json",
                        )
                    } else {
                        accountDrive.update(
                            fileId = canonicalFile.id,
                            appProperties = props,
                            content = encoded,
                            mimeType = "application/json",
                        )
                    }
                }
                synced++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Non-fatal: comic reading progress sync never blocks notes sync
            }
        }
        ComicDriveSyncOutcome(syncedAccounts = synced, localChanged = anyLocalChanged)
    }
}
