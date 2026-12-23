// The Room database: its entities, its DAOs, its migrations and the schema of every version.
// Room's code generator runs in this module alone, so a change elsewhere never reruns it
plugins {
    id("noteelus.kmp.compose")
    id("noteelus.room")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // FileType and the database's file name are part of what this module shows
            api(projects.core.common)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
        }
    }
}
