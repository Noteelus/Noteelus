// The keychain: the passwords kept in an encrypted container, filling them into other apps
// (Android's autofill service, the desktop's quick fill and its global shortcut).
// Its package stays com.melanoxy.noteelus.data.keychain: Android stores the names of
// NoteelusAutofillService and AutofillAuthActivity (StoredNamesTest)
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    android {
        // The layout of a row of the autofill list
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
            implementation(projects.core.designsystem)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.fragment)
        }
        desktopMain.dependencies {
            implementation(libs.jna)
            implementation(libs.jna.platform)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
            implementation(libs.sqlite.bundled)
            implementation(libs.okio)
        }
    }
}
