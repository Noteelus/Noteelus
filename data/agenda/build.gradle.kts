// The agenda: its tasks and events, their recurrence, the reminders each platform shows, and the
// sync with Google Calendar, Google Tasks and Drive.
// Its package stays com.melanoxy.noteelus.data.agenda: Android stores the name of
// AgendaReminderWorker (StoredNamesTest)
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    android {
        // The reminder's status bar icon
        androidResources {
            enable = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            // Google Identity Services: the Calendar and Tasks sign-in on Android
            implementation(libs.play.services.auth)
            // The reminders that survive the app being swiped away
            implementation(libs.androidx.work.runtime.ktx)
        }
        desktopMain.dependencies {
            // The Mac's notification centre, through the app's native library
            implementation(libs.jna)
            implementation(libs.jna.platform)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
            // Some tests write an older database by hand
            implementation(libs.sqlite.bundled)
        }
    }
}
