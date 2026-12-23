// Files chosen by the owner: the system's pickers and save dialogs on each platform (a fork of
// FileKit), files dropped on a window, and what a picked photo says of itself (EXIF)
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // A picked file is read through the cipher's RandomAccessByteSource
            api(projects.core.crypto)
            implementation(libs.kotlinx.coroutines.core)
            // The picker is asked to Koin, so that a test can put a fake in its place
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        iosMain.dependencies {
            implementation(libs.okio)
        }
        desktopMain.dependencies {
            // The native dialogs of Windows and macOS, and the portal of Linux desktops
            implementation(libs.jna)
            implementation(libs.jna.platform)
            implementation(libs.dbus.java.core)
            implementation(libs.dbus.java.transport.native.unixsocket)
        }
    }
}
