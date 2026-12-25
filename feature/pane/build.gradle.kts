// A note drawn, block by block: the pane and every kind of block it shows (text, lists, tables,
// attachments, maps, graphs, picture collages, web clips, the whiteboard's preview), typing in
// what is shown, the floating islands, the search bar. The view models that feed it are above,
// in :feature:editor
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.update)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.feature.shell)
            implementation(projects.feature.whiteboard)
            implementation(projects.feature.comic)
            implementation(libs.coil.compose)
            implementation(libs.navigationevent.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.navigationevent.compose)
            // androidx.core (the window's insets controller) comes with it
            implementation(libs.androidx.activity.compose)
        }
        wasmJsMain.dependencies {
            implementation(libs.okio)
        }
    }
}
