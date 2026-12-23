// The frame around the notes: the action bar, the tabs, the explorer's tree and its menus, the
// spaces, the drawer of a phone, and the dialogs any screen may open (lock, containers, Drive
// sharing and conflicts, the app's update). It draws no note: the pane and the editor are above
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
            implementation(projects.data.update)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.data.search)
        }
    }
}
