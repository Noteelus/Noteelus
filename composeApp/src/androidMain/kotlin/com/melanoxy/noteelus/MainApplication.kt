package com.melanoxy.noteelus

import android.app.Application
import org.koin.core.component.KoinComponent

class MainApplication : Application(), KoinComponent {
    override fun onCreate() {
        super.onCreate()
        /*initKoin {
            androidLogger()
            androidContext(this@MainApplication)
        }*/
    }
}