// The notes as the app keeps them: the vault of sealed containers, the repositories over the
// database, the editing session of an open note, the app's lock, the files of a note, backups,
// the crash net that saves the open note, the demo content. Every feature and every sync is
// built on this module; it knows no screen
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.designsystem)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.okio)
            implementation(libs.coil.compose)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.biometric)
            implementation(libs.androidx.fragment)
            implementation(libs.androidx.media3.exoplayer)
        }
        desktopMain.dependencies {
            implementation(libs.jna)
            implementation(libs.jna.platform)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
        }
    }
}
