// What the tests of several modules share and that needs the data modules: a vault with its
// database and its files, ready to encrypt and lock containers, what the import of a sealed zip
// needs, a whole device that syncs with the Drive in memory, and a local network in memory.
// Desktop only, like every test
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        getByName("desktopMain").dependencies {
            api(projects.data.notes)
            api(projects.data.drive)
            api(projects.data.lan)
            api(projects.testing.core)
            implementation(projects.core.common)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okio)
            implementation(kotlin("test"))
        }
    }
}
