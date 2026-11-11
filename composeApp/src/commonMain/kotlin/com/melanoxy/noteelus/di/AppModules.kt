package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotter
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.getString
import com.melanoxy.noteelus.data.services.AutoBackup
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncService
import com.melanoxy.noteelus.ui.theme.AppearanceState
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.local.database.MIGRATION_2_3
import com.melanoxy.noteelus.data.local.database.MIGRATION_3_4
import com.melanoxy.noteelus.data.local.database.MIGRATION_4_5
import com.melanoxy.noteelus.data.local.database.MIGRATION_5_6
import com.melanoxy.noteelus.data.local.database.MIGRATION_6_7
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.GetUserPreferencesUseCase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UpsertUserPreferencesUseCase
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.services.CrashNet
import com.melanoxy.noteelus.data.services.FileKitPicker
import com.melanoxy.noteelus.data.services.FileKitSaver
import com.melanoxy.noteelus.data.services.FilePicker
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.data.services.chainUncaughtExceptionHandler
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.navigation.NavigatorImpl
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// Platform-specific module declaration
expect fun platformModule(): Module

val appModules = module {
    single<Navigator> { NavigatorImpl() }
    single<NoteeManager> { NoteeManagerImpl() }
    single<FileSaver> { FileKitSaver() }
    single<FilePicker> { FileKitPicker() }
}

// Also called by the tests, so they open the database exactly like the app does
fun RoomDatabase.Builder<NoteeDatabase>.buildNoteeDatabase(): NoteeDatabase {
    return setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        // Version 1 only ever held throwaway development data, so it may be wiped. It has no
        // migration and Room would refuse to open it otherwise. From version 2 on, a missing
        // migration must crash rather than lose notes.
        .fallbackToDestructiveMigrationFrom(
            dropAllTables = true,
            1
        )
        .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
        .build()
}

val databaseModule = module {
    single {
        get<RoomDatabase.Builder<NoteeDatabase>>().buildNoteeDatabase() // todo
    }
    single { get<NoteeDatabase>().userPreferencesDao() }
    single { get<NoteeDatabase>().folderDao() }
    single { get<NoteeDatabase>().noteDao() }
    single { get<NoteeDatabase>().explorerOrderDao() }
    single { get<NoteeDatabase>().documentFileDao() }
    single { get<NoteeDatabase>().trashDao() }
    single { get<NoteeDatabase>().driveDao() }
}

val viewModelModule = module {
    viewModel { SharedComponentViewModel() }
    viewModel { EditorViewModel() }
    viewModel { CompositionViewModel(apiFetcher = get(), keys = get()) }
}

val provideUseCaseModule = module {
    single { GetUserPreferencesUseCase(get()) }
    single { UpsertUserPreferencesUseCase(get()) }
}

val repositoryModule = module {
    single { CrashNet(get()) { get<NoteRepository>().noteEditorSession } }
    // As long as the app lives: clearing a ViewModel would cancel a save still waiting to run
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default + get<CrashNet>().coroutineExceptionHandler) }
    single { AppearanceState() }
    single { NoteSnapshotter() }
    single { AutoBackup(get(), get(), get()) { getString(Res.string.file_name_untitled) } }
    single<NoteRepository> { NoteRepositoryImp(get(), get(), get(), get(), get(), appearanceState = get()) }
    // DriveAuth and DriveClient come from the platform's module
    single<DriveSync> { DriveSyncService(get(), get(), get(), get<NoteRepository>().noteEditorSession, get()) }
    single<DocumentFileRepository> { DocumentFileRepositoryImp(get()) }
    single<UserPreferencesRepository> { UserPreferencesRepositoryImp(get()) }
}

val serviceModule = module {
    //single<PrettifyParser> { PrettifyParser() }
}

fun appModule() = listOf(
    appModules,
    databaseModule,
    viewModelModule,
    provideUseCaseModule,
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
}