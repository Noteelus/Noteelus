// The Notee language: its parser and block model, the writers of each block (tables, graphs,
// maps, whiteboards), the code colouring, and the conformance tests of the format
plugins {
    id("noteelus.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            // The offline atlas of the map block
            implementation(projects.core.resources)
            implementation(projects.core.designsystem)
            implementation(projects.core.filekit)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
        }
    }
}
