// What the tests of several modules share and that needs the core modules: stand-ins for the
// services of :core:platform (a data folder in memory or in a temporary folder, players and a PDF
// renderer that record what they are asked), a Drive that answers in memory, DAOs in memory and
// a database in memory opened like the app's, zip archives and PDF files written piece by piece,
// the documents the import tests read, and the scene a screen is drawn in without a window
// (TestScene). Desktop only, like every test
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        getByName("desktopMain").dependencies {
            api(projects.core.platform)
            implementation(projects.testing.fixtures)
            implementation(projects.core.common)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.notee)
            implementation(projects.core.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            // The Drive that answers in memory is a Ktor mock engine, which its tests configure
            api(libs.ktor.client.mock)
            // A helper that fails a test says so with kotlin.test
            implementation(kotlin("test"))
            // The scene sends Back as the system does
            implementation(libs.navigationevent.compose)
        }
    }
}
