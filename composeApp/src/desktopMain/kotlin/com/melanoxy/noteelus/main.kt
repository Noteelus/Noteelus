package com.melanoxy.noteelus

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform

private const val SAVE_ON_EXIT_TIMEOUT_MILLIS = 2_000L

fun main() {
    // Clear database first, before anything else
    //clearDatabaseForDevelopment()

    // Then start your composable application
    application {

        initKoin()

        Window(
            onCloseRequest = {
                try {
                    saveOpenNote(KoinPlatform.getKoin().get<NoteRepository>().noteEditorSession)
                } finally {
                    exitApplication()
                }
            },
            title = "Notee",
        ) {
            val windowState = rememberWindowState()

            App(
                appConfiguration = AppConfiguration(
                    screenWidthInDp = windowState.size.width,
                    screenHeightInDp = windowState.size.height,
                    platformSettings = FileKitPlatformSettings(this.window),
                )
            )
        }
    }
}

// The last keys may still be waiting for the autosave. Bounded: closing must not hang on a stuck disk
internal fun saveOpenNote(noteEditorSession: NoteEditorSession) {
    runBlocking {
        withTimeoutOrNull(SAVE_ON_EXIT_TIMEOUT_MILLIS) {
            noteEditorSession.flush()
        }
    }
}

// todo for now i don't know how to clean the database
fun clearDatabaseForDevelopment() {
    val dbFile = databaseFile()
    if (dbFile.exists()) {
        dbFile.delete()
    }
}