package com.melanoxy.noteelus

import org.koin.mp.KoinPlatform
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import android.app.Application
import com.melanoxy.noteelus.app.di.initKoin
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent

class MainApplication : Application(), KoinComponent {
    override fun onCreate() {
        super.onCreate()
        // Read before the database is opened, which makes its file
        val isFirstLaunch = !getDatabasePath(NOTEE_DATABASE_NAME).exists()
        initKoin {
            androidLogger()
            androidContext(this@MainApplication)
        }
        // A new installation starts with the demo notes, « Bienvenue » open
        val koin = KoinPlatform.getKoin()
        CoroutineScope(Dispatchers.IO).launch { DemoContent.createOnFirstLaunch(isFirstLaunch, koin.get(), koin.get()) }
    }
}