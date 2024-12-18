package com.melanoxy.noteelus.di

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.GetUserPreferencesUseCase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UpsertUserPreferencesUseCase
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.data.repository.NoteRepositoryImp
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.codeDetector.parser.Parser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.navigation.NavigatorImpl
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.screens.space.SpaceViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// Platform-specific module declaration
expect fun platformModule(): Module

val appModules = module {
    single<Navigator> { NavigatorImpl() }
    single<NoteeManager> { NoteeManagerImpl() }
}

val databaseModule = module {
    single {
        get<RoomDatabase.Builder<NoteeDatabase>>() // todo
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .fallbackToDestructiveMigration(
                dropAllTables = true
            )
            .build()
    }
    single { get<NoteeDatabase>().userPreferencesDao() }
    single { get<NoteeDatabase>().folderDao() }
    single { get<NoteeDatabase>().noteDao() }
    single { get<NoteeDatabase>().hookDao() }
}

val viewModelModule = module {
    viewModel { SharedComponentViewModel() }
    viewModel { SpaceViewModel() }
    viewModel { EditorViewModel() }
    viewModel { CompositionViewModel() }
}

val provideUseCaseModule = module {
    single { GetUserPreferencesUseCase(get()) }
    single { UpsertUserPreferencesUseCase(get()) }
}

val repositoryModule = module {
    single<NoteRepository> { NoteRepositoryImp(get(), get(), get()) }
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
    startKoin {
        config?.invoke(this)
        modules(appModule())
    }
}