// What the app asks of the machine it runs on: the files of its data folder, the key store, the
// clipboard, zip archives, PDF pages, sound and video, links and mail, crash traces. Nothing here
// knows what a note is
plugins {
    id("noteelus.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.designsystem)
            implementation(projects.core.notee)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.okio)
            implementation(libs.coil.compose)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.media3.exoplayer)
        }
        desktopMain.dependencies {
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.jna)
            implementation(libs.jna.platform)
            implementation(libs.apache.pdfbox)
            // The app brings JavaFX itself, with the natives of the platform it is packaged for
            javaFxModules.forEach { compileOnly("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:$javaFxPlatform") { isTransitive = false } }
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.platform)
            implementation(libs.ktor.client.mock)
            javaFxModules.forEach { implementation("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:$javaFxPlatform") { isTransitive = false } }
        }
    }
}
