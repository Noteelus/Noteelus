// The notes and folders as a whole: the view model every screen shares (what is open, moved,
// deleted, exported, shared), and the documents that come in from outside (files opened with the
// app, archives, PDF and office documents turned into notes). The tree that shows them is in
// :feature:shell
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(projects.data.importing)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.data.agenda)
            implementation(projects.data.search)
            implementation(projects.feature.shell)
            implementation(projects.feature.pane)
            implementation(projects.feature.editor)
            implementation(projects.feature.keychain)
            // The paths the data modules hand back
            implementation(libs.okio)
        }
    }
}
