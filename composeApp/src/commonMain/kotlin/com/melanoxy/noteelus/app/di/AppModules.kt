package com.melanoxy.noteelus.app.di

import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.feature.pane.NoteSnapshotter
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.common.getString
import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.data.notes.services.CrashNet
import com.melanoxy.noteelus.core.platform.ExternalFileOpenQueue
import com.melanoxy.noteelus.core.filekit.FileKitPicker
import com.melanoxy.noteelus.core.platform.FileKitSaver
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.revokeWebSealedStreams
import com.melanoxy.noteelus.core.platform.addRamPictures
import com.melanoxy.noteelus.core.platform.addWebImageDecoder
import com.melanoxy.noteelus.core.platform.configureWebImageLoader
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import kotlinx.coroutines.CancellationException
import com.melanoxy.noteelus.data.notes.services.chainUncaughtExceptionHandler
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.feature.pane.PaneNoteHeaderController
import com.melanoxy.noteelus.feature.editor.composition.encodePosterJpeg
import com.melanoxy.noteelus.feature.editor.EditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.SystemUnlock
import com.melanoxy.noteelus.data.notes.lock.UnavailableSystemUnlock
import com.melanoxy.noteelus.core.crypto.CipherAvailability
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.data.notes.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.data.notes.vault.addSealedPictures
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.core.platform.RecoveryKeyPrinter
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Platform-specific module declaration
expect fun platformModule(): Module

val appModules = module {
    single<NoteeManager> { NoteeManagerImpl() }
    single<FileSaver> { FileKitSaver() }
    single<FilePicker> { FileKitPicker() }
    single { ExternalFileOpenQueue() }
    single { com.melanoxy.noteelus.feature.tiny.TinyExternalSession(getOrNull()) }
}

val databaseModule = module {
    single {
        get<RoomDatabase.Builder<NoteeDatabase>>().buildNoteeDatabase() // todo
    }
    single { get<NoteeDatabase>().userPreferencesDao() }
    single { get<NoteeDatabase>().spaceDao() }
    single { get<NoteeDatabase>().folderDao() }
    single { get<NoteeDatabase>().noteDao() }
    single { get<NoteeDatabase>().explorerOrderDao() }
    single { get<NoteeDatabase>().documentFileDao() }
    single { get<NoteeDatabase>().trashDao() }
    single { get<NoteeDatabase>().driveDao() }
    single { get<NoteeDatabase>().containerDao() }
    single { get<NoteeDatabase>().sealedDao() }
    single { get<NoteeDatabase>().sharedDriveDao() }
    single { get<NoteeDatabase>().agendaDao() }
    single { get<NoteeDatabase>().semanticVectorDao() }
}

val viewModelModule = module {
    viewModel { SharedComponentViewModel() }
    viewModel { EditorViewModel() }
    viewModel { CompositionViewModel(apiFetcher = get(), keys = get()) }
}

val repositoryModule = module {
    single {
        val koinScope = this
        val storage: FileStorageManager = get()
        val keepsNoMessage: () -> Boolean = { koinScope.getOrNullIfOpen<ContainerVault>()?.isAnyOpen == true }
        AppDiagnostics.install(storage, keepsNoMessage)
        CrashNet(storage, keepsNoMessage = keepsNoMessage) { get<NoteRepository>().noteEditorSession }
    }
    // As long as the app lives: clearing a ViewModel would cancel a save still waiting to run
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default + get<CrashNet>().coroutineExceptionHandler) }
    single { AppearanceState() }
    single { NoteSnapshotter() }
    single { AutoBackup(get(), get(), get()) { getString(Res.string.file_name_untitled) } }
    // The keys of the encrypted containers, in memory only: every container starts locked, and all
    // lock with the app lock. The cipher is the system's, none on iOS
    single {
        val koinScope = this
        ContainerVault(
            cipher = (ContainerCipher.onThisSystem() as? CipherAvailability.Available)?.cipher,
            database = get(),
            scope = get(),
            files = SealedFiles(
                get<FileStorageManager>().getStoragePath(),
                beforeDelete = { koinScope.getOrNullIfOpen<FileStorageManager>()?.releaseFilesIn(it.toString()) },
            ),
            settings = getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings(),
            clipboard = getOrNull<SystemClipboard>(),
            systemUnlock = getOrNull<SystemUnlock>() ?: UnavailableSystemUnlock,
            biometricStore = getOrNull<VaultBiometricKeyStore>()?.store,
            versionHistory = get(),
        ).also { vault ->
            // A picture of an encrypted container opens in memory, never from a file in clear, and
            // what Coil keeps of it decoded goes at the lock
            var imageLoader: ImageLoader? = null
            SingletonImageLoader.setSafe { context ->
                val maxMemoryBytes = if (platformIsWeb()) 64L * 1024L * 1024L else 256L * 1024L * 1024L
                ImageLoader.Builder(context)
                    .apply { if (platformIsWeb()) configureWebImageLoader() }
                    .memoryCache {
                        val base = MemoryCache.Builder()
                            .maxSizePercent(context, if (platformIsWeb()) 0.15 else 0.20)
                            .build()
                        if (base.maxSize <= maxMemoryBytes) base
                        else MemoryCache.Builder().maxSizeBytes(maxMemoryBytes).build()
                    }
                    // Never persist decrypted sealed or app-local note media bytes to an unencrypted DiskCache.
                    .diskCache(null)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .decoderCoroutineContext(Dispatchers.Default.limitedParallelism(4))
                    .components {
                        addSealedPictures(vault)
                        if (platformIsWeb()) {
                            addRamPictures(vault::isSealedPath)
                            addWebImageDecoder()
                        }
                    }
                    .build()
                    .also { imageLoader = it }
            }
            vault.onLock { locked ->
                imageLoader?.memoryCache?.clear()
                revokeWebSealedStreams(locked.uuid)
            }
            // Tried again while the app stays locked: listen immediately without waiting for cleanUpFiles()
            get<CoroutineScope>().launch {
                koinScope.getOrNullIfOpen<AppLock>()?.state?.map { it.isLocked }?.distinctUntilChanged()?.collectLatest { isLocked ->
                    if (isLocked) vault.lockAllUntilLocked()
                }
            }
            get<CoroutineScope>().launch {
                // No opened copy outlives a run
                try {
                    vault.cleanUpFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }
    // The dialogs of the encrypted containers: what an encryption does runs in the app's scope
    single {
        val koinScope = this
        ContainerDialogs(
            vault = get(), scope = get(), noteeManager = get(),
            driveSync = { koinScope.getOrNullIfOpen<DriveSync>() },
            autoBackup = { koinScope.getOrNullIfOpen<AutoBackup>() },
            clipboard = getOrNull<SystemClipboard>(),
            printer = getOrNull<RecoveryKeyPrinter>(),
            fileSaver = { koinScope.getOrNullIfOpen<FileSaver>() },
        )
    }
    single<NoteRepository> {
        val koinScope = this
        NoteRepositoryImp(
            get(), get(), get(), get(), get(), get(),
            appearanceState = get(),
            fileStorageManager = get(),
            vault = get(),
            spaceDao = get(),
            initialActiveSpaceId = get<UserPreferencesRepository>().activeSpaceIdFlow.value,
            defaultMediaStorage = {
                val driveSync = koinScope.getOrNullIfOpen<DriveSync>()
                val driveAvailable = driveSync != null && driveSync.state.value !is DriveSyncState.Off
                if (driveAvailable) {
                    koinScope.getOrNullIfOpen<UserPreferencesRepository>()?.defaultNoteMediaStorageFlow?.value
                        ?: NoteMediaStorage.LOCAL
                } else {
                    NoteMediaStorage.LOCAL
                }
            },
            noteVersionHistoryStore = get(),
        )
    }
    // The files of the notes: kept once, and as long as a note names them (docs/design/note-files.md)
    single {
        val koinScope = this
        NoteFiles(get(), get(), documentFiles = get(), vault = get(), session = { koinScope.getOrNullIfOpen<NoteRepository>()?.noteEditorSession })
    }
    // DriveAuth and DriveClient come from the platform's module
    single { NoteVersionHistoryStore(get<FileStorageManager>()) }
    single<com.melanoxy.noteelus.core.platform.ComicBookOpener> {
        val koinScope = this
        val inner = com.melanoxy.noteelus.core.platform.DefaultComicBookOpener(
            pdfRenderer = { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.core.platform.PdfDocumentRenderer>() ?: com.melanoxy.noteelus.core.platform.UnsupportedPdfDocumentRenderer },
        )
        com.melanoxy.noteelus.data.notes.services.SealedComicBookOpener(inner) {
            koinScope.getOrNullIfOpen<ContainerVault>()
        }
    }
    single {
        val koinScope = this
        val appScope = get<CoroutineScope>()
        val db = get<NoteeDatabase>()
        @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
        val activityDeviceId = run {
            val fromLan = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.lan.LanTransport>()
                ?.localDeviceId?.takeIf { it.isNotBlank() }
            if (fromLan != null) {
                fromLan
            } else {
                val settings = getOrNull<DeviceSettings>()
                val key = "comic_activity_device_id"
                val existing = settings?.string(key)?.takeIf { it.isNotBlank() }
                if (existing != null) existing else {
                    val generated = kotlin.uuid.Uuid.random().toString()
                    settings?.setString(key, generated)
                    generated
                }
            }
        }
        val repo = com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository(
            dao = db.comicReadingStateDao(),
            scope = appScope,
            vault = { koinScope.getOrNullIfOpen<ContainerVault>() },
            onPlainStateChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
            },
            onPlainProgressChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleStateOnlySync()
            },
            activityDao = db.comicReadingActivityDao(),
            localDeviceId = activityDeviceId,
        )
        // Load/evict encrypted container comic state sidecars automatically on vault unlock/lock
        appScope.launch(Dispatchers.Default) {
            val vault = koinScope.getOrNullIfOpen<ContainerVault>() ?: return@launch
            var previouslyOpen = emptySet<String>()
            vault.state.collect { vaultState ->
                val nowOpen = vaultState.open
                for (unlockedUuid in nowOpen - previouslyOpen) {
                    repo.loadSealedContainer(unlockedUuid)
                }
                for (lockedUuid in previouslyOpen - nowOpen) {
                    repo.evictSealedContainer(lockedUuid)
                }
                previouslyOpen = nowOpen
            }
        }
        repo
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore(
            storage = get(),
            access = get(),
            opener = get(),
            scope = get(),
            onMigrateComicKey = { oldKey, newKey ->
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository>()
                    ?.migrateKey(oldKey, newKey)
            },
            onCatalogChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
            },
            onLocalSourcesChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()?.notifyLocalCatalogChanged()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.let { svc ->
                    svc.triggerCloudFilesSync()
                    svc.triggerCoverPackSyncNow()
                }
            },
            enableDiskMonitor = true,
        )
    }
    single {
        val koinScope = this
        val store = get<com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore>()
        com.melanoxy.noteelus.feature.comic.ComicCloudBackingStore(
            preferences = getOrNull<DeviceSettings>()?.let { com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it) },
            storage = get(),
            openLocalForUpload = store::openLocalComicForCloudUpload,
            ignoredOngoingKeysProvider = {
                val ignored = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.feature.comic.ComicContinueIgnoreStore>()
                    ?.ignoredKeys?.value.orEmpty()
                store.resolveIgnoredOngoingComicKeys(ignored)
            },
            onChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
            },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.feature.comic.ComicContinueIgnoreStore(
            preferences = getOrNull<DeviceSettings>()?.let { com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it) },
            onChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
            },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.feature.comic.ComicReadingOrderStore(
            preferences = getOrNull<DeviceSettings>()?.let { com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it) },
            onChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
            },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.feature.comic.ComicHiddenStore(
            preferences = getOrNull<DeviceSettings>()?.let { com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it) },
            onChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.scheduleSync()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()?.notifyLocalCatalogChangedAsync()
            },
            persistScope = get(),
        )
    }
    single {
        val koinScope = this
        val hiddenStore = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.feature.comic.ComicHiddenStore>()
        val hiddenLock = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock>()
        val lanTransport = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.lan.LanTransport>()
        val manager = com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager(
            store = get(),
            access = get(),
            opener = get(),
            storage = get(),
            host = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableComicLanHost,
            client = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableComicLanClient,
            discovery = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableComicLanDiscovery,
            preferences = getOrNull<DeviceSettings>()?.let { com.melanoxy.noteelus.feature.comic.ComicReaderPreferences(it) },
            scope = get(),
            enableClientWatchdog = true,
            deviceNameProvider = { lanTransport?.localDeviceName?.takeIf { it.isNotBlank() } ?: "Noteelus" },
            deviceIdProvider = { lanTransport?.localDeviceId?.takeIf { it.isNotBlank() } ?: "local" },
            hiddenMatcherProvider = {
                if (hiddenLock?.state?.value?.isUnlocked == true) null
                else hiddenStore?.matcher?.value
            },
            comicStateProvider = { key ->
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository>()
                    ?.currentStateOf(key)
            },
            exportSemanticVectors = {
                @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
                val activeHidden = if (hiddenLock?.state?.value?.isUnlocked == true) null else hiddenStore?.matcher?.value?.takeIf { !it.isEmpty }
                val vectorDao = koinScope.get<NoteeDatabase>().semanticVectorDao()
                val seriesRows = vectorDao.getLiveByOwnerKind(
                    com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_SERIES,
                ).let { raw ->
                    if (activeHidden == null) raw else raw.filterNot { activeHidden.isSemanticOwnerHidden(it.ownerUuid) }
                }
                val taxonomyRows = vectorDao.getLiveByOwnerKind(
                    com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_COMIC_TAXONOMY,
                )
                val rows = seriesRows + taxonomyRows
                val entries = rows.mapNotNull { row ->
                    val vec = row.vectorBytes ?: return@mapNotNull null
                    com.melanoxy.noteelus.data.lan.ComicLanSemanticEntryDto(
                        itemKey = row.itemKey,
                        ownerKind = row.ownerKind,
                        ownerUuid = row.ownerUuid,
                        modality = row.modality,
                        modelId = row.modelId,
                        modelVersion = row.modelVersion,
                        dims = row.dims,
                        contentHash = row.contentHash,
                        vectorB64 = kotlin.io.encoding.Base64.encode(vec),
                        snippet = row.snippet,
                        updatedAt = row.updatedAt,
                    )
                }
                var hash = 17
                for (row in rows) {
                    hash = 31 * hash + row.itemKey.hashCode()
                    hash = 31 * hash + row.contentHash.hashCode()
                }
                val etag = "${rows.size}_${rows.maxOfOrNull { it.updatedAt } ?: 0L}_${hash.toUInt().toString(16)}"
                com.melanoxy.noteelus.data.lan.ComicLanSemanticPayload(etag = etag, entries = entries)
            },
            importSemanticVectors = { payload ->
                if (payload.entries.isNotEmpty()) {
                    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
                    val entities = payload.entries.mapNotNull { dto ->
                        val bytes = runCatching { kotlin.io.encoding.Base64.decode(dto.vectorB64) }.getOrNull()
                            ?: return@mapNotNull null
                        com.melanoxy.noteelus.core.database.entities.semantic.SemanticVectorEntity(
                            itemKey = dto.itemKey,
                            ownerKind = dto.ownerKind,
                            ownerUuid = dto.ownerUuid,
                            spaceUuid = com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_COMIC_SPACE_UUID,
                            containerUuid = null,
                            modality = dto.modality,
                            modelId = dto.modelId,
                            modelVersion = dto.modelVersion,
                            dims = dto.dims,
                            contentHash = dto.contentHash,
                            vectorBytes = bytes,
                            snippet = dto.snippet,
                            lineNumber = null,
                            updatedAt = dto.updatedAt,
                            deletedAt = null,
                        )
                    }
                    if (entities.isNotEmpty()) {
                        koinScope.get<NoteeDatabase>().semanticVectorDao().upsertAll(entities)
                    }
                }
            },
        )
        if (hiddenLock != null) {
            koinScope.get<CoroutineScope>().launch {
                var prevUnlocked = hiddenLock.state.value.isUnlocked
                hiddenLock.state.collect { st ->
                    if (st.isUnlocked != prevUnlocked) {
                        prevUnlocked = st.isUnlocked
                        manager.notifyLocalCatalogChangedAsync()
                    }
                }
            }
        }
        manager
    }
    single {
        com.melanoxy.noteelus.data.drive.ComicDriveSyncService(
            auth = get(),
            drive = get(),
            database = get(),
            repository = get(),
            catalogBridge = get<com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore>(),
            continueIgnoreBridge = get<com.melanoxy.noteelus.feature.comic.ComicContinueIgnoreStore>(),
            readingOrderBridge = get<com.melanoxy.noteelus.feature.comic.ComicReadingOrderStore>(),
            hiddenBridge = get<com.melanoxy.noteelus.feature.comic.ComicHiddenStore>(),
            coverBridge = get<com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore>(),
            cloudBackingBridge = get<com.melanoxy.noteelus.feature.comic.ComicCloudBackingStore>(),
            scope = get(),
        )
    }
    single {
        WhiteboardStorageService(
            storage = get(),
            noteFiles = get(),
            vault = get(),
            versionHistory = get(),
        )
    }
    single { DriveConflictQueue() }
    single<DriveSync> {
        // The lock comes from the platform's module, and is read only when a sync starts
        val koinScope = this
        com.melanoxy.noteelus.data.drive.MultiAccountDriveSync(
            auth = get(),
            drive = get(),
            database = get(),
            noteRepository = get(),
            scope = get(),
            isHeld = { koinScope.getOrNullIfOpen<AppLock>()?.holdsSync == true },
            storage = get(),
            vault = get(),
            onAfterSync = {
                suspend fun runIsolated(block: suspend () -> Unit) {
                    try {
                        block()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Isolated so sibling post-sync services still run
                    }
                }
                runIsolated { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.SharedDriveService>()?.refreshAllSharedOutManifests() }
                runIsolated { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator>()?.syncDriveOnly() }
                runIsolated { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.notifyDataChanged() }
                runIsolated { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.search.semantic.SemanticDriveSyncService>()?.syncAllAccounts() }
                runIsolated { koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.ComicDriveSyncService>()?.syncAllAccounts() }
            },
            backgroundSync = getOrNull() ?: com.melanoxy.noteelus.data.drive.NoOpDriveBackgroundSync,
            isFileActivelyPlaying = { name -> koinScope.getOrNullIfOpen<NoteeManager>()?.isPlaybackActiveFor(name) == true },
            versionHistory = get(),
            forceOnlineOnlyMedia = com.melanoxy.noteelus.core.common.platformIsWeb(),
            captureVideoPoster = { filePath, storedName ->
                val storage = koinScope.getOrNullIfOpen<FileStorageManager>() ?: return@MultiAccountDriveSync
                val vault = koinScope.getOrNullIfOpen<ContainerVault>()
                val extType = com.melanoxy.noteelus.core.common.FileType.fromExtension(storedName.substringAfterLast('.', ""))
                if (extType == com.melanoxy.noteelus.core.common.FileType.COMIC) {
                    val comicOpener = koinScope.getOrNullIfOpen<com.melanoxy.noteelus.core.platform.ComicBookOpener>() ?: return@MultiAccountDriveSync
                    val cover = comicOpener.renderCover(filePath, 420, storedName) ?: return@MultiAccountDriveSync
                    val jpeg = com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg(cover.picture, quality = 82) ?: return@MultiAccountDriveSync
                    if (vault != null && vault.isSealedPath(filePath)) {
                        vault.saveSealedPosterForShownPath(filePath, jpeg)
                    } else {
                        storage.savePosterFile(storedName, jpeg)
                    }
                    return@MultiAccountDriveSync
                }
                val player = koinScope.getOrNullIfOpen<VideoPlayer>() ?: return@MultiAccountDriveSync
                if (vault != null && vault.isSealedPath(filePath)) {
                    val openCopy = vault.openedFilePathOf(filePath)
                    val existedBefore = openCopy != null && vault.sealedFiles?.exists(openCopy) == true
                    val poster = try {
                        player.posterOf(filePath, 640)
                    } finally {
                        if (!existedBefore && openCopy != null) {
                            runCatching { vault.sealedFiles?.delete(openCopy) }
                        }
                    } ?: return@MultiAccountDriveSync
                    val jpeg = poster.picture?.encodePosterJpeg() ?: return@MultiAccountDriveSync
                    vault.saveSealedPosterForShownPath(filePath, jpeg)
                } else {
                    val poster = player.posterOf(filePath, 640) ?: return@MultiAccountDriveSync
                    val jpeg = poster.picture?.encodePosterJpeg() ?: return@MultiAccountDriveSync
                    storage.savePosterFile(storedName, jpeg)
                }
            },
            captureAudioWaveform = { filePath, storedName ->
                val soundPlayer = koinScope.getOrNullIfOpen<SoundPlayer>() ?: return@MultiAccountDriveSync
                val storage = koinScope.getOrNullIfOpen<FileStorageManager>() ?: return@MultiAccountDriveSync
                val vault = koinScope.getOrNullIfOpen<ContainerVault>()
                if (vault != null && vault.isSealedPath(filePath)) return@MultiAccountDriveSync
                if (storage.readWaveformFile(storedName) != null) return@MultiAccountDriveSync
                val waveform = soundPlayer.waveformOf(filePath) ?: return@MultiAccountDriveSync
                storage.saveWaveformFile(storedName, waveform)
            },
        )
    }
    single { com.melanoxy.noteelus.core.platform.EmailPreferences(get()) }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.drive.SharedDriveService(
            auth = get(),
            drive = get(),
            database = get(),
            noteRepository = get(),
            scope = get(),
            storage = get(),
            isHeld = { koinScope.getOrNullIfOpen<AppLock>()?.holdsSync == true },
            driveSync = { koinScope.getOrNullIfOpen<DriveSync>() },
            versionHistory = get(),
        )
    }
    single {
        com.melanoxy.noteelus.data.lan.LanSpaceService(
            transport = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableLanTransport,
            database = get(),
            noteRepository = get(),
            scope = get(),
            storage = getOrNull(),
            noteFiles = getOrNull(),
            versionHistory = get(),
            roomKeyStore = getOrNull<com.melanoxy.noteelus.data.lan.LanRoomKeyStore>()?.store
                ?: com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore(),
            comicStateRepository = getOrNull(),
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.lan.StoredFileSources(
            storage = getOrNull(),
            vault = koinScope.getOrNullIfOpen(),
            driveSync = { koinScope.getOrNullIfOpen<DriveSync>() },
        )
    }
    single {
        val koinScope = this
        val lanSpace = get<com.melanoxy.noteelus.data.lan.LanSpaceService>()
        com.melanoxy.noteelus.data.lan.LanDirectTransferService(
            transport = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableLanTransport,
            database = get(),
            noteRepository = get(),
            userPreferencesRepository = get(),
            diskWriter = getOrNull() ?: com.melanoxy.noteelus.data.lan.UnavailableLanDirectDiskWriter(),
            scope = get(),
            noteFiles = getOrNull(),
            sources = getOrNull(),
            vault = koinScope.getOrNullIfOpen(),
            appLock = koinScope.getOrNullIfOpen(),
            sharedDriveService = koinScope.getOrNullIfOpen(),
            fileSaver = koinScope.getOrNullIfOpen(),
        ).also { service ->
            lanSpace.directIncomingHandler = service
        }
    }
    single<DocumentFileRepository> { DocumentFileRepositoryImp(get()) }
    // The platform's module gives the store of the settings kept out of the database
    single<UserPreferencesRepository> { UserPreferencesRepositoryImp(get(), getOrNull() ?: InMemoryDeviceSettings()) }
    single { com.melanoxy.noteelus.core.designsystem.theme.CustomColorPaletteStore(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
    single { com.melanoxy.noteelus.core.platform.LinkBrowserPreferences(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
    single { PaneNoteHeaderController(get(), getOrNull(), get(), get()) }
    single { com.melanoxy.noteelus.data.keychain.KeychainRepository(get(), get()) }
    single {
        com.melanoxy.noteelus.data.keychain.SecureClipboardController(
            clipboard = getOrNull(),
            settings = getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings(),
            scope = get(),
            vault = getOrNull(),
            appLock = getOrNull(),
        )
    }
    single {
        com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter(
            noteRepository = get(),
            noteFiles = get(),
            vault = getOrNull(),
            appLock = getOrNull(),
        )
    }
    single { com.melanoxy.noteelus.core.common.window.TabletSettings(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
    single { com.melanoxy.noteelus.data.agenda.AgendaPreferences(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
    single { com.melanoxy.noteelus.data.agenda.AgendaSyncLog() }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.agenda.AgendaDriveSyncService(
            auth = get(),
            drive = get(),
            database = get(),
            isHeld = { koinScope.getOrNullIfOpen<AppLock>()?.holdsSync == true },
            syncLog = get(),
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.agenda.AgendaRepository(
            agendaDao = get(),
            noteDao = get(),
            folderDao = get(),
            containerDao = get(),
            vault = getOrNull(),
            documentFileDao = get(),
            onMutated = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator>()?.scheduleSync()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.notifyDataChanged()
            },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncService(
            calendarAuth = getOrNull() ?: com.melanoxy.noteelus.data.agenda.UnavailableCalendarAuth(),
            driveAuth = get(),
            api = get(),
            agendaDao = get(),
            preferences = get(),
            onLocalEventsChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.notifyDataChanged()
            },
            onLocalAgendaDataChanged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator>()?.scheduleSync()
            },
            syncLog = get(),
        )
    }
    single {
        com.melanoxy.noteelus.data.agenda.AgendaGoogleTasksSyncService(
            calendarAuth = getOrNull() ?: com.melanoxy.noteelus.data.agenda.UnavailableCalendarAuth(),
            driveAuth = get(),
            api = get(),
            agendaDao = get(),
            syncLog = get(),
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator(
            driveSync = get(),
            calendarSync = get(),
            tasksSync = get(),
            spaceDao = get(),
            scope = get(),
            syncLog = get(),
            onAgendaConverged = {
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.notifyDataChanged()
            },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.agenda.AgendaReminderService(
            agendaDao = get(),
            spaceDao = get(),
            preferences = get(),
            notifier = getOrNull() ?: com.melanoxy.noteelus.data.agenda.NoOpAgendaReminderNotifier,
            scope = get(),
            isLocked = { koinScope.getOrNullIfOpen<AppLock>()?.state?.value?.isLocked == true },
        ).also { reminderService ->
            get<CoroutineScope>().launch {
                koinScope.getOrNullIfOpen<AppLock>()?.state?.map { it.isLocked }?.distinctUntilChanged()?.collectLatest { isLocked ->
                    if (!isLocked) reminderService.triggerCheckNow()
                }
            }
        }
    }
    single {
        com.melanoxy.noteelus.data.search.semantic.SemanticSettingsStore(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings())
    }
    single {
        com.melanoxy.noteelus.data.comictranslation.ComicTranslationSettingsStore(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings())
    }
    single {
        val storage = get<FileStorageManager>()
        com.melanoxy.noteelus.data.comictranslation.ComicTranslationStore(storage.getStoragePath()).also { store ->
            com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge.readOnlyStore = store
        }
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.search.semantic.SemanticDriveSyncService(
            auth = get(),
            drive = get(),
            database = get(),
            scope = get(),
            settingsStore = get(),
            canWriteIndex = com.melanoxy.noteelus.core.common.platformIsDesktop() && !com.melanoxy.noteelus.core.common.platformIsWeb(),
            isHeld = { koinScope.getOrNullIfOpen<AppLock>()?.holdsSync == true },
        )
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.search.semantic.SyncedSemanticSearchService(
            vectorDao = get(),
            noteRepository = get(),
            settingsStore = get(),
            vault = getOrNull(),
            scope = get(),
            remoteQueryEmbedder = { query ->
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.lan.LanSpaceService>()?.requestRemoteQueryEmbedding(query)
                    ?: koinScope.getOrNullIfOpen<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()?.requestRemoteQueryEmbedding(query)
            },
        )
    }
}

val serviceModule = module {
    //single<PrettifyParser> { PrettifyParser() }
}

fun appModule() = listOf(
    appModules,
    databaseModule,
    viewModelModule,
    repositoryModule,
    serviceModule,
    platformModule()
)

fun initKoin(
    config: (KoinApplication.() -> Unit)? = null
) {
    val koinApplication = startKoin {
        config?.invoke(this)
        modules(appModule())
    }
    chainUncaughtExceptionHandler(koinApplication.koin.get())
    // The files no note names any more go at each launch, in the app's scope: never in the way of
    // the first screen (docs/design/note-files.md)
    val koin = koinApplication.koin
    val reporter = koin.getOrNullIfOpen<com.melanoxy.noteelus.core.platform.CrashEventReporter>()
    val appScope = koin.get<CoroutineScope>()
    if (reporter != null && reporter.isAvailable) {
        AppDiagnostics.setTelemetrySink { event ->
            if (reporter.isSendingAllowed) {
                appScope.launch {
                    reporter.reportDiagnosticEventIfEnabled(event)
                }
            }
        }
    } else {
        AppDiagnostics.setTelemetrySink(null)
    }
    appScope.launch {
        try {
            koin.getOrNullIfOpen<NoteFiles>()?.cleanUpAtLaunch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "storage",
                event = "launch_cleanup_failed",
                throwable = e,
                reportToTelemetry = true,
            )
        }
    }
    if (!com.melanoxy.noteelus.core.common.platformIsDesktop()) {
        koin.getOrNullIfOpen<com.melanoxy.noteelus.data.search.semantic.SyncedSemanticSearchService>()?.start()
        koin.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.start()
    }
}

// Deferred lookups inside background coroutines or shutdown callbacks may run concurrently with stopKoin().
internal inline fun <reified T : Any> org.koin.core.scope.Scope.getOrNullIfOpen(): T? {
    if (closed) return null
    return try {
        getOrNull<T>()
    } catch (_: org.koin.core.error.ClosedScopeException) {
        null
    } catch (e: org.koin.core.error.InstanceCreationException) {
        if (generateSequence<Throwable>(e) { it.cause }.any { it is org.koin.core.error.ClosedScopeException }) null
        else throw e
    }
}

internal inline fun <reified T : Any> org.koin.core.Koin.getOrNullIfOpen(): T? =
    try {
        getOrNull<T>()
    } catch (_: org.koin.core.error.ClosedScopeException) {
        null
    } catch (e: org.koin.core.error.InstanceCreationException) {
        if (generateSequence<Throwable>(e) { it.cause }.any { it is org.koin.core.error.ClosedScopeException }) null
        else throw e
    }
