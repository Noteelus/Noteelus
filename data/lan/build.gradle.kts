// The sync between two devices on the same network, without Drive: the space both edit live, the
// merge of the text typed on both sides, the direct transfer of notes and files, and the link that
// gives a file to someone without the app
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.designsystem)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okio)
        }
        getByName("nonWebMain").dependencies {
            // The small server of a file shared by link
            implementation(libs.ktor.network)
        }
        iosTest.dependencies {
            implementation(libs.kotlin.test)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
        }
    }
}
