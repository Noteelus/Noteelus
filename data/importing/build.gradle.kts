// Reads a document someone made elsewhere (PDF, Word, OpenDocument, RTF, HTML, JSON, XML, plain
// text, a zip of them) and writes the note it becomes
plugins {
    id("noteelus.kmp.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.crypto)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
        }
    }
}
