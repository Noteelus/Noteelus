// Tiny Noteelus: one file opened from outside in a small window of its own, read and edited
// without being a note, with the dialog that makes it one
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.crypto)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(libs.okio)
            implementation(projects.data.importing)
            implementation(projects.data.notes)
            implementation(projects.data.localai)
            implementation(projects.feature.shell)
            implementation(projects.feature.comic)
            implementation(projects.feature.pane)
            implementation(projects.feature.editor)
            implementation(projects.feature.explorer)
        }
    }
}
