package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.designsystem.theme.LocalAppLocale
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeNoNetwork
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_hidden_system_reason_mac
import com.melanoxy.noteelus.core.resources.comic_hidden_system_reason_other
import com.melanoxy.noteelus.core.resources.gallery_standalone_label
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.data.drive.ComicCloudTransferState
import com.melanoxy.noteelus.data.drive.ComicCoverSyncStatus
import com.melanoxy.noteelus.data.drive.ComicDriveSyncService
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.openDriveAwareComicSession
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticHit
import com.melanoxy.noteelus.data.search.semantic.SemanticDriveSyncService
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

private const val ASYNC_ITEMS_THRESHOLD = 300
private const val INDEXING_SNAPSHOT_COALESCE_MS = 200L

private data class ActiveComicLaunch(
    val playlist: List<ComicLibraryItem>,
    val index: Int,
    val startPageOverride: Int? = null,
)

data class LibraryWorkspaceSnapshot(
    val items: List<ComicLibraryItem> = emptyList(),
    val visibleItems: List<ComicLibraryItem> = items,
    val externalEntryByUniqueKey: Map<String, ComicExternalIndexEntry> = emptyMap(),
)

/**
 * In-memory per-session cache attached to [ComicExternalLibraryStore] so closing and re-opening
 * the Library view renders immediately on Frame 1 with zero spinner or layout jump.
 */
internal class ComicLibrarySessionCache {
    val coverMemoryCache: ComicCoverMemoryCache = ComicCoverMemoryCache()
    var hasLoadedLibraryFiles: Boolean = false
    var libraryFiles: List<GalleryFile> = emptyList()
    var comicPosterPaths: Map<String, String?> = emptyMap()

    var snapshotExternalEntries: List<ComicExternalIndexEntry>? = null
    var snapshotExternalSources: List<ComicExternalSource>? = null
    var snapshotExternalCoverPaths: Map<String, String>? = null
    var snapshotComicStates: Map<String, ComicReadingStateEntity>? = null
    var snapshotLibraryFiles: List<GalleryFile>? = null
    var snapshotPosterCount: Int = -1
    var snapshotStandaloneLabel: String? = null
    var snapshotLanKeys: Set<String> = emptySet()
    var snapshotDriveBackedKeys: Set<String> = emptySet()
    var snapshotDriveRequestedKeys: Set<String> = emptySet()
    var snapshotDriveTransferStates: Map<String, ComicCloudTransferState> = emptyMap()
    var snapshotHiddenKeys: Set<String> = emptySet()
    var snapshot: LibraryWorkspaceSnapshot? = null

    var derivedItems: List<ComicLibraryItem>? = null
    var derivedFilter: ComicLibraryFilter? = null
    var derivedQuery: String? = null
    var derivedSortOrder: ComicLibrarySort? = null
    var derivedViewMode: ComicLibraryViewMode? = null
    var derivedFolderPath: List<String>? = null
    var derivedStandaloneLabel: String? = null
    var derivedDismissedContinue: Map<String, Long>? = null
    var derivedIgnoredContinue: Set<String>? = null
    var derivedSemanticHits: Map<String, ComicSemanticHit>? = null
    var derivedReadingOrders: List<ComicReadingOrderDto>? = null
    var derivedState: DerivedLibraryState? = null
    var selectedContinueEntry: ContinueCarouselSelection? = null
    var lastAutoSemanticSignature: String? = null
}

/**
 * Patches only the [ComicLibraryItem.coverPosterPath] of external items whose cover path changed,
 * preserving the object references (and `lazy` caches) of all untouched [ComicLibraryItem]s.
 */
internal fun patchSnapshotCoverPaths(
    prevSnapshot: LibraryWorkspaceSnapshot,
    externalCoverPaths: Map<String, String>,
): LibraryWorkspaceSnapshot {
    val prevItems = prevSnapshot.items
    var patchedList: ArrayList<ComicLibraryItem>? = null
    for (i in prevItems.indices) {
        val item = prevItems[i]
        if (item.isExternal) {
            val nextPath = externalCoverPaths[item.storedName]
            if (nextPath != item.coverPosterPath) {
                if (patchedList == null) {
                    patchedList = ArrayList<ComicLibraryItem>(prevItems.size).apply {
                        for (j in 0 until i) add(prevItems[j])
                    }
                }
                patchedList.add(item.copy(coverPosterPath = nextPath))
                continue
            }
        }
        patchedList?.add(item)
    }
    return if (patchedList == null) {
        prevSnapshot
    } else {
        val patchedVisible = if (prevSnapshot.visibleItems === prevSnapshot.items) {
            patchedList
        } else {
            patchedList.filterNot { it.isHidden }
        }
        LibraryWorkspaceSnapshot(
            items = patchedList,
            visibleItems = patchedVisible,
            externalEntryByUniqueKey = prevSnapshot.externalEntryByUniqueKey,
        )
    }
}

fun buildLibraryWorkspaceSnapshot(
    libraryFiles: List<GalleryFile>,
    externalEntries: List<ComicExternalIndexEntry>,
    externalSourceById: Map<String, ComicExternalSource>,
    externalCoverPaths: Map<String, String>,
    comicStates: Map<String, ComicReadingStateEntity>,
    comicPosterPaths: Map<String, String?>,
    standaloneOriginLabel: String,
    lanAvailableKeys: Set<String> = emptySet(),
    driveBackedKeys: Set<String> = emptySet(),
    driveRequestedKeys: Set<String> = emptySet(),
    driveTransferStates: Map<String, ComicCloudTransferState> = emptyMap(),
    hiddenMatcher: ComicHiddenMatcher? = null,
): LibraryWorkspaceSnapshot {
    val activeHidden = hiddenMatcher?.takeIf { !it.isEmpty }
    val hiddenEvaluator = activeHidden?.createBatchEvaluator()
    var anyHidden = false
    val internalItems = libraryFiles.mapNotNull { file ->
        val fmt = ComicFormat.fromExtension(file.extension) ?: return@mapNotNull null
        val saved = comicStates[file.storedName]
        if (fmt == ComicFormat.PDF && saved?.isComicPdf != true) return@mapNotNull null
        if (file.noteCount == 0 && !file.isStandalone) {
            if (file.trashNoteCount > 0) return@mapNotNull null
            val hasExplicitComicRecord = saved != null &&
                (saved.isComicPdf || !saved.titleOverride.isNullOrBlank())
            if (!hasExplicitComicRecord) return@mapNotNull null
        }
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
            progress = comicCardProgressOf(saved),
            lastReadAt = saved?.lastReadAt ?: 0L,
            updatedAtMillis = file.addedAtMillis,
        ).let { item ->
            if (hiddenEvaluator != null && hiddenEvaluator.isItemHidden(item)) {
                anyHidden = true
                item.copy(isHidden = true)
            } else {
                item
            }
        }
    }

    val entryByUniqueKey = HashMap<String, ComicExternalIndexEntry>(externalEntries.size * 2)
    val externalItems = ArrayList<ComicLibraryItem>(externalEntries.size)
    for (entry in externalEntries) {
        entryByUniqueKey[entry.uniqueKey] = entry
        val source = externalSourceById[entry.sourceId]
        val saved = comicStates[entry.key]
        val meta = entry.metadata?.toModel()
        val baseProgress = comicCardProgressOf(saved)
        val progress = if (baseProgress.pageCount <= 0 && entry.pageCount > 0) {
            baseProgress.copy(pageCount = entry.pageCount)
        } else {
            baseProgress
        }
        val isDriveBacked = entry.key in driveBackedKeys
        val transfer = driveTransferStates[entry.key]
        val backingState = when {
            transfer is ComicCloudTransferState.Uploading -> ComicDriveBackingState.UPLOADING
            isDriveBacked -> ComicDriveBackingState.AVAILABLE
            entry.key in driveRequestedKeys -> ComicDriveBackingState.REQUESTED
            else -> ComicDriveBackingState.NONE
        }
        val uploadProgress = (transfer as? ComicCloudTransferState.Uploading)?.progress
        externalItems += ComicLibraryItem(
            storedName = entry.key,
            path = entry.uriOrPath,
            fileName = entry.fileName,
            displayCaption = null,
            format = entry.format,
            sizeBytes = entry.sizeBytes,
            isOnlineOnly = false,
            isSealed = false,
            sealedContainerUuid = null,
            originLabel = source?.displayName ?: entry.parentFolderName.orEmpty(),
            noteTitleForGrouping = entry.parentFolderName,
            noteId = null,
            coverPosterPath = externalCoverPaths[entry.key],
            progress = progress,
            lastReadAt = saved?.lastReadAt ?: 0L,
            updatedAtMillis = entry.effectiveAddedAtMillis,
            comicInfo = meta,
            isExternal = true,
            externalSourceId = entry.sourceId,
            externalRelativePath = entry.relativePath,
            isOfflineUnavailable = source?.isAccessible == false && entry.key !in lanAvailableKeys && !isDriveBacked,
            driveBackingState = backingState,
            driveUploadProgress = uploadProgress,
        ).let { item ->
            if (hiddenEvaluator != null && hiddenEvaluator.isItemHidden(item)) {
                anyHidden = true
                item.copy(isHidden = true)
            } else {
                item
            }
        }
    }

    val allItems = internalItems + externalItems
    val visibleItems = if (!anyHidden) allItems else allItems.filterNot { it.isHidden }
    return LibraryWorkspaceSnapshot(
        items = allItems,
        visibleItems = visibleItems,
        externalEntryByUniqueKey = entryByUniqueKey,
    )
}

/**
 * Self-contained top-level "Bibliothèque" Place workspace hosting [ComicLibraryScreen],
 * [ComicSourcesDialog] for external folders (persisted paths/URIs/bookmarks, incremental indexing,
 * persistent cover thumbnails), and the full-window YACReader [ComicReaderOverlay].
 */
@Composable
fun ComicLibraryWorkspace(
    onOpenNote: (Long) -> Unit,
    onImportComics: suspend () -> Int,
    onOpenDrawer: (() -> Unit)?,
    onClose: () -> Unit,
    searchFocusSignal: Int = 0,
    hiddenToggleSignal: Int = 0,
    pendingOpenComicUniqueKey: String? = null,
    pendingOpenComicSignal: Int = 0,
    onConsumePendingOpenComic: (() -> Unit)? = null,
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
    val comicDriveSync = remember(koin) { koin.getOrNull<ComicDriveSyncService>() }
    val semanticDriveSync = remember(koin) { koin.getOrNull<SemanticDriveSyncService>() }
    val appLocaleTag = LocalAppLocale.current
    val metadataLookupLang = remember(appLocaleTag) { resolveComicLookupLanguage(appLocaleTag) }
    val storage = remember(koin) { koin.getOrNull<FileStorageManager>() }
    val externalAccess = remember(koin) {
        koin.getOrNull<ComicExternalFolderAccess>() ?: UnsupportedComicExternalFolderAccess
    }
    val fileOpener = remember(koin) { koin.getOrNull<FileOpener>() }
    val fileSaver = remember(koin) { koin.getOrNull<FileSaver>() }
    val filePicker = remember(koin) { koin.getOrNull<FilePicker>() }
    val apiFetcher = remember(koin) { koin.getOrNull<NoteeApiFetcher>() ?: NoteeNoNetwork }
    val metadataLookup = remember(apiFetcher) { ComicMetadataLookupService(apiFetcher) }
    val deviceSettings = remember(koin) { koin.getOrNull<DeviceSettings>() }
    val preferences = remember(deviceSettings) { deviceSettings?.let(::ComicReaderPreferences) }

    val externalStore = remember(koin, storage, externalAccess, comicOpener, comicStateRepository) {
        koin.getOrNull<ComicExternalLibraryStore>()
            ?: storage?.let {
                ComicExternalLibraryStore(
                    storage = it,
                    access = externalAccess,
                    opener = comicOpener,
                    onMigrateComicKey = { oldKey, newKey ->
                        comicStateRepository?.migrateKey(oldKey, newKey)
                    },
                )
            }
    }
    val comicLanManager = remember(koin) { koin.getOrNull<ComicLanLibraryManager>() }
    val cloudBackingStore = remember(koin) { koin.getOrNull<ComicCloudBackingStore>() }
    val driveAuth = remember(koin) { koin.getOrNull<DriveAuth>() }
    val continueIgnoreStore = remember(koin) { koin.getOrNull<ComicContinueIgnoreStore>() }
    val readingOrderStore = remember(koin) { koin.getOrNull<ComicReadingOrderStore>() }
    val hiddenStore = remember(koin) { koin.getOrNull<ComicHiddenStore>() }
    val hiddenLock = remember(koin) { koin.getOrNull<com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock>() }
    val noteRepository = remember(koin) { koin.getOrNull<NoteRepository>() }
    val readingOrders by (readingOrderStore?.readingOrders ?: remember { MutableStateFlow(emptyList<ComicReadingOrderDto>()) }).collectAsState()
    val hiddenMatcher by (hiddenStore?.matcher ?: remember { MutableStateFlow(ComicHiddenMatcher.EMPTY) }).collectAsState()
    val hiddenRules by (hiddenStore?.activeRules ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val hiddenLockState by (hiddenLock?.state ?: remember { MutableStateFlow(com.melanoxy.noteelus.data.notes.lock.ComicHiddenLockState()) }).collectAsState()
    val isHiddenUnlocked = hiddenLockState.isUnlocked
    var showHiddenUnlockDialog by remember { mutableStateOf(false) }
    var hiddenPasswordDialogMode by remember { mutableStateOf<ComicHiddenPasswordDialogMode?>(null) }
    var pendingHideAction by remember { mutableStateOf<Pair<String, String>?>(null) }
    var hiddenSystemKind by remember(hiddenLock) {
        mutableStateOf<com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind?>(null)
    }
    val requestHideRule: (String, String) -> Unit = { key, label ->
        if (hiddenLock?.needsPasswordSetup == true) {
            pendingHideAction = key to label
            hiddenPasswordDialogMode = ComicHiddenPasswordDialogMode.Setup
        } else {
            hiddenStore?.hide(key, label)
        }
    }
    LaunchedEffect(hiddenToggleSignal) {
        if (hiddenToggleSignal > 0 && hiddenLock != null) {
            if (hiddenLock.state.value.isUnlocked) {
                hiddenLock.lock()
            } else if (hiddenLock.needsPasswordSetup) {
                hiddenPasswordDialogMode = ComicHiddenPasswordDialogMode.Setup
            } else {
                showHiddenUnlockDialog = true
            }
        }
    }
    val lanAvailableKeys by (externalStore?.lanAvailableKeys ?: remember { MutableStateFlow(emptySet()) }).collectAsState()
    val driveAvailableFiles by (cloudBackingStore?.availableCloudFiles ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()
    val driveRequestedKeys by (cloudBackingStore?.requestedKeys ?: remember { MutableStateFlow(emptySet()) }).collectAsState()
    val driveTransferStates by (cloudBackingStore?.transferStates ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()
    val primaryDriveAccount by (driveAuth?.account ?: remember { MutableStateFlow(DriveAccount.SignedOut) }).collectAsState()
    val secondaryDriveAccounts by (driveAuth?.secondaryAccounts ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val isDriveSignedIn = primaryDriveAccount is DriveAccount.SignedIn ||
        secondaryDriveAccounts.any { it.account is DriveAccount.SignedIn }
    val driveBackedKeys = remember(driveAvailableFiles) { driveAvailableFiles.keys }
    val lanClientState by (comicLanManager?.clientState ?: remember { MutableStateFlow(ComicLanClientState.Disconnected) }).collectAsState()

    LaunchedEffect(comicLanManager) {
        comicLanManager?.autoConnectIfSaved()
    }

    val vaultState by (vault?.state ?: remember { MutableStateFlow(null) }).collectAsState()
    val comicStates by (comicStateRepository?.states ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()
    val isComicStatesLoaded by (comicStateRepository?.isLoaded ?: remember { MutableStateFlow(true) }).collectAsState()
    val externalSources by (externalStore?.sources ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val externalEntries by (externalStore?.entries ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
    val externalCoverPaths by (externalStore?.coverPaths ?: remember { MutableStateFlow(emptyMap()) }).collectAsState()
    val indexingProgress by (externalStore?.indexingProgress ?: remember { MutableStateFlow(null) }).collectAsState()
    val isExternalLoaded by (externalStore?.isLoaded ?: remember { MutableStateFlow(externalStore == null) }).collectAsState()
    val uiCache = externalStore?.uiCache

    var reloadTick by remember { mutableIntStateOf(0) }
    var isInitialLoading by remember { mutableStateOf(uiCache?.hasLoadedLibraryFiles != true) }
    var libraryFiles by remember {
        mutableStateOf(if (uiCache?.hasLoadedLibraryFiles == true) uiCache.libraryFiles else emptyList())
    }
    var searchQuery by remember { mutableStateOf("") }
    var activeComicPlaylist by remember { mutableStateOf<ActiveComicLaunch?>(null) }
    var comicFullScreen by remember { mutableStateOf(false) }
    var sourcesDialogOpen by remember { mutableStateOf(false) }
    LaunchedEffect(sourcesDialogOpen, hiddenLock) {
        if (sourcesDialogOpen && hiddenLock != null && hiddenSystemKind == null) {
            hiddenSystemKind = withContext(IoDispatcher) { hiddenLock.availableSystemKind() }
        }
    }
    var offlineRequisitionItemKey by remember { mutableStateOf<String?>(null) }
    var duplicatesDialogOpen by remember { mutableStateOf(false) }
    var metadataBatchProgress by remember { mutableStateOf<ComicMetadataBatchProgress?>(null) }
    var metadataBatchJob by remember { mutableStateOf<Job?>(null) }
    var semanticIndexJob by remember { mutableStateOf<Job?>(null) }
    val semanticSettings by SemanticSearchBridge.settingsFlow.collectAsState()
    var semanticIncludeInteriorPages by remember(preferences) {
        mutableStateOf(preferences?.loadSemanticIncludeInteriorPages() ?: false)
    }
    var autoSemanticIndex by remember(preferences) {
        mutableStateOf(preferences?.loadAutoSemanticIndex() ?: true)
    }
    var checkedMetadataSeries by remember(preferences) {
        mutableStateOf(preferences?.loadMetadataCheckedSeries().orEmpty())
    }
    var autoMetadataEnrich by remember(preferences) {
        mutableStateOf(preferences?.loadAutoMetadataEnrich() ?: false)
    }
    DisposableEffect(Unit) {
        onDispose {
            metadataBatchJob?.cancel()
        }
    }
    var externalRefreshMode by remember(preferences) {
        mutableStateOf(preferences?.loadExternalRefreshMode() ?: ComicExternalRefreshMode.ON_OPEN)
    }
    var localIgnoredContinue by remember(preferences) {
        mutableStateOf(preferences?.loadContinueIgnored().orEmpty())
    }
    val syncedIgnoredContinue by (continueIgnoreStore?.ignoredKeys ?: remember { MutableStateFlow(emptySet()) }).collectAsState()
    val ignoredContinue = if (continueIgnoreStore != null) syncedIgnoredContinue else localIgnoredContinue
    val updateIgnoredContinue: (Set<String>) -> Unit = { next ->
        if (continueIgnoreStore != null) {
            continueIgnoreStore.setIgnoredKeys(next)
        } else {
            localIgnoredContinue = next
            preferences?.saveContinueIgnored(next)
        }
    }
    var selectedContinue by remember(uiCache) {
        mutableStateOf(uiCache?.selectedContinueEntry)
    }
    val updateSelectedContinue: (ContinueCarouselSelection?) -> Unit = { next ->
        selectedContinue = next
        uiCache?.selectedContinueEntry = next
    }
    LaunchedEffect(activeComicPlaylist) {
        val openedItem = activeComicPlaylist?.let { (pl, i) -> pl.getOrNull(i) } ?: return@LaunchedEffect
        updateSelectedContinue(continueSelectionForItem(openedItem))
    }
    val latestRefreshMode by rememberUpdatedState(externalRefreshMode)

    val comicPosterPaths = remember {
        mutableStateMapOf<String, String?>().apply {
            if (uiCache != null && uiCache.comicPosterPaths.isNotEmpty()) {
                putAll(uiCache.comicPosterPaths)
            }
        }
    }
    val standaloneOriginLabel = stringResource(Res.string.gallery_standalone_label)
    val scope = rememberCoroutineScope()

    LaunchedEffect(externalStore, comicDriveSync, semanticDriveSync) {
        val store = externalStore ?: return@LaunchedEffect
        val shouldRefreshOnOpen = externalRefreshMode == ComicExternalRefreshMode.ON_OPEN ||
            externalRefreshMode == ComicExternalRefreshMode.ON_OPEN_AND_CLOSE
        store.ensureLoadedAndRefresh(autoRefresh = shouldRefreshOnOpen)
        if (comicDriveSync != null) {
            launch(IoDispatcher) {
                runCatching { comicDriveSync.syncAllAccounts() }
            }
        }
        if (semanticDriveSync != null) {
            launch(IoDispatcher) {
                runCatching { semanticDriveSync.syncAllAccounts() }
            }
        }
    }

    DisposableEffect(externalStore) {
        onDispose {
            val store = externalStore ?: return@onDispose
            val mode = latestRefreshMode
            if (mode == ComicExternalRefreshMode.ON_CLOSE || mode == ComicExternalRefreshMode.ON_OPEN_AND_CLOSE) {
                store.triggerBackgroundRefresh()
            }
        }
    }

    LaunchedEffect(noteFiles, reloadTick, vaultState, storage, driveSync) {
        val loaded = runCatching {
            noteFiles?.gallery?.library(noteId = null, place = null, openText = "")?.files.orEmpty()
        }.getOrDefault(emptyList())
        val localStorage = storage
        val discovered = if (localStorage != null && loaded.isNotEmpty()) {
            val knownKeys = comicPosterPaths.keys.toSet()
            withContext(IoDispatcher) {
                val result = HashMap<String, String?>()
                for (file in loaded) {
                    if (file.storedName in knownKeys) continue
                    val isComicOrPdf = FileType.fromExtension(file.extension) == FileType.COMIC ||
                        file.extension.equals("pdf", ignoreCase = true)
                    if (!isComicOrPdf) continue
                    val posterPath = when {
                        runCatching { localStorage.posterFileExists(file.storedName) }.getOrDefault(false) ->
                            localStorage.posterPathOf(file.storedName)
                        runCatching { localStorage.comicCoverExists(file.storedName) }.getOrDefault(false) ->
                            localStorage.comicCoverPathOf(file.storedName)
                        file.isOnlineOnly ->
                            runCatching { driveSync?.fetchVideoPoster(file.storedName) }.getOrNull()
                        else -> null
                    }
                    result[file.storedName] = posterPath
                }
                result
            }
        } else {
            emptyMap()
        }
        if (discovered.isNotEmpty()) {
            comicPosterPaths.putAll(discovered)
        }
        libraryFiles = loaded
        if (uiCache != null) {
            uiCache.libraryFiles = loaded
            uiCache.comicPosterPaths = comicPosterPaths.toMap()
            uiCache.hasLoadedLibraryFiles = true
        }
        isInitialLoading = false
    }

    val galleryFileByStoredName = remember(libraryFiles) { libraryFiles.associateBy { it.storedName } }
    val externalSourceById = remember(externalSources) { externalSources.associateBy { it.id } }

    val syncSnapshot = remember(
        libraryFiles,
        externalEntries,
        externalSourceById,
        externalCoverPaths,
        comicStates,
        standaloneOriginLabel,
        comicPosterPaths.size,
        lanAvailableKeys,
        driveBackedKeys,
        driveRequestedKeys,
        driveTransferStates,
        hiddenMatcher,
    ) {
        if (externalEntries.size <= ASYNC_ITEMS_THRESHOLD) {
            buildLibraryWorkspaceSnapshot(
                libraryFiles = libraryFiles,
                externalEntries = externalEntries,
                externalSourceById = externalSourceById,
                externalCoverPaths = externalCoverPaths,
                comicStates = comicStates,
                comicPosterPaths = comicPosterPaths.toMap(),
                standaloneOriginLabel = standaloneOriginLabel,
                lanAvailableKeys = lanAvailableKeys,
                driveBackedKeys = driveBackedKeys,
                driveRequestedKeys = driveRequestedKeys,
                driveTransferStates = driveTransferStates,
                hiddenMatcher = hiddenMatcher,
            )
        } else {
            null
        }
    }
    val initialCachedSnapshot = remember(uiCache) {
        val cache = uiCache ?: return@remember null
        val snap = cache.snapshot ?: return@remember null
        if (cache.snapshotExternalEntries === externalEntries &&
            cache.snapshotExternalSources === externalSources &&
            cache.snapshotExternalCoverPaths === externalCoverPaths &&
            cache.snapshotComicStates === comicStates &&
            cache.snapshotLibraryFiles === libraryFiles &&
            cache.snapshotPosterCount == comicPosterPaths.size &&
            cache.snapshotStandaloneLabel == standaloneOriginLabel &&
            cache.snapshotLanKeys == lanAvailableKeys &&
            cache.snapshotDriveBackedKeys == driveBackedKeys &&
            cache.snapshotDriveRequestedKeys == driveRequestedKeys &&
            cache.snapshotDriveTransferStates == driveTransferStates &&
            cache.snapshotHiddenKeys == hiddenMatcher.activeKeys
        ) {
            snap
        } else {
            null
        }
    }
    var asyncSnapshot by remember { mutableStateOf(initialCachedSnapshot ?: LibraryWorkspaceSnapshot()) }
    var hasBuiltAsyncSnapshot by remember { mutableStateOf(initialCachedSnapshot != null) }
    val isReaderOpen = activeComicPlaylist != null
    DisposableEffect(isReaderOpen, comicLanManager, comicDriveSync) {
        if (isReaderOpen) {
            comicLanManager?.setReaderActive(true)
        }
        onDispose {
            if (isReaderOpen) {
                comicLanManager?.setReaderActive(false)
                comicDriveSync?.flushPendingProgressSync()
            }
        }
    }
    LaunchedEffect(
        isReaderOpen,
        isExternalLoaded,
        isInitialLoading,
        isComicStatesLoaded,
        libraryFiles,
        externalEntries,
        externalSources,
        externalSourceById,
        externalCoverPaths,
        comicStates,
        standaloneOriginLabel,
        comicPosterPaths.size,
        lanAvailableKeys,
        driveBackedKeys,
        driveRequestedKeys,
        driveTransferStates,
        hiddenMatcher,
    ) {
        if (isReaderOpen && hasBuiltAsyncSnapshot) return@LaunchedEffect
        if (!isExternalLoaded || isInitialLoading || !isComicStatesLoaded) return@LaunchedEffect
        if (externalEntries.size > ASYNC_ITEMS_THRESHOLD) {
            val cache = uiCache
            val cachedMatch = cache != null &&
                cache.snapshot != null &&
                cache.snapshotExternalEntries === externalEntries &&
                cache.snapshotExternalSources === externalSources &&
                cache.snapshotExternalCoverPaths === externalCoverPaths &&
                cache.snapshotComicStates === comicStates &&
                cache.snapshotLibraryFiles === libraryFiles &&
                cache.snapshotPosterCount == comicPosterPaths.size &&
                cache.snapshotStandaloneLabel == standaloneOriginLabel &&
                cache.snapshotLanKeys == lanAvailableKeys &&
                cache.snapshotDriveBackedKeys == driveBackedKeys &&
                cache.snapshotDriveRequestedKeys == driveRequestedKeys &&
                cache.snapshotDriveTransferStates == driveTransferStates &&
                cache.snapshotHiddenKeys == hiddenMatcher.activeKeys
            if (cachedMatch) {
                asyncSnapshot = cache.snapshot!!
                hasBuiltAsyncSnapshot = true
                return@LaunchedEffect
            }
            val onlyCoversChanged = hasBuiltAsyncSnapshot && cache != null &&
                cache.snapshotExternalEntries === externalEntries &&
                cache.snapshotExternalSources === externalSources &&
                cache.snapshotComicStates === comicStates &&
                cache.snapshotLibraryFiles === libraryFiles &&
                cache.snapshotPosterCount == comicPosterPaths.size &&
                cache.snapshotStandaloneLabel == standaloneOriginLabel &&
                cache.snapshotLanKeys == lanAvailableKeys &&
                cache.snapshotDriveBackedKeys == driveBackedKeys &&
                cache.snapshotDriveRequestedKeys == driveRequestedKeys &&
                cache.snapshotDriveTransferStates == driveTransferStates &&
                cache.snapshotHiddenKeys == hiddenMatcher.activeKeys &&
                cache.snapshotExternalCoverPaths !== externalCoverPaths
            if (onlyCoversChanged) {
                delay(2_000L)
            } else if (indexingProgress != null && hasBuiltAsyncSnapshot) {
                delay(INDEXING_SNAPSHOT_COALESCE_MS)
            }
            val posterSnapshot = comicPosterPaths.toMap()
            val baseSnapshot = cache?.snapshot ?: asyncSnapshot
            val nextSnapshot = withContext(Dispatchers.Default) {
                if (onlyCoversChanged) {
                    patchSnapshotCoverPaths(baseSnapshot, externalCoverPaths)
                } else {
                    buildLibraryWorkspaceSnapshot(
                        libraryFiles = libraryFiles,
                        externalEntries = externalEntries,
                        externalSourceById = externalSourceById,
                        externalCoverPaths = externalCoverPaths,
                        comicStates = comicStates,
                        comicPosterPaths = posterSnapshot,
                        standaloneOriginLabel = standaloneOriginLabel,
                        lanAvailableKeys = lanAvailableKeys,
                        driveBackedKeys = driveBackedKeys,
                        driveRequestedKeys = driveRequestedKeys,
                        driveTransferStates = driveTransferStates,
                        hiddenMatcher = hiddenMatcher,
                    )
                }
            }
            asyncSnapshot = nextSnapshot
            if (cache != null) {
                cache.snapshotExternalEntries = externalEntries
                cache.snapshotExternalSources = externalSources
                cache.snapshotExternalCoverPaths = externalCoverPaths
                cache.snapshotComicStates = comicStates
                cache.snapshotLibraryFiles = libraryFiles
                cache.snapshotPosterCount = posterSnapshot.size
                cache.snapshotStandaloneLabel = standaloneOriginLabel
                cache.snapshotLanKeys = lanAvailableKeys
                cache.snapshotDriveBackedKeys = driveBackedKeys
                cache.snapshotDriveRequestedKeys = driveRequestedKeys
                cache.snapshotDriveTransferStates = driveTransferStates
                cache.snapshotHiddenKeys = hiddenMatcher.activeKeys
                cache.snapshot = nextSnapshot
            }
            hasBuiltAsyncSnapshot = true
        }
    }

    val workspaceSnapshot = syncSnapshot ?: asyncSnapshot
    val workspaceIsLoading = isInitialLoading ||
        !isExternalLoaded ||
        !isComicStatesLoaded ||
        (externalEntries.size > ASYNC_ITEMS_THRESHOLD && !hasBuiltAsyncSnapshot)
    val allComicLibraryItems = if (isExternalLoaded && !isInitialLoading && isComicStatesLoaded) {
        workspaceSnapshot.items
    } else {
        emptyList()
    }
    val comicLibraryItems = if (!isExternalLoaded || isInitialLoading || !isComicStatesLoaded) {
        emptyList()
    } else if (isHiddenUnlocked || hiddenMatcher.isEmpty) {
        workspaceSnapshot.items
    } else {
        workspaceSnapshot.visibleItems
    }
    val latestAllComicLibraryItems by rememberUpdatedState(allComicLibraryItems)
    val latestHiddenMatcher by rememberUpdatedState(hiddenMatcher)
    val latestRequestHideRule by rememberUpdatedState(requestHideRule)
    val onLockHiddenCb = remember(hiddenLock) { hiddenLock?.let { lock -> { lock.lock() } } }
    val onToggleHideFolderCb: ((ComicFolderNode) -> Unit)? = remember(hiddenStore) {
        hiddenStore?.let { store ->
            { node ->
                val resolved = resolveFolderNodeHiddenRule(node, latestAllComicLibraryItems)
                if (resolved != null) {
                    val (ruleKey, label) = resolved
                    if (store.matcher.value.isDirectlyHidden(ruleKey)) store.unhide(ruleKey)
                    else latestRequestHideRule(ruleKey, label)
                }
            }
        }
    }
    val onToggleHideSeriesCb: ((ComicSeriesGroup, List<String>?) -> Unit)? = remember(hiddenStore) {
        hiddenStore?.let { store ->
            { group, folderPath ->
                val (ruleKey, label) = resolveSeriesHiddenRule(group, folderPath, latestAllComicLibraryItems)
                if (store.matcher.value.isDirectlyHidden(ruleKey)) store.unhide(ruleKey)
                else latestRequestHideRule(ruleKey, label)
            }
        }
    }
    val onToggleHideComicCb: ((ComicLibraryItem, Boolean) -> Unit)? = remember(hiddenStore) {
        hiddenStore?.let { store ->
            { item, shouldHide ->
                val ruleKey = hiddenComicKey(item.storedName)
                if (shouldHide) latestRequestHideRule(ruleKey, cleanComicDisplayTitle(item.effectiveTitle))
                else store.unhide(ruleKey)
            }
        }
    }
    val isComicDirectlyHiddenCb: (ComicLibraryItem) -> Boolean = remember {
        { item -> latestHiddenMatcher.isComicDirectlyHidden(item.storedName) }
    }
    val isComicHiddenInheritedCb: (ComicLibraryItem) -> Boolean = remember {
        { item -> latestHiddenMatcher.isInheritedHiddenForComic(item) }
    }
    val visibleReadingOrders = remember(readingOrders, allComicLibraryItems, isHiddenUnlocked, hiddenMatcher) {
        if (isHiddenUnlocked || hiddenMatcher.isEmpty) readingOrders
        else hiddenMatcher.filterReadingOrders(readingOrders, allComicLibraryItems)
    }
    val visibleExternalSources = remember(externalSources, isHiddenUnlocked, hiddenMatcher) {
        if (isHiddenUnlocked || hiddenMatcher.isEmpty) externalSources
        else externalSources.filterNot { hiddenMatcher.isSourceHidden(it.displayName) }
    }
    LaunchedEffect(isHiddenUnlocked, hiddenMatcher) {
        if (!isHiddenUnlocked && !hiddenMatcher.isEmpty) {
            val active = activeComicPlaylist?.let { (pl, idx) -> pl.getOrNull(idx) }
            if (active != null && hiddenMatcher.isItemHidden(active)) {
                activeComicPlaylist = null
                comicFullScreen = false
            }
        }
    }
    val externalEntryByUniqueKey = workspaceSnapshot.externalEntryByUniqueKey

    LaunchedEffect(pendingOpenComicUniqueKey, pendingOpenComicSignal, workspaceIsLoading, comicLibraryItems) {
        val targetKey = pendingOpenComicUniqueKey ?: return@LaunchedEffect
        if (workspaceIsLoading) return@LaunchedEffect
        val target = comicLibraryItems.firstOrNull { it.uniqueKey == targetKey }
        if (target != null) {
            if (target.isOfflineUnavailable) {
                searchQuery = cleanComicDisplayTitle(target.effectiveTitle)
                sourcesDialogOpen = true
            } else {
                val targetFolder = target.externalRelativePath?.substringBeforeLast('/', missingDelimiterValue = "")
                val siblings = when {
                    target.isExternal && target.externalSourceId != null -> comicLibraryItems
                        .filter {
                            it.isExternal &&
                                it.externalSourceId == target.externalSourceId &&
                                it.externalRelativePath?.substringBeforeLast('/', missingDelimiterValue = "") == targetFolder
                        }
                        .sortedWith { a, b ->
                            com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator.compare(a.fileName, b.fileName)
                        }
                    else -> listOf(target)
                }
                val playlist = siblings.ifEmpty { listOf(target) }
                val idx = playlist.indexOfFirst { it.uniqueKey == target.uniqueKey }.coerceAtLeast(0)
                comicFullScreen = false
                activeComicPlaylist = ActiveComicLaunch(playlist, idx)
            }
        }
        onConsumePendingOpenComic?.invoke()
    }

    val readingStateKeys = remember(comicStates) { comicStates.keys }
    var duplicateSummary by remember { mutableStateOf(ComicDuplicateScanSummary()) }
    LaunchedEffect(isReaderOpen, externalEntries, readingStateKeys, isExternalLoaded) {
        if (isReaderOpen || !isExternalLoaded) return@LaunchedEffect
        if (externalEntries.size <= ASYNC_ITEMS_THRESHOLD) {
            duplicateSummary = detectComicDuplicates(externalEntries, readingStateKeys)
        } else {
            duplicateSummary = withContext(Dispatchers.Default) {
                detectComicDuplicates(externalEntries, readingStateKeys)
            }
        }
    }

    val openSessionForItem: suspend (ComicLibraryItem, (Float?) -> Unit) -> ComicBookSession? = { target, onProg ->
        val galleryFile = galleryFileByStoredName[target.storedName]
        val externalEntry = externalEntryByUniqueKey[target.uniqueKey]
        val externalSource = target.externalSourceId?.let { externalSourceById[it] }
        val localStorage = storage
        when {
            target.isExternal && comicLanManager != null &&
                target.storedName in lanAvailableKeys &&
                (externalSource?.isAccessible != true || externalSource.isLanRemote) -> {
                comicLanManager.openRemoteSession(target.storedName)
                    ?: if (comicDriveSync != null && localStorage != null && target.storedName in driveAvailableFiles) {
                        comicDriveSync.openCloudComicSession(
                            comicKey = target.storedName,
                            fileName = target.fileName,
                            format = target.format,
                            comicOpener = comicOpener,
                            storage = localStorage,
                            onDownloadProgress = onProg,
                        )
                    } else null
            }
            target.isExternal && externalEntry != null && externalSource != null && externalSource.isAccessible && !externalSource.isCloudSynced -> {
                externalAccess.openComicSession(externalEntry.toFileEntry(), externalSource, comicOpener)
                    ?: run {
                        scope.launch(IoDispatcher) {
                            runCatching { externalStore?.probeLocalSourcesAccessibility() }
                        }
                        when {
                            comicLanManager != null && target.storedName in lanAvailableKeys ->
                                comicLanManager.openRemoteSession(target.storedName)
                            comicDriveSync != null && localStorage != null && target.storedName in driveAvailableFiles ->
                                comicDriveSync.openCloudComicSession(
                                    comicKey = target.storedName,
                                    fileName = target.fileName,
                                    format = target.format,
                                    comicOpener = comicOpener,
                                    storage = localStorage,
                                    onDownloadProgress = onProg,
                                )
                            else -> null
                        }
                    }
            }
            target.isExternal && comicDriveSync != null && localStorage != null && target.storedName in driveAvailableFiles ->
                comicDriveSync.openCloudComicSession(
                    comicKey = target.storedName,
                    fileName = target.fileName,
                    format = target.format,
                    comicOpener = comicOpener,
                    storage = localStorage,
                    onDownloadProgress = onProg,
                )
            target.isExternal && externalEntry != null && externalSource != null ->
                externalAccess.openComicSession(externalEntry.toFileEntry(), externalSource, comicOpener)
            localStorage != null -> openDriveAwareComicSession(
                localPath = galleryFile?.path ?: target.path,
                storedName = target.storedName,
                sealedContainerUuid = target.sealedContainerUuid,
                isOnlineOnly = galleryFile?.isOnlineOnly ?: target.isOnlineOnly,
                comicOpener = comicOpener,
                driveSync = driveSync,
                storage = localStorage,
                vault = vault,
                onDownloadProgress = onProg,
            )
            target.path.isNotEmpty() -> comicOpener.open(target.path, target.fileName)
            else -> null
        }
    }

    val loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)? = noteRepository?.let { repo ->
        {
            withContext(IoDispatcher) {
                val spacesTree = runCatching { repo.getSpacesTreeFlow().first() }.getOrNull()
                val rawNotes = if (spacesTree != null) {
                    buildList {
                        for (branch in spacesTree.spaces) {
                            val tree = branch.tree
                            for (c in tree.containers) {
                                if (c.container.isEncrypted) continue
                                addAll(c.notes)
                                for (f in c.folders) addAll(f.notes)
                            }
                            for (f in tree.folders) addAll(f.notes)
                        }
                    }
                } else {
                    emptyList()
                }
                val liveNotes = rawNotes
                    .filter { it.deletedAt == null }
                    .distinctBy { it.uuid }
                val withTexts = runCatching { repo.withTheirTexts(liveNotes) }.getOrDefault(liveNotes)
                withTexts.flatMap { note ->
                    extractMarkdownTablesFromNote(
                        noteId = note.id,
                        noteUuid = note.uuid,
                        noteTitle = note.title,
                        markdown = note.content,
                    )
                }
            }
        }
    }

    ComicLibraryScreen(
        items = comicLibraryItems,
        isLoading = workspaceIsLoading,
        sessionCache = uiCache,
        ignoredContinue = ignoredContinue,
        onIgnoreContinueChange = updateIgnoredContinue,
        selectedContinue = selectedContinue,
        onSelectedContinueChange = updateSelectedContinue,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        loadCover = { item, widthPx ->
            if (item.isExternal) {
                val entry = externalEntryByUniqueKey[item.uniqueKey]
                val source = item.externalSourceId?.let { externalSourceById[it] }
                if (comicLanManager != null && item.storedName in lanAvailableKeys && (source?.isAccessible != true || source.isLanRemote)) {
                    comicLanManager.fetchAndDecodeCover(item.storedName, widthPx)
                } else {
                    if (entry != null && externalStore != null) {
                        externalStore.getOrCacheCoverPath(entry, widthPx)
                    }
                    null
                }
            } else if (item.path.isNotEmpty()) {
                val (rendered, savedPath) = withContext(IoDispatcher) {
                    val img = runCatching { comicOpener.renderCover(item.path, widthPx, item.fileName) }.getOrNull()
                    val path = if (img != null && storage != null && !item.isSealed) {
                        val jpeg = encodeComicBitmapToJpeg(img.picture, normalizedCrop = null, quality = 80)
                        jpeg?.let { bytes ->
                            runCatching { storage.saveComicCover(item.storedName, bytes) }.getOrNull()
                        }
                    } else null
                    img to path
                }
                if (savedPath != null) {
                    comicPosterPaths[item.storedName] = savedPath
                }
                rendered
            } else null
        },
        onOpenComic = { clicked, playlist ->
            val idx = playlist.indexOfFirst { it.uniqueKey == clicked.uniqueKey }.coerceAtLeast(0)
            comicFullScreen = false
            activeComicPlaylist = ActiveComicLaunch(playlist, idx)
        },
        onOpenComicAtPage = { clicked, playlist, pageIndex ->
            val safeList = playlist.ifEmpty { listOf(clicked) }
            val idx = safeList.indexOfFirst { it.uniqueKey == clicked.uniqueKey }.coerceAtLeast(0)
            comicFullScreen = false
            activeComicPlaylist = ActiveComicLaunch(safeList, idx, startPageOverride = pageIndex.coerceAtLeast(0))
        },
        openComicSession = { target, onProg -> openSessionForItem(target) { p -> if (p != null) onProg(p) } },
        readingOrders = visibleReadingOrders,
        onSaveReadingOrder = readingOrderStore?.let { store -> { order -> store.upsertOrder(order) } },
        onDeleteReadingOrder = readingOrderStore?.let { store -> { id -> store.deleteOrder(id) } },
        onToggleOrderEntryRead = readingOrderStore?.let { store -> { orderId, uid, isRead -> store.setEntryMarkedRead(orderId, uid, isRead) } },
        loadNoteTableCandidates = loadNoteTableCandidates,
        onEditMetadata = { item, update ->
            scope.launch {
                comicStateRepository?.updateMetadataOverrides(
                    storedName = item.storedName,
                    titleOverride = update.title,
                    seriesOverride = update.series,
                    issueNumberOverride = update.issueNumber,
                    readingDirectionOverride = if (update.isManga) "RTL" else "LTR",
                    sealedContainerUuid = item.sealedContainerUuid,
                    isFavorite = update.isFavorite,
                    summaryOverride = update.summary,
                    writerOverride = update.writer,
                    pencillerOverride = update.penciller,
                    publisherOverride = update.publisher,
                    yearOverride = update.year,
                    genreOverride = update.genre,
                    updateExtendedMetadata = true,
                )
                if (update.readStatusChange != null) {
                    comicStateRepository?.markRead(
                        storedName = item.storedName,
                        isRead = update.readStatusChange,
                        pageCount = item.progress.pageCount,
                        sealedContainerUuid = item.sealedContainerUuid,
                    )
                    if (update.readStatusChange) {
                        cloudBackingStore?.clearRequestIfPresent(item.storedName)
                    }
                }
            }
        },
        onToggleFavorite = { item, isFav ->
            scope.launch {
                comicStateRepository?.toggleFavorite(
                    storedName = item.storedName,
                    isFavorite = isFav,
                    sealedContainerUuid = item.sealedContainerUuid,
                )
            }
        },
        onLookupMetadata = { query, seriesHint, issueHint ->
            metadataLookup.search(query, seriesHint, issueHint, languageIso = metadataLookupLang)
        },
        onOpenOfflineItem = { offlineItem ->
            offlineRequisitionItemKey = offlineItem.uniqueKey
        },
        isDriveSignedIn = isDriveSignedIn,
        onRequestDriveBacking = { item, requested ->
            cloudBackingStore?.setRequested(item.storedName, requested)
        },
        onToggleRead = { item, read ->
            scope.launch {
                comicStateRepository?.markRead(
                    storedName = item.storedName,
                    isRead = read,
                    pageCount = item.progress.pageCount,
                    sealedContainerUuid = item.sealedContainerUuid,
                )
                if (read) {
                    cloudBackingStore?.clearRequestIfPresent(item.storedName)
                }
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
        onManageSources = { sourcesDialogOpen = true },
        duplicateCount = duplicateSummary.groups.size,
        indexingProgress = indexingProgress,
        preferences = preferences,
        searchFocusSignal = searchFocusSignal,
        onOpenDrawer = onOpenDrawer,
        onClose = onClose,
        isHiddenUnlocked = isHiddenUnlocked,
        onLockHidden = onLockHiddenCb,
        onToggleHideFolder = onToggleHideFolderCb,
        onToggleHideSeries = onToggleHideSeriesCb,
        onToggleHideComic = onToggleHideComicCb,
        isComicDirectlyHidden = isComicDirectlyHiddenCb,
        isComicHiddenInherited = isComicHiddenInheritedCb,
        modifier = modifier,
    )

    val missingMetadataTargets = remember(sourcesDialogOpen, metadataBatchProgress, comicLibraryItems, standaloneOriginLabel, checkedMetadataSeries) {
        if (sourcesDialogOpen || metadataBatchProgress != null) {
            selectSeriesNeedingMetadata(comicLibraryItems, standaloneOriginLabel, checkedMetadataSeries)
        } else {
            emptyList()
        }
    }

    val effectiveExternalCoverCount = if (semanticSettings.isVisionReady) externalCoverPaths.size else 0
    val needsContentSignature = (autoSemanticIndex && semanticSettings.isDesktopEngineSupported && semanticSettings.isTextReady) ||
        autoMetadataEnrich
    var libraryContentSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(
        isReaderOpen,
        needsContentSignature,
        workspaceIsLoading,
        externalEntries,
        libraryFiles,
        effectiveExternalCoverCount,
        comicStates,
        semanticIncludeInteriorPages,
    ) {
        if (isReaderOpen || workspaceIsLoading || !needsContentSignature) return@LaunchedEffect
        val nextSig = withContext(Dispatchers.Default) {
            computeComicLibraryContentSignature(
                externalEntries = externalEntries,
                libraryFiles = libraryFiles,
                externalCoverCount = effectiveExternalCoverCount,
                comicStates = comicStates,
                includeInteriorPages = semanticIncludeInteriorPages,
            )
        }
        libraryContentSignature = nextSig
    }

    val launchComicSemanticIndex: (Boolean) -> Unit = { silentIfUpToDate ->
        if (semanticSettings.isDesktopEngineSupported &&
            !(silentIfUpToDate && SemanticSearchBridge.comicIndexProgressFlow.value.isRunning)
        ) {
            semanticIndexJob?.cancel()
            val itemsSnapshot = comicLibraryItems
            val entriesMap = externalEntryByUniqueKey
            val sourcesMap = externalSourceById
            val includeInteriors = semanticIncludeInteriorPages
            semanticIndexJob = scope.launch(IoDispatcher) {
                val inputs = buildComicSemanticSeriesInputs(
                    items = itemsSnapshot,
                    standaloneLabel = standaloneOriginLabel,
                    includeInteriorPages = includeInteriors,
                    comicOpener = comicOpener,
                    externalAccess = externalAccess,
                    externalEntryByUniqueKey = entriesMap,
                    externalSourceById = sourcesMap,
                )
                SemanticSearchBridge.indexComicSeries(
                    inputs = inputs,
                    includeInteriorPages = includeInteriors,
                    silentIfUpToDate = silentIfUpToDate,
                )
            }
        }
    }

    val startComicSemanticIndex: (() -> Unit)? = if (semanticSettings.isDesktopEngineSupported) {
        { launchComicSemanticIndex(false) }
    } else null

    val stopComicSemanticIndex: () -> Unit = {
        SemanticSearchBridge.cancelComicIndexing()
        semanticIndexJob?.cancel()
        semanticIndexJob = null
    }

    val startMetadataEnrich: (() -> Unit)? = if (comicStateRepository != null) {
        {
            metadataBatchJob?.cancel()
            val initialChecked = checkedMetadataSeries
            val itemsSnapshot = comicLibraryItems
            metadataBatchJob = scope.launch(IoDispatcher) {
                try {
                    val result = runComicMetadataBatchEnrichment(
                        items = itemsSnapshot,
                        standaloneLabel = standaloneOriginLabel,
                        initialChecked = initialChecked,
                        metadataLookup = metadataLookup,
                        comicStateRepository = comicStateRepository,
                        languageIso = metadataLookupLang,
                        onCheckedSnapshot = { persistSnapshot ->
                            checkedMetadataSeries = persistSnapshot
                            preferences?.saveMetadataCheckedSeries(persistSnapshot)
                        },
                        onProgress = { prog ->
                            metadataBatchProgress = prog
                        },
                    )
                    if (result.enriched > 0 && autoSemanticIndex && SemanticSearchBridge.settingsFlow.value.isTextReady) {
                        launchComicSemanticIndex(true)
                    }
                } catch (_: CancellationException) {
                    // Progress already updated inside runComicMetadataBatchEnrichment.
                }
            }
        }
    } else null

    val resetCheckedMetadataSeries: () -> Unit = {
        checkedMetadataSeries = emptySet()
        preferences?.saveMetadataCheckedSeries(emptySet())
        metadataBatchProgress = null
    }

    val stopMetadataEnrich: () -> Unit = {
        metadataBatchJob?.cancel()
        metadataBatchJob = null
        metadataBatchProgress = metadataBatchProgress?.copy(isRunning = false)
    }

    LaunchedEffect(
        autoSemanticIndex,
        libraryContentSignature,
        workspaceIsLoading,
        indexingProgress == null,
        semanticSettings.isDesktopEngineSupported,
        semanticSettings.isTextReady,
        semanticSettings.isVisionReady,
        semanticIncludeInteriorPages,
    ) {
        val sig = libraryContentSignature ?: return@LaunchedEffect
        if (!autoSemanticIndex || workspaceIsLoading || indexingProgress != null) return@LaunchedEffect
        if (!semanticSettings.isDesktopEngineSupported || !semanticSettings.isTextReady) return@LaunchedEffect
        if (comicLibraryItems.isEmpty()) return@LaunchedEffect
        val autoKey = "$sig|v=${semanticSettings.isVisionReady}|mv=${semanticSettings.installedVersion}"
        if (uiCache?.lastAutoSemanticSignature == autoKey) return@LaunchedEffect
        delay(1200L)
        if (SemanticSearchBridge.comicIndexProgressFlow.value.isRunning) return@LaunchedEffect
        uiCache?.lastAutoSemanticSignature = autoKey
        launchComicSemanticIndex(true)
    }

    LaunchedEffect(autoMetadataEnrich, libraryContentSignature, workspaceIsLoading, indexingProgress == null, externalEntries.size) {
        if (libraryContentSignature == null) return@LaunchedEffect
        if (!autoMetadataEnrich || workspaceIsLoading || indexingProgress != null) return@LaunchedEffect
        if (comicLibraryItems.isEmpty() || metadataBatchProgress?.isRunning == true) return@LaunchedEffect
        val pending = selectSeriesNeedingMetadata(comicLibraryItems, standaloneOriginLabel, checkedMetadataSeries)
        if (pending.isNotEmpty()) {
            startMetadataEnrich?.invoke()
        }
    }

    if (sourcesDialogOpen) {
        val discoveredLanServers by (comicLanManager?.discoveredServers ?: remember { MutableStateFlow(emptyList()) }).collectAsState()
        val lanServerState by (comicLanManager?.serverState ?: remember { MutableStateFlow(com.melanoxy.noteelus.data.lan.ComicLanServerState()) }).collectAsState()
        val lanSavedEndpoint by (comicLanManager?.savedEndpoint ?: remember { MutableStateFlow(null) }).collectAsState()
        val autoBackOngoingReading by (cloudBackingStore?.autoBackOngoingReading ?: remember { MutableStateFlow(true) }).collectAsState()
        val coverSyncStatus by (comicDriveSync?.coverSyncStatus ?: remember { MutableStateFlow(ComicCoverSyncStatus()) }).collectAsState()
        val comicSemanticStats by SemanticSearchBridge.comicStatsFlow.collectAsState()
        val comicSemanticProgress by SemanticSearchBridge.comicIndexProgressFlow.collectAsState()
        ComicSourcesDialog(
            sources = visibleExternalSources,
            isSupported = externalStore?.isSupported == true,
            indexingProgress = indexingProgress,
            formatDisplayPath = { src -> externalStore?.formatDisplayPath(src) ?: src.path },
            refreshMode = externalRefreshMode,
            onRefreshModeChange = { next ->
                externalRefreshMode = next
                preferences?.saveExternalRefreshMode(next)
            },
            onAddFolder = {
                externalStore?.launchAddFolder()
            },
            onRescanSource = { sourceId ->
                externalStore?.launchRescanSource(sourceId)
            },
            onRescanAll = {
                externalStore?.launchRescanAll()
            },
            onRemoveSource = { sourceId ->
                externalStore?.launchRemoveFolder(sourceId)
            },
            onExportBackup = if (comicStateRepository != null && fileSaver != null) {
                {
                    val json = comicStateRepository.exportBackupJson()
                    fileSaver.saveFile(json.encodeToByteArray(), "noteelus-library-backup", "json")
                }
            } else null,
            onImportBackup = if (comicStateRepository != null && filePicker != null) {
                {
                    val picked = filePicker.pickFiles(listOf("json")).firstOrNull()
                    if (picked != null) {
                        val raw = picked.readBytes().decodeToString()
                        val imported = comicStateRepository.importBackupJson(raw)
                        if (imported == null) ComicBackupImportResult.Invalid
                        else ComicBackupImportResult.Imported(imported)
                    } else {
                        ComicBackupImportResult.Cancelled
                    }
                }
            } else null,
            duplicateSummary = duplicateSummary,
            onOpenDuplicates = if (externalStore != null) {
                { duplicatesDialogOpen = true }
            } else null,
            ignoredContinueEntries = remember(ignoredContinue, comicLibraryItems) {
                resolveIgnoredContinueEntries(ignoredContinue, comicLibraryItems)
            },
            onUnignoreContinue = { key ->
                updateIgnoredContinue(ignoredContinue - key)
            },
            onRestoreIgnoredContinue = {
                updateIgnoredContinue(emptySet())
            },
            missingMetadataSeriesCount = missingMetadataTargets.size,
            checkedMetadataSeriesCount = checkedMetadataSeries.size,
            metadataBatchProgress = metadataBatchProgress,
            autoMetadataEnrich = autoMetadataEnrich,
            onToggleAutoMetadataEnrich = { next ->
                autoMetadataEnrich = next
                preferences?.saveAutoMetadataEnrich(next)
            },
            onStartMetadataEnrich = startMetadataEnrich,
            onStopMetadataEnrich = stopMetadataEnrich,
            onResetCheckedMetadata = resetCheckedMetadataSeries,
            semanticSettings = semanticSettings,
            comicSemanticStats = comicSemanticStats,
            comicSemanticProgress = comicSemanticProgress,
            semanticIncludeInteriorPages = semanticIncludeInteriorPages,
            onToggleSemanticInteriorPages = { next ->
                semanticIncludeInteriorPages = next
                preferences?.saveSemanticIncludeInteriorPages(next)
            },
            autoSemanticIndex = autoSemanticIndex,
            onToggleAutoSemanticIndex = { next ->
                autoSemanticIndex = next
                preferences?.saveAutoSemanticIndex(next)
            },
            onStartSemanticIndex = startComicSemanticIndex,
            onStopSemanticIndex = stopComicSemanticIndex,
            lanHostSupported = comicLanManager?.hostSupported == true,
            lanClientSupported = comicLanManager?.clientSupported == true,
            lanServerState = lanServerState,
            lanClientState = lanClientState,
            lanSavedEndpoint = lanSavedEndpoint,
            discoveredLanServers = discoveredLanServers,
            onStartLanDiscovery = comicLanManager?.let { mgr -> { mgr.startDiscovery() } },
            onStopLanDiscovery = comicLanManager?.let { mgr -> { mgr.stopDiscovery() } },
            onConnectDiscoveredLan = if (comicLanManager != null) {
                { server, code ->
                    scope.launch { comicLanManager.connectToDiscovered(server, code) }
                }
            } else null,
            onToggleLanServer = if (comicLanManager != null) {
                { enabled ->
                    scope.launch { comicLanManager.setServerEnabled(enabled) }
                }
            } else null,
            onRegenerateLanCode = comicLanManager?.let { mgr -> { mgr.regenerateAccessCode(); Unit } },
            onConnectLan = if (comicLanManager != null) {
                { hostPort, code ->
                    scope.launch { comicLanManager.connect(hostPort, code) }
                }
            } else null,
            onReconnectLan = if (comicLanManager != null) {
                {
                    scope.launch { comicLanManager.reconnectSaved() }
                }
            } else null,
            onRefreshLan = if (comicLanManager != null) {
                {
                    scope.launch { comicLanManager.refreshRemoteCatalog() }
                }
            } else null,
            onDisconnectLan = if (comicLanManager != null) {
                { forget ->
                    scope.launch { comicLanManager.disconnect(forget) }
                }
            } else null,
            driveSignedIn = isDriveSignedIn,
            driveBackedCount = driveAvailableFiles.size,
            driveBackedBytes = driveAvailableFiles.values.sumOf { it.byteSize },
            driveRequestedCount = driveRequestedKeys.size,
            driveActiveUploadProgress = driveTransferStates.values
                .filterIsInstance<ComicCloudTransferState.Uploading>()
                .firstOrNull()?.progress,
            autoBackOngoingReading = autoBackOngoingReading,
            onToggleAutoBackOngoingReading = cloudBackingStore?.let { store ->
                { enabled -> store.setAutoBackOngoingReading(enabled) }
            },
            onSyncDriveCloudNow = comicDriveSync?.let { svc ->
                {
                    scope.launch(IoDispatcher) {
                        runCatching { svc.syncAllAccounts() }
                        runCatching { svc.syncCloudFilesNow() }
                        svc.triggerCoverPackSyncNow()
                    }
                }
            },
            onClearDriveCloudFiles = if (comicDriveSync != null && cloudBackingStore != null) {
                {
                    scope.launch(IoDispatcher) {
                        cloudBackingStore.clearAllRequests()
                        runCatching { comicDriveSync.purgeAllCloudFiles() }
                        runCatching { comicDriveSync.syncAllAccounts() }
                    }
                }
            } else null,
            driveCloudItems = remember(
                sourcesDialogOpen,
                comicLibraryItems,
                externalSourceById,
                driveAvailableFiles,
                driveRequestedKeys,
                driveTransferStates,
                ignoredContinue,
                autoBackOngoingReading,
            ) {
                if (!sourcesDialogOpen) emptyList() else {
                    val rowsByKey = LinkedHashMap<String, DriveCloudItemRow>()
                    for (item in comicLibraryItems) {
                        if (!item.isExternal || !item.storedName.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) continue
                        val key = item.storedName
                        if (key in rowsByKey) continue
                        val source = item.externalSourceId?.let { externalSourceById[it] }
                        val localAccessible = source?.isAccessible == true && !source.isCloudSynced && !source.isLanRemote
                        val isManual = key in driveRequestedKeys
                        val bKey = continueBucketKeyOf(item)
                        val isIgnored = isContinueKeyIgnored("item:$key", ignoredContinue) ||
                            (bKey != null && isContinueKeyIgnored("series:$bKey", ignoredContinue))
                        val isOngoing = autoBackOngoingReading && !item.progress.isRead && item.progress.currentPage > 0 && !isIgnored
                        val transfer = driveTransferStates[key]
                        val inDrive = key in driveAvailableFiles
                        if (!inDrive && !isManual && !isOngoing && transfer == null) continue
                        val status = when {
                            transfer is ComicCloudTransferState.Uploading -> DriveCloudItemStatus.UPLOADING
                            transfer is ComicCloudTransferState.Failed -> DriveCloudItemStatus.FAILED
                            inDrive -> DriveCloudItemStatus.AVAILABLE
                            localAccessible -> DriveCloudItemStatus.QUEUED_LOCAL
                            else -> DriveCloudItemStatus.WAITING_DISK
                        }
                        rowsByKey[key] = DriveCloudItemRow(
                            comicKey = key,
                            title = cleanComicDisplayTitle(item.effectiveTitle),
                            sizeBytes = driveAvailableFiles[key]?.byteSize?.takeIf { it > 0L } ?: item.sizeBytes,
                            status = status,
                            isManualRequest = isManual,
                            uploadProgress = (transfer as? ComicCloudTransferState.Uploading)?.progress,
                            errorReason = (transfer as? ComicCloudTransferState.Failed)?.reason,
                        )
                    }
                    rowsByKey.values.sortedBy { it.status.ordinal }
                }
            },
            onCancelDriveRequest = cloudBackingStore?.let { store ->
                { comicKey -> store.setRequested(comicKey, false) }
            },
            coverSyncStatus = coverSyncStatus,
            onSyncCoversNow = comicDriveSync?.let { svc ->
                {
                    scope.launch(IoDispatcher) {
                        runCatching { svc.syncCoversNow() }
                    }
                }
            },
            isHiddenUnlocked = isHiddenUnlocked,
            hiddenRules = hiddenRules,
            hiddenHasPassword = hiddenLockState.hasPassword,
            hiddenSystemUnlockEnabled = hiddenLockState.systemUnlockEnabled,
            hiddenSystemKind = hiddenSystemKind,
            hiddenNeedsPasswordSetup = hiddenLock?.needsPasswordSetup == true,
            onRequestRevealHidden = hiddenLock?.let { { showHiddenUnlockDialog = true } },
            onLockHidden = hiddenLock?.let { lock -> { lock.lock() } },
            onToggleHiddenSystemUnlock = hiddenLock?.let { lock ->
                { enabled ->
                    scope.launch {
                        val reason = when (lock.availableSystemKind()) {
                            com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind.TouchId,
                            com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind.MacPassword,
                            -> com.melanoxy.noteelus.core.common.getString(
                                com.melanoxy.noteelus.core.resources.Res.string.comic_hidden_system_reason_mac,
                            )
                            else -> com.melanoxy.noteelus.core.common.getString(
                                com.melanoxy.noteelus.core.resources.Res.string.comic_hidden_system_reason_other,
                            )
                        }
                        lock.setSystemUnlockEnabled(enabled, reason)
                    }
                }
            },
            onOpenHiddenPasswordDialog = hiddenLock?.let { { mode -> hiddenPasswordDialogMode = mode } },
            onUnhideRule = hiddenStore?.let { store -> { key -> store.unhide(key) } },
            onHideSource = hiddenStore?.let { _ ->
                { source -> requestHideRule(hiddenSourceKey(source.displayName), source.displayName) }
            },
            onDismiss = { sourcesDialogOpen = false },
        )
    }

    if (showHiddenUnlockDialog && hiddenLock != null) {
        ComicHiddenUnlockDialog(
            lock = hiddenLock,
            onUnlocked = { showHiddenUnlockDialog = false },
            onDismiss = { showHiddenUnlockDialog = false },
        )
    }

    val pwdMode = hiddenPasswordDialogMode
    if (pwdMode != null && hiddenLock != null) {
        ComicHiddenPasswordDialog(
            mode = pwdMode,
            lock = hiddenLock,
            onSuccess = {
                hiddenPasswordDialogMode = null
                if (pwdMode == ComicHiddenPasswordDialogMode.Setup) {
                    val pending = pendingHideAction
                    pendingHideAction = null
                    if (pending != null) {
                        hiddenStore?.hide(pending.first, pending.second)
                    }
                }
            },
            onDismiss = {
                hiddenPasswordDialogMode = null
                pendingHideAction = null
            },
        )
    }

    val reqItem = offlineRequisitionItemKey?.let { key ->
        comicLibraryItems.firstOrNull { it.uniqueKey == key }
    }
    if (reqItem != null) {
        ComicDriveRequisitionDialog(
            item = reqItem,
            isDriveSignedIn = isDriveSignedIn,
            loadCover = { item, w ->
                if (item.isExternal) {
                    externalStore?.entries?.value?.firstOrNull { it.uniqueKey == item.uniqueKey }?.let { entry ->
                        externalStore.getOrCacheCoverPath(entry, w)
                    }
                    null
                } else null
            },
            onRequestDriveBacking = { requested ->
                cloudBackingStore?.setRequested(reqItem.storedName, requested)
            },
            onManageSources = { sourcesDialogOpen = true },
            onDismiss = { offlineRequisitionItemKey = null },
        )
    }

    if (duplicatesDialogOpen && externalStore != null) {
        ComicDuplicatesDialog(
            summary = duplicateSummary,
            coverPaths = externalCoverPaths,
            canDelete = externalStore.canDeleteExternalFiles,
            onDeleteEntries = { targets -> externalStore.deleteDuplicateEntries(targets) },
            onDismiss = { duplicatesDialogOpen = false },
        )
    }

    val activePlaylist = activeComicPlaylist
    if (activePlaylist != null) {
        val playlist = activePlaylist.playlist
        val idx = activePlaylist.index
        val currentItem = playlist.getOrNull(idx)
        if (currentItem != null) {
            val prevItem = playlist.getOrNull(idx - 1)
            val nextItem = playlist.getOrNull(idx + 1)
            val canOpenExternal = fileOpener != null &&
                currentItem.path.isNotEmpty() &&
                !currentItem.path.startsWith("content://")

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
                    openSession = { onProg -> openSessionForItem(currentItem, onProg) },
                    sessionKey = "${currentItem.storedName}:${currentItem.path}:${activePlaylist.startPageOverride ?: -1}",
                    preferences = preferences,
                    comicPrefsKey = currentItem.storedName.ifBlank { currentItem.uniqueKey },
                    translationKey = currentItem.storedName.ifBlank { currentItem.uniqueKey },
                    sourcePathForTranslation = currentItem.path.takeIf { it.isNotBlank() && !it.startsWith("content://") },
                    sealedContainerUuid = currentItem.sealedContainerUuid,
                    onExportTranslatedCbz = if (fileSaver != null && currentItem.path.isNotBlank() && !currentItem.path.startsWith("content://")) {
                        { suggestedName, onPickedPath ->
                            val parent = currentItem.path.substringBeforeLast('/', missingDelimiterValue = "")
                            val outPath = if (parent.isNotBlank()) "$parent/$suggestedName" else suggestedName
                            onPickedPath(outPath)
                        }
                    } else null,
                    isTouch = !platformIsDesktop(),
                    isFullScreen = comicFullScreen,
                    onToggleFullScreen = { comicFullScreen = !comicFullScreen },
                    onClose = {
                        if (comicFullScreen) comicFullScreen = false else activeComicPlaylist = null
                    },
                    initialPage = activePlaylist.startPageOverride ?: currentItem.progress.currentPage,
                    initialBookmarks = currentItem.progress.bookmarks,
                    initialDirectionOverride = currentItem.progress.readingDirectionOverride,
                    initialOffsetOverride = currentItem.progress.doublePageOffsetOverride,
                    onProgressChanged = { page, count, isRead, bookmarks, dirOverride, offsetOverride ->
                        scope.launch(IoDispatcher) {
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
                            if (isRead) {
                                cloudBackingStore?.clearRequestIfPresent(currentItem.storedName)
                            }
                        }
                    },
                    onOpenExternal = if (canOpenExternal) {
                        {
                            scope.launch {
                                runCatching { fileOpener.open(currentItem.path) }
                            }
                        }
                    } else null,
                    onResetProgress = if (comicStateRepository != null) {
                        {
                            scope.launch {
                                comicStateRepository.markRead(
                                    storedName = currentItem.storedName,
                                    isRead = false,
                                    pageCount = currentItem.progress.pageCount,
                                    sealedContainerUuid = currentItem.sealedContainerUuid,
                                )
                            }
                            comicFullScreen = false
                            activeComicPlaylist = null
                        }
                    } else null,
                    previousIssueTitle = prevItem?.effectiveTitle,
                    nextIssueTitle = nextItem?.effectiveTitle,
                    onOpenPreviousIssue = prevItem?.let { { activeComicPlaylist = ActiveComicLaunch(playlist, idx - 1) } },
                    onOpenNextIssue = nextItem?.let { { activeComicPlaylist = ActiveComicLaunch(playlist, idx + 1) } },
                    metadataOverride = currentItem.effectiveMetadata,
                )
            }
        }
    }
}

private fun comicCardProgressOf(
    saved: com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity?,
): ComicCardProgress = if (saved != null) {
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
        isFavorite = saved.isFavorite,
        summaryOverride = saved.summaryOverride,
        writerOverride = saved.writerOverride,
        pencillerOverride = saved.pencillerOverride,
        publisherOverride = saved.publisherOverride,
        yearOverride = saved.yearOverride,
        genreOverride = saved.genreOverride,
    )
} else ComicCardProgress()
