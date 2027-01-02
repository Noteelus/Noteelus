// Writing a note: the view models of the pane and of the source editor, the editor's text field
// and its toolbar, the two panes side by side, and the dialogs of a note (media editor, files
// gallery, export, e-mail, details)
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.crypto)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.data.search)
            implementation(projects.data.localai)
            implementation(projects.data.agenda)
            implementation(projects.feature.shell)
            implementation(projects.feature.whiteboard)
            implementation(projects.feature.comic)
            implementation(projects.feature.pane)
            implementation(libs.coil.compose)
            implementation(libs.navigationevent.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.androidx.navigationevent.compose)
        }
        desktopMain.dependencies {
            implementation(libs.compose.splitpane)
        }
    }
}
