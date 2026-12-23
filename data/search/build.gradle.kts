// Finding a note: the deep search over the texts and what the attachments say, and the semantic
// search (the index of vectors, its sync through Drive, and on the desktop the local model that
// writes them)
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(projects.data.importing)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        desktopMain.dependencies {
            // The model's files are fetched once
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.java)
            // The local embedding model
            implementation(libs.onnxruntime)
            // The text of a PDF attachment
            implementation(libs.apache.pdfbox)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
            implementation(libs.sqlite.bundled)
        }
    }
}
