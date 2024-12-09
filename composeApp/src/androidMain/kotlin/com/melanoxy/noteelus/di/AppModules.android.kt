package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.local.database.provideDatabaseBuilder
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual fun platformModule(
) = module {
    single { provideDatabaseBuilder(androidContext()) }
}