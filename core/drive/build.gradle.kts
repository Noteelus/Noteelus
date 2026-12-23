// Google Drive seen as a remote folder: its REST client, the contract of the Google account, the
// listing kept between two passes, a remote file read by ranges, the public downloader. Nothing
// here knows what a note is: the sync that does is :data:drive
plugins {
    id("noteelus.kmp.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }
    }
}
