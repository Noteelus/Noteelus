// The MCP server another app's assistant talks to: the tools it offers over the notes, the
// agenda and the search, and on the desktop the local HTTP server that carries them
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
            implementation(projects.data.agenda)
            implementation(projects.data.search)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
        }
    }
}
