// Stand-ins for the services of :core:platform that the tests of several modules share: a data
// folder in memory or in a temporary folder, zip archives written entry by entry, players and a
// PDF renderer that record what they are asked. Desktop only, like every test of the project
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        getByName("desktopMain").dependencies {
            api(projects.core.platform)
            implementation(projects.core.common)
            implementation(projects.core.crypto)
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}
