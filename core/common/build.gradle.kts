// What every other module may use: which platform the app runs on, and small helpers that know
// nothing of the app's data or screens
plugins {
    id("noteelus.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        getByName("desktopMain").dependencies {
            // Windows' own version, asked of the system (Platform.jvm.kt)
            implementation(libs.jna)
            implementation(libs.jna.platform)
        }
    }
}
