// The sync of the notes with Google Drive: the sign-in of each platform, the engine that sends
// and fetches notes, folders, files and sealed containers, the links shared with others, several
// accounts at once, and the sync Android keeps running in the background.
// Its package stays com.melanoxy.noteelus.data.drive: Android stores the names of
// DriveSignInActivity and DriveSyncWorker (StoredNamesTest)
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // api: the Drive client's types (accounts, files, errors) are in what this module shows
            api(projects.core.drive)
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.designsystem)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.okio)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            // Google Identity Services: the Drive sign-in on Android
            implementation(libs.play.services.auth)
            // The sync that survives the app being swiped away
            implementation(libs.androidx.work.runtime.ktx)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
            implementation(libs.coil.compose)
            // Two tests write an older database by hand
            implementation(libs.sqlite.bundled)
        }
    }
}
