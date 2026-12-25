package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.gallery_standalone_label
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.openDriveAwareComicSession
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

/**
 * Self-contained top-level "Bibliothèque" Place workspace hosting [ComicLibraryScreen] and the
 * full-window YACReader [ComicReaderOverlay] with Drive streaming, encrypted container support,
 * and automatic Next/Prev volume navigation.
 */
@Composable
fun ComicLibraryWorkspace(
    onOpenNote: (Long) -> Unit,
    onImportComics: suspend () -> Int,
    onOpenDrawer: (() -> Unit)?,
    onClose: () -> Unit,
    fullWindow: @Composable (
        onClose: () -> Unit,
        isFullScreen: Boolean,
        keepScreenOn: Boolean,
        content: @Composable () -> Unit,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val koin = currentKoinScope()
    val noteFiles = remember(koin) { koin.getOrNull<NoteFiles>() }
    val comicOpener = remember(koin) { koin.getOrNull<ComicBookOpener>() ?: UnsupportedComicBookOpener }
    val comicStateRepository = remember(koin) { koin.getOrNull<ComicStateRepository>() }
    val vault = remember(koin) { koin.getOrNull<ContainerVault>() }
    val driveSync = remember(koin) { koin.getOrNull<DriveSync>() }
    val storage = remember(koin) { koin.getOrNull<FileStorageManager>() }
    val fileOpener = remember(koin) { koin.getOrNull<FileOpener>() }
    val deviceSettings = remember(koin) { koin.getOrNull<DeviceSettings>() }
    val preferences = remember(deviceSettings) { deviceSettings?.let(::ComicReaderPreferences) }

    val vaultState by (vault?.state ?: remember { MutableStateFlow(null) }).collectAsState()
    val comicStates by (comicStateRepository?.states ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()

    var reloadTick by remember { mutableIntStateOf(0) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var libraryFiles by remember { mutableStateOf<List<GalleryFile>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var activeComicPlaylist by remember { mutableStateOf<Pair<List<ComicLibraryItem>, Int>?>(null) }
    var comicFullScreen by remember { mutableStateOf(false) }

    val comicPosterPaths = remember { mutableStateMapOf<String, String?>() }
    val standaloneOriginLabel = stringResource(Res.string.gallery_standalone_label)
    val scope = rememberCoroutineScope()

    LaunchedEffect(noteFiles, reloadTick, vaultState) {
        val loaded = runCatching {
            noteFiles?.gallery?.library(noteId = null, place = null, openText = "")?.files.orEmpty()
        }.getOrDefault(emptyList())
        libraryFiles = loaded
        isInitialLoading = false
    }

    LaunchedEffect(libraryFiles, storage, driveSync) {
        val localStorage = storage ?: return@LaunchedEffect
        for (file in libraryFiles) {
            if (file.storedName in comicPosterPaths) continue
            val isComicOrPdf = FileType.fromExtension(file.extension) == FileType.COMIC ||
                file.extension.equals("pdf", ignoreCase = true)
            if (!isComicOrPdf) continue
            val posterPath = if (runCatching { localStorage.posterFileExists(file.storedName) }.getOrDefault(false)) {
                localStorage.posterPathOf(file.storedName)
            } else if (file.isOnlineOnly) {
                runCatching { driveSync?.fetchVideoPoster(file.storedName) }.getOrNull()
            } else null
            comicPosterPaths[file.storedName] = posterPath
        }
    }

    val galleryFileByStoredName = remember(libraryFiles) { libraryFiles.associateBy { it.storedName } }

    val comicLibraryItems = remember(libraryFiles, comicStates, standaloneOriginLabel, comicPosterPaths.size) {
        libraryFiles.mapNotNull { file ->
            val fmt = ComicFormat.fromExtension(file.extension) ?: return@mapNotNull null
            val saved = comicStates[file.storedName]
            if (fmt == ComicFormat.PDF && saved?.isComicPdf != true) return@mapNotNull null
            val firstNote = file.notes.firstOrNull()
            val origin = firstNote?.title?.takeIf { it.isNotBlank() } ?: standaloneOriginLabel
            ComicLibraryItem(
                storedName = file.storedName,
                path = file.path,
                fileName = file.name ?: file.storedName,
                displayCaption = file.caption,
                format = fmt,
                sizeBytes = file.size,
                isOnlineOnly = file.isOnlineOnly,
                isSealed = file.isSealed,
                sealedContainerUuid = if (file.isSealed) file.containerUuid else null,
                originLabel = origin,
                noteTitleForGrouping = firstNote?.title?.takeIf { it.isNotBlank() },
                noteId = firstNote?.id,
                coverPosterPath = comicPosterPaths[file.storedName],
                progress = if (saved != null) {
                    ComicCardProgress(
                        currentPage = saved.currentPage,
                        pageCount = saved.pageCount,
                        isRead = saved.isRead,
                        bookmarks = decodeComicBookmarks(saved.bookmarksJson),
                        isComicPdf = saved.isComicPdf,
                        titleOverride = saved.titleOverride,
                        seriesOverride = saved.seriesOverride,
                        issueNumberOverride = saved.issueNumberOverride,
                        readingDirectionOverride = when (saved.readingDirectionOverride) {
                            "RTL" -> ComicReadingDirection.RTL
                            "LTR" -> ComicReadingDirection.LTR
                            else -> null
                        },
                        doublePageOffsetOverride = saved.doublePageOffsetOverride,
                    )
                } else ComicCardProgress(),
                lastReadAt = saved?.lastReadAt ?: 0L,
            )
        }
    }

    ComicLibraryScreen(
        items = comicLibraryItems,
        isLoading = isInitialLoading,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        loadCover = { item, widthPx ->
            if (item.path.isNotEmpty()) {
                runCatching { comicOpener.renderCover(item.path, widthPx, item.fileName) }.getOrNull()
            } else null
        },
        onOpenComic = { clicked, playlist ->
            val idx = playlist.indexOfFirst { it.storedName == clicked.storedName }.coerceAtLeast(0)
            comicFullScreen = false
            activeComicPlaylist = playlist to idx
        },
        onEditMetadata = { item, titleOvr, seriesOvr, issueOvr, manga ->
            scope.launch {
                comicStateRepository?.updateMetadataOverrides(
                    storedName = item.storedName,
                    titleOverride = titleOvr,
                    seriesOverride = seriesOvr,
                    issueNumberOverride = issueOvr,
                    readingDirectionOverride = if (manga) "RTL" else "LTR",
                    sealedContainerUuid = item.sealedContainerUuid,
                )
            }
        },
        onToggleRead = { item, read ->
            scope.launch {
                comicStateRepository?.markRead(
                    storedName = item.storedName,
                    isRead = read,
                    pageCount = item.progress.pageCount,
                    sealedContainerUuid = item.sealedContainerUuid,
                )
            }
        },
        onRemovePdfFromLibrary = { item ->
            scope.launch {
                comicStateRepository?.setPdfInComicLibrary(
                    storedName = item.storedName,
                    included = false,
                    sealedContainerUuid = item.sealedContainerUuid,
                )
            }
        },
        onOpenNote = onOpenNote,
        onImportComics = {
            scope.launch {
                if (onImportComics() > 0) {
                    reloadTick += 1
                }
            }
        },
        onOpenDrawer = onOpenDrawer,
        onClose = onClose,
        modifier = modifier,
    )

    val activePlaylist = activeComicPlaylist
    if (activePlaylist != null) {
        val (playlist, idx) = activePlaylist
        val currentItem = playlist.getOrNull(idx)
        if (currentItem != null) {
            val galleryFile = galleryFileByStoredName[currentItem.storedName]
            val prevItem = playlist.getOrNull(idx - 1)
            val nextItem = playlist.getOrNull(idx + 1)
            val localStorage = storage
            fullWindow(
                {
                    if (comicFullScreen) comicFullScreen = false else activeComicPlaylist = null
                },
                comicFullScreen,
                comicFullScreen,
            ) {
                ComicReaderOverlay(
                    title = currentItem.effectiveTitle,
                    format = currentItem.format,
                    openSession = { onProg ->
                        when {
                            localStorage != null -> openDriveAwareComicSession(
                                localPath = galleryFile?.path ?: currentItem.path,
                                storedName = currentItem.storedName,
                                sealedContainerUuid = currentItem.sealedContainerUuid,
                                isOnlineOnly = galleryFile?.isOnlineOnly ?: currentItem.isOnlineOnly,
                                comicOpener = comicOpener,
                                driveSync = driveSync,
                                storage = localStorage,
                                vault = vault,
                                onDownloadProgress = onProg,
                            )
                            currentItem.path.isNotEmpty() -> comicOpener.open(currentItem.path, currentItem.fileName)
                            else -> null
                        }
                    },
                    sessionKey = "${currentItem.storedName}:${currentItem.path}",
                    preferences = preferences,
                    isTouch = !platformIsDesktop(),
                    isFullScreen = comicFullScreen,
                    onToggleFullScreen = { comicFullScreen = !comicFullScreen },
                    onClose = {
                        if (comicFullScreen) comicFullScreen = false else activeComicPlaylist = null
                    },
                    initialPage = currentItem.progress.currentPage,
                    initialBookmarks = currentItem.progress.bookmarks,
                    initialDirectionOverride = currentItem.progress.readingDirectionOverride,
                    initialOffsetOverride = currentItem.progress.doublePageOffsetOverride,
                    onProgressChanged = { page, count, isRead, bookmarks, dirOverride, offsetOverride ->
                        scope.launch {
                            comicStateRepository?.updateProgress(
                                storedName = currentItem.storedName,
                                currentPage = page,
                                pageCount = count,
                                isRead = isRead,
                                bookmarks = bookmarks,
                                directionOverride = dirOverride?.name,
                                offsetOverride = offsetOverride,
                                sealedContainerUuid = currentItem.sealedContainerUuid,
                            )
                        }
                    },
                    onOpenExternal = if (fileOpener != null && currentItem.path.isNotEmpty()) {
                        {
                            scope.launch {
                                runCatching { fileOpener.open(currentItem.path) }
                            }
                        }
                    } else null,
                    previousIssueTitle = prevItem?.effectiveTitle,
                    nextIssueTitle = nextItem?.effectiveTitle,
                    onOpenPreviousIssue = prevItem?.let { { activeComicPlaylist = playlist to (idx - 1) } },
                    onOpenNextIssue = nextItem?.let { { activeComicPlaylist = playlist to (idx + 1) } },
                )
            }
        }
    }
}
