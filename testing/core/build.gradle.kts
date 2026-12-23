// What the tests of several modules share and that needs the core modules: stand-ins for the
// services of :core:platform (a data folder in memory or in a temporary folder, players and a PDF
// renderer that record what they are asked), DAOs in memory, zip archives and PDF files written
// piece by piece, and the documents the import tests read. Desktop only, like every test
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
            implementation(libs.kotlinx.coroutines.core)
            // A helper that fails a test says so with kotlin.test
            implementation(kotlin("test"))
        }
    }
}
