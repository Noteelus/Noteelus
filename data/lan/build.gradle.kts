// The sync between two devices on the same network, without Drive: the space both edit live, the
// merge of the text typed on both sides, and the direct transfer of notes and files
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
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
        }
    }
}
