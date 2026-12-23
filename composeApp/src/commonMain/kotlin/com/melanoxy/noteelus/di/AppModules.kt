package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotter
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.Res
import com.melanoxy.noteelus.core.common.getString
import com.melanoxy.noteelus.data.services.AutoBackup
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.ui.components.items.drive.DriveConflictQueue
import com.melanoxy.noteelus.data.drive.DriveSyncService
import com.melanoxy.noteelus.ui.theme.AppearanceState
import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.data.local.database.configurePlatformDriver
import com.melanoxy.noteelus.data.local.database.MIGRATION_10_11
import com.melanoxy.noteelus.data.local.database.MIGRATION_11_12
import com.melanoxy.noteelus.data.local.database.MIGRATION_12_13
import com.melanoxy.noteelus.data.local.database.MIGRATION_13_14
import com.melanoxy.noteelus.data.local.database.MIGRATION_14_15
import com.melanoxy.noteelus.data.local.database.MIGRATION_15_16
import com.melanoxy.noteelus.data.local.database.MIGRATION_16_17
import com.melanoxy.noteelus.data.local.database.MIGRATION_17_18
import com.melanoxy.noteelus.data.local.database.MIGRATION_18_19
import com.melanoxy.noteelus.data.local.database.MIGRATION_19_20
import com.melanoxy.noteelus.data.local.database.MIGRATION_20_21
import com.melanoxy.noteelus.data.local.database.MIGRATION_21_22
import com.melanoxy.noteelus.data.local.database.MIGRATION_22_23
import com.melanoxy.noteelus.data.local.database.MIGRATION_23_24
import com.melanoxy.noteelus.data.local.database.MIGRATION_24_25
import com.melanoxy.noteelus.data.local.database.MIGRATION_25_26
import com.melanoxy.noteelus.data.local.database.MIGRATION_26_27
import com.melanoxy.noteelus.data.local.database.MIGRATION_27_28
import com.melanoxy.noteelus.data.local.database.MIGRATION_28_29
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.SealedRowsGuard
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.AppDiagnostics
import com.melanoxy.noteelus.data.services.CrashNet
import com.melanoxy.noteelus.data.services.ExternalFileOpenQueue
import com.melanoxy.noteelus.data.services.FileKitPicker
import com.melanoxy.noteelus.data.services.FileKitSaver
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.drive.revokeWebSealedStreams
import com.melanoxy.noteelus.data.services.addRamPictures
import com.melanoxy.noteelus.data.services.addWebImageDecoder
import com.melanoxy.noteelus.data.services.configureWebImageLoader
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.WhiteboardStorageService
import kotlinx.coroutines.CancellationException
import com.melanoxy.noteelus.data.services.chainUncaughtExceptionHandler
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.composition.PaneNoteHeaderController
import com.melanoxy.noteelus.ui.screens.composition.encodePosterJpeg
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.SystemUnlock
import com.melanoxy.noteelus.data.lock.UnavailableSystemUnlock
import com.melanoxy.noteelus.data.cipher.CipherAvailability
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFiles
import com.melanoxy.noteelus.data.vault.SystemClipboard
import com.melanoxy.noteelus.data.vault.VaultBiometricKeyStore
import com.melanoxy.noteelus.data.vault.addSealedPictures
import com.melanoxy.noteelus.ui.components.items.vault.ContainerDialogs
import com.melanoxy.noteelus.ui.components.items.vault.RecoveryKeyPrinter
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
    single { com.melanoxy.noteelus.ui.tiny.TinyExternalSession(getOrNull()) }
}

// Also called by the tests, so they open the database exactly like the app does
fun RoomDatabase.Builder<NoteeDatabase>.buildNoteeDatabase(): NoteeDatabase {
    return configurePlatformDriver()
        // Every file of an older version held test data only (the owner, 11 and 12 November 2026):
        // it starts empty rather than being migrated, its settings and its Drive state with it.
        // From v10 onward (15 November 2026), preserve user notes by converting/migrating forward
        // (do NOT add 10+ here; backward compatibility is not required). One from a newer app is
        // refused, never wiped
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6, 7, 8, 9)
        .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29)
        .addCallback(SealedRowsGuard)
        .build()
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
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.drive.SharedDriveService>()?.refreshAllSharedOutManifests()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator>()?.syncDriveOnly()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.agenda.AgendaReminderService>()?.notifyDataChanged()
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.semantic.SemanticDriveSyncService>()?.syncAllAccounts()
            },
            backgroundSync = getOrNull() ?: com.melanoxy.noteelus.data.drive.NoOpDriveBackgroundSync,
            isFileActivelyPlaying = { name -> koinScope.getOrNullIfOpen<NoteeManager>()?.isPlaybackActiveFor(name) == true },
            versionHistory = get(),
            forceOnlineOnlyMedia = com.melanoxy.noteelus.core.common.platformIsWeb(),
            captureVideoPoster = { filePath, storedName ->
                val player = koinScope.getOrNullIfOpen<VideoPlayer>() ?: return@MultiAccountDriveSync
                val storage = koinScope.getOrNullIfOpen<FileStorageManager>() ?: return@MultiAccountDriveSync
                val vault = koinScope.getOrNullIfOpen<ContainerVault>()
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
    single { com.melanoxy.noteelus.data.services.EmailPreferences(get()) }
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
                ?: com.melanoxy.noteelus.data.lock.InMemoryLockStore(),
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
            storage = getOrNull(),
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
    single { com.melanoxy.noteelus.ui.theme.CustomColorPaletteStore(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
    single { com.melanoxy.noteelus.data.services.LinkBrowserPreferences(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings()) }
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
        com.melanoxy.noteelus.data.capture.CaptureNoteWriter(
            noteRepository = get(),
            noteFiles = get(),
            vault = getOrNull(),
            appLock = getOrNull(),
        )
    }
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
        com.melanoxy.noteelus.data.semantic.SemanticSettingsStore(getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings())
    }
    single {
        val koinScope = this
        com.melanoxy.noteelus.data.semantic.SemanticDriveSyncService(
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
        com.melanoxy.noteelus.data.semantic.SyncedSemanticSearchService(
            vectorDao = get(),
            noteRepository = get(),
            settingsStore = get(),
            vault = getOrNull(),
            scope = get(),
            remoteQueryEmbedder = { query ->
                koinScope.getOrNullIfOpen<com.melanoxy.noteelus.data.lan.LanSpaceService>()?.requestRemoteQueryEmbedding(query)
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
    koin.get<CoroutineScope>().launch {
        try {
            koin.getOrNullIfOpen<NoteFiles>()?.cleanUpAtLaunch()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Tried again at the next launch
        }
    }
    if (!com.melanoxy.noteelus.core.common.platformIsDesktop()) {
        koin.getOrNullIfOpen<com.melanoxy.noteelus.data.semantic.SyncedSemanticSearchService>()?.start()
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