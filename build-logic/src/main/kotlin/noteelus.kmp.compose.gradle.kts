// A module that draws: Compose Multiplatform on top of the common module setup, with the few
// Compose libraries every such module uses. The rest (Material 2, icons, navigation...) is named
// by the module that needs it.
plugins {
    id("noteelus.kmp.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(catalog.lib("compose-runtime"))
            implementation(catalog.lib("compose-foundation"))
            implementation(catalog.lib("compose-material3"))
            implementation(catalog.lib("compose-ui"))
            implementation(catalog.lib("compose-components-resources"))
            implementation(catalog.lib("compose-ui-tooling-preview"))
        }
        // A test that draws needs Skia's native library for the machine it runs on
        getByName("desktopTest").dependencies {
            implementation(compose.desktop.currentOs)
        }
    }
}
