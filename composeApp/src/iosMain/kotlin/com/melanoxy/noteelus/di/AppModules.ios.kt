package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.provideDatabaseBuilder
import org.koin.dsl.module

actual fun platformModule() = module {
    single {
        provideDatabaseBuilder()
    }
}